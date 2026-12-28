package com.tbd.testament.pipeline

/**
 * One business action: takes the previous step's output and returns the next step's input. Named for what it does,
 * e.g. FindCandidateBankNames.
 */
interface Step<I, O> {
    val name: String

    suspend fun run(input: I, context: StepContext): O
}

/** What a running step can do besides return its output: leave log lines in its record of the run. */
class StepContext internal constructor() {
    private val logLines = mutableListOf<String>()

    internal val logs: List<String> get() = synchronized(logLines) { logLines.toList() }

    fun log(message: String) {
        synchronized(logLines) { logLines += message }
    }
}

/**
 * A predefined part of a pipeline, like a state in AWS Step Functions: a [TaskNode] runs one step, a [SequenceNode]
 * runs its parts one after another, and a [ParallelNode] runs fixed branches side by side. The whole graph is built
 * before anything runs, and PipelineRunner runs it.
 */
sealed class PipelineNode<I, O> {
    abstract val name: String

    /** The node and what's inside it, readable without running it, e.g. to draw the graph. */
    abstract fun describe(): NodeDescription
}

class TaskNode<I, O> internal constructor(val step: Step<I, O>) : PipelineNode<I, O>() {
    override val name get() = step.name

    override fun describe() = NodeDescription(name, NodeKind.Task, emptyList())
}

class SequenceNode<I, O> internal constructor(override val name: String, internal val chain: PipelineChain<I, O>) : PipelineNode<I, O>() {
    override fun describe() = NodeDescription(name, NodeKind.Sequence, chain.nodes.map { it.describe() })
}

/** Runs every branch on the same input and collects their outputs in branch order. */
class ParallelNode<I, O> internal constructor(override val name: String, internal val branches: List<PipelineNode<I, O>>) :
    PipelineNode<I, List<O>>() {
    override fun describe() = NodeDescription(name, NodeKind.Parallel, branches.map { it.describe() })
}

enum class NodeKind { Task, Sequence, Parallel }

data class NodeDescription(val name: String, val kind: NodeKind, val children: List<NodeDescription>)

/**
 * Nodes joined with [then], each output feeding the next input; the compiler checks they fit. Becomes a node once
 * named with [sequence].
 */
class PipelineChain<I, O> internal constructor(internal val nodes: List<PipelineNode<*, *>>)

fun <I, O> task(step: Step<I, O>): PipelineNode<I, O> = TaskNode(step)

fun <I, O> sequence(name: String, chain: PipelineChain<I, O>): PipelineNode<I, O> = SequenceNode(name, chain)

fun <I, O> parallel(name: String, branches: List<PipelineNode<I, O>>): PipelineNode<I, List<O>> = ParallelNode(name, branches)

infix fun <I, M, O> PipelineNode<I, M>.then(next: PipelineNode<M, O>): PipelineChain<I, O> = PipelineChain(listOf(this, next))

infix fun <I, M, O> PipelineChain<I, M>.then(next: PipelineNode<M, O>): PipelineChain<I, O> = PipelineChain(nodes + next)

/** A single node as a chain, for a sequence of one. */
fun <I, O> chainOf(node: PipelineNode<I, O>): PipelineChain<I, O> = PipelineChain(listOf(node))
