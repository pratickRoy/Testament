package com.tbd.testament.pipeline

import java.time.Duration
import java.time.Instant

/**
 * One run of a pipeline: its output, or the failure that stopped it, and the record of every node, like an AWS Step
 * Functions execution history. Kept in memory only; it holds whatever flowed through the pipeline.
 */
class Execution<O> internal constructor(
    private val result: Result<O>,
    internal val history: StepRecord,
) {
    val isSuccessful get() = result.isSuccess

    /** The pipeline's output; throws the step's failure if the run failed. */
    val output: O get() = result.getOrThrow()

    val failure: Throwable? get() = result.exceptionOrNull()

    /** Every record in the run, depth first, the whole pipeline's first. */
    private val records: List<StepRecord> get() = history.withDescendants()

    /**
     * The output of [node], an intermediate step's included, e.g. a candidate a later step filtered out. Throws if the
     * node didn't succeed in this run; its record says why.
     */
    @Suppress("UNCHECKED_CAST")
    internal fun <T> outputOf(node: PipelineNode<*, T>): T {
        val record = records.single { it.node === node }
        check(record.status == StepStatus.Succeeded) { "${record.path} didn't succeed: ${record.status}" }
        return record.output as T
    }
}

internal enum class StepStatus {
    Succeeded,
    Failed,

    /** Stopped because a parallel branch failed, or the whole run was cancelled. */
    Cancelled,

    /** Never started, because an earlier node in its sequence failed or was cancelled. */
    NotRun,
}

/**
 * What one node did in a run. [path] names it from the top, e.g. `RecognizeDocument/CheckEachEstateItemType/SavingsAccount`,
 * and [children] are the records of the nodes inside a sequence or parallel.
 */
internal data class StepRecord(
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
