package com.tbd.testament.pipeline

import java.time.Duration
import java.time.Instant

/**
 * One run of a pipeline: its output, or the failure that stopped it, and the record of every node, like an AWS Step
 * Functions execution history. Kept in memory only; it holds whatever flowed through the pipeline.
 */
class Execution<O> internal constructor(
    private val result: Result<O>,
    val history: StepRecord,
) {
    val succeeded get() = result.isSuccess

    /** The pipeline's output; throws the step's failure if the run failed. */
    val output: O get() = result.getOrThrow()

    val failure: Throwable? get() = result.exceptionOrNull()

    /** Every record in the run, depth first, the whole pipeline's first. */
    val records: List<StepRecord> get() = history.withDescendants()

    /** The output of each run of [node], in the order they ran; a node reused in several places runs once per place. */
    @Suppress("UNCHECKED_CAST")
    fun <T> outputsOf(node: PipelineNode<*, T>): List<T> =
        records.filter { it.node === node && it.status == StepStatus.Succeeded }.map { it.output as T }

    /** The output of [node], which must have run successfully exactly once. */
    fun <T> outputOf(node: PipelineNode<*, T>): T = outputsOf(node).single()
}

enum class StepStatus {
    Succeeded,
    Failed,

    /** Stopped because a parallel branch failed, or the whole run was cancelled. */
    Cancelled,

    /** Never started, because an earlier node in its sequence failed or was cancelled. */
    NotRun,
}

/**
 * What one node did in a run. [path] names it from the top, e.g. `RecognizeDocument/CheckEachAssetType/SavingsAccount`,
 * and [children] are the records of the nodes inside a sequence or parallel.
 */
data class StepRecord(
    val path: String,
    val name: String,
    val kind: NodeKind,
    val status: StepStatus,
    val input: Any?,
    val output: Any?,
    val error: Throwable?,
    val startedAt: Instant?,
    val duration: Duration?,
    val logs: List<String>,
    val children: List<StepRecord>,
    internal val node: PipelineNode<*, *>,
) {
    fun withDescendants(): List<StepRecord> = listOf(this) + children.flatMap { it.withDescendants() }
}
