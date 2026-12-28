package com.tbd.testament.pipeline

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant

/**
 * Runs a pipeline on one input and records every node. A failing step fails its sequence, which skips the rest, and
 * fails its parallel, which cancels the other branches; the failure travels up to the pipeline. Cancelling the
 * caller cancels the run.
 */
class PipelineRunner(private val dispatcher: CoroutineDispatcher = Dispatchers.Default) {

    suspend fun <I, O> run(pipeline: PipelineNode<I, O>, input: I): Execution<O> = withContext(dispatcher) {
        val outcome = execute(pipeline, input, parentPath = null)
        currentCoroutineContext().ensureActive()
        @Suppress("UNCHECKED_CAST")
        Execution(outcome.result as Result<O>, outcome.record)
    }

    /** A node's record and its result, returned rather than thrown so a failure still leaves its history. */
    private class Outcome(val record: StepRecord, val result: Result<Any?>)

    private suspend fun execute(node: PipelineNode<*, *>, input: Any?, parentPath: String?): Outcome {
        val path = if (parentPath == null) node.name else "$parentPath/${node.name}"
        if (!currentCoroutineContext().isActive) return skipped(node, path, StepStatus.Cancelled)
        val startedAt = Instant.now()
        val startNanos = System.nanoTime()
        val (status, result, children, logs) = when (node) {
            is TaskNode<*, *> -> executeTask(node, input)
            is SequenceNode<*, *> -> executeSequence(node, input, path)
            is ParallelNode<*, *> -> executeParallel(node, input, path)
        }
        val record = StepRecord(
            path, node.name, node.describe().kind, status, input, result.getOrNull(), result.exceptionOrNull(),
            startedAt, Duration.ofNanos(System.nanoTime() - startNanos), logs, children, node,
        )
        return Outcome(record, result)
    }

    private data class NodeResult(val status: StepStatus, val result: Result<Any?>, val children: List<StepRecord>, val logs: List<String>)

    private suspend fun executeTask(node: TaskNode<*, *>, input: Any?): NodeResult {
        val context = StepContext()
        @Suppress("UNCHECKED_CAST")
        val step = node.step as Step<Any?, Any?>
        return try {
            NodeResult(StepStatus.Succeeded, Result.success(step.run(input, context)), emptyList(), context.logs)
        } catch (exception: CancellationException) {
            NodeResult(StepStatus.Cancelled, Result.failure(exception), emptyList(), context.logs)
        } catch (exception: Exception) {
            NodeResult(StepStatus.Failed, Result.failure(exception), emptyList(), context.logs)
        }
    }

    /** Each node's output feeds the next; the first that doesn't succeed stops the rest, which never run. */
    private suspend fun executeSequence(node: SequenceNode<*, *>, input: Any?, path: String): NodeResult {
        val records = mutableListOf<StepRecord>()
        var current: Result<Any?> = Result.success(input)
        var status = StepStatus.Succeeded
        for (child in node.chain.nodes) {
            if (status != StepStatus.Succeeded) {
                records += skipped(child, "$path/${child.name}", StepStatus.NotRun).record
                continue
            }
            val outcome = execute(child, current.getOrThrow(), path)
            records += outcome.record
            current = outcome.result
            status = outcome.record.status
        }
        return NodeResult(status, current, records, emptyList())
    }

    /** Every branch on the same input at once; the first failure cancels the branches still running. */
    private suspend fun executeParallel(node: ParallelNode<*, *>, input: Any?, path: String): NodeResult = coroutineScope {
        val outcomes = arrayOfNulls<Outcome>(node.branches.size)
        lateinit var branchJobs: List<Job>
        // Started only once every job exists, so a failing branch can cancel the others
        branchJobs = node.branches.mapIndexed { index, branch ->
            launch(start = CoroutineStart.LAZY) {
                val outcome = execute(branch, input, path)
                outcomes[index] = outcome
                if (outcome.record.status == StepStatus.Failed) branchJobs.filterIndexed { other, _ -> other != index }.forEach { it.cancel() }
            }
        }
        branchJobs.forEach { it.start() }
        branchJobs.joinAll()
        val records = node.branches.mapIndexed { index, branch ->
            outcomes[index]?.record ?: skipped(branch, "$path/${branch.name}", StepStatus.Cancelled).record
        }
        val notSucceeded = records.firstOrNull { it.status == StepStatus.Failed } ?: records.firstOrNull { it.status != StepStatus.Succeeded }
        if (notSucceeded == null) {
            NodeResult(StepStatus.Succeeded, Result.success(records.map { it.output }), records, emptyList())
        } else {
            val error = notSucceeded.error ?: CancellationException("${notSucceeded.path} was cancelled")
            NodeResult(notSucceeded.status, Result.failure(error), records, emptyList())
        }
    }

    /** The record of a node that didn't run, and of everything inside it, which didn't run either. */
    private fun skipped(node: PipelineNode<*, *>, path: String, status: StepStatus): Outcome {
        val children = when (node) {
            is TaskNode<*, *> -> emptyList()
            is SequenceNode<*, *> -> node.chain.nodes
            is ParallelNode<*, *> -> node.branches
        }.map { child -> skipped(child, "$path/${child.name}", StepStatus.NotRun).record }
        val record = StepRecord(path, node.name, node.describe().kind, status, null, null, null, null, null, emptyList(), children, node)
        return Outcome(record, Result.failure(CancellationException("$path didn't run")))
    }
}
