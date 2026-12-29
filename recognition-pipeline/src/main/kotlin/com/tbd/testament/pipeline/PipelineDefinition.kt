package com.tbd.testament.pipeline

import java.util.Collections
import java.util.IdentityHashMap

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

    internal val logs: List<String> get() = logLines.toList()

    fun log(message: String) {
        logLines += message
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
    internal abstract fun describe(): NodeDescription
}

internal class TaskNode<I, O>(val step: Step<I, O>) : PipelineNode<I, O>() {
    override val name get() = step.name

    override fun describe() = NodeDescription(name, NodeKind.Task, emptyList())
}

internal class SequenceNode<I, O>(override val name: String, val chain: PipelineChain<I, O>) : PipelineNode<I, O>() {
    override fun describe() = NodeDescription(name, NodeKind.Sequence, chain.nodes.map { it.describe() })
}

/** Runs every branch on the same input and collects their outputs in branch order. */
internal class ParallelNode<I, O>(override val name: String, val branches: List<PipelineNode<I, O>>) :
    PipelineNode<I, List<O>>() {
    override fun describe() = NodeDescription(name, NodeKind.Parallel, branches.map { it.describe() })
}

internal enum class NodeKind { Task, Sequence, Parallel }

internal data class NodeDescription(val name: String, val kind: NodeKind, val children: List<NodeDescription>)

/**
 * Nodes joined with [then], each output feeding the next input; the compiler checks they fit. Becomes a node once
 * named with [sequence].
 */
class PipelineChain<I, O> internal constructor(internal val nodes: List<PipelineNode<*, *>>)

fun <I, O> task(step: Step<I, O>): PipelineNode<I, O> = TaskNode(step)

fun <I, O> sequence(name: String, chain: PipelineChain<I, O>): PipelineNode<I, O> =
    SequenceNode(name, chain).also { requireWellFormed(it) }

/** A sequence of one node, for when it needs a name of its own in the path. */
fun <I, O> sequence(name: String, node: PipelineNode<I, O>): PipelineNode<I, O> = sequence(name, PipelineChain(listOf(node)))

fun <I, O> parallel(name: String, branches: List<PipelineNode<I, O>>): PipelineNode<I, List<O>> =
    ParallelNode(name, branches).also { requireWellFormed(it) }

/**
 * Every node appears once and every path is unique, so each step has one record and one output per run: a name is
 * non-blank, has no `/` (the path separator), and differs from its siblings'.
 */
private fun requireWellFormed(root: PipelineNode<*, *>) {
    val seen = Collections.newSetFromMap(IdentityHashMap<PipelineNode<*, *>, Boolean>())
    fun visit(node: PipelineNode<*, *>) {
        require(node.name.isNotBlank()) { "A node in ${root.name} has a blank name" }
        require('/' !in node.name) { "${node.name} in ${root.name} contains '/', which separates a path's names" }
        require(seen.add(node)) { "${node.name} is used more than once in ${root.name}; give each place its own node" }
        val children = when (node) {
            is TaskNode<*, *> -> emptyList()
            is SequenceNode<*, *> -> node.chain.nodes
            is ParallelNode<*, *> -> node.branches
        }
        // Visiting first reports a node placed twice as itself, rather than as two steps sharing a name
        children.forEach(::visit)
        val repeatedNames = children.groupBy { it.name }.filterValues { it.size > 1 }.keys
        require(repeatedNames.isEmpty()) { "${node.name} has more than one step named ${repeatedNames.joinToString()}" }
    }
    visit(root)
}

infix fun <I, M, O> PipelineNode<I, M>.then(next: PipelineNode<M, O>): PipelineChain<I, O> = PipelineChain(listOf(this, next))

infix fun <I, M, O> PipelineChain<I, M>.then(next: PipelineNode<M, O>): PipelineChain<I, O> = PipelineChain(nodes + next)
