package com.tbd.testament.pipeline

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What the engine promises any pipeline, checked against a throwaway one. Recognition never exercises failures or
 * cancellation, so they're covered here.
 */
class PipelineEngineContractTest {

    private class StepOf<I, O>(override val name: String, private val action: suspend StepContext.(I) -> O) : Step<I, O> {
        override suspend fun run(input: I, context: StepContext) = context.action(input)
    }

    private val runner = PipelineRunner()

    private fun <I, O> run(pipeline: PipelineNode<I, O>, input: I) = runBlocking { runner.run(pipeline, input) }

    private val addOne = task(StepOf<Int, Int>("AddOne") { log("adding one to $it"); it + 1 })
    private val double = task(StepOf<Int, Int>("Double") { it * 2 })
    private val describe = task(StepOf<Int, String>("Describe") { "result $it" })

    @Test
    fun aSequenceFeedsEachOutputIntoTheNextAndRecordsEveryStep() {
        val pipeline = sequence("Calculate", addOne then double then describe)

        val execution = run(pipeline, 3)

        assertEquals("result 8", execution.output)
        assertEquals(
            listOf("Calculate" to StepStatus.Succeeded, "Calculate/AddOne" to StepStatus.Succeeded,
                "Calculate/Double" to StepStatus.Succeeded, "Calculate/Describe" to StepStatus.Succeeded),
            execution.records.map { it.path to it.status },
        )
        val addOneRecord = execution.records.single { it.name == "AddOne" }
        assertEquals(listOf(3, 4, listOf("adding one to 3")), listOf(addOneRecord.input, addOneRecord.output, addOneRecord.logs))
        assertEquals(8, execution.outputOf(double))
    }

    @Test
    fun aParallelRunsItsBranchesAtOnceOnTheSameInputAndKeepsTheirOrder() {
        // Each branch waits for the other to start, so this only finishes if they run at the same time
        val firstStarted = CompletableDeferred<Unit>()
        val secondStarted = CompletableDeferred<Unit>()
        val first = task(StepOf<Int, Int>("First") { firstStarted.complete(Unit); secondStarted.await(); it + 1 })
        val second = task(StepOf<Int, Int>("Second") { secondStarted.complete(Unit); firstStarted.await(); it + 2 })

        val execution = runBlocking { withTimeout(5_000) { runner.run(parallel("Both", listOf(first, second)), 10) } }

        assertEquals(listOf(11, 12), execution.output)
    }

    @Test
    fun aFailureFailsTheRunSkipsTheRestOfItsSequenceAndCancelsOtherBranches() {
        val failing = task(StepOf<Int, Int>("Fail") { throw IllegalStateException("bad input $it") })
        val slow = task(StepOf<Int, Int>("Slow") { awaitCancellation() })
        val pipeline = sequence("Calculate", addOne then parallel("Branches", listOf(sequence("FailingBranch", failing then double), slow)) then
            task(StepOf<List<Int>, Int>("Sum") { it.sum() }))

        val execution = run(pipeline, 1)

        assertFalse(execution.succeeded)
        assertEquals("bad input 2", execution.failure?.message)
        val statusesByPath = execution.records.associate { it.path to it.status }
        assertEquals(StepStatus.Failed, statusesByPath["Calculate/Branches/FailingBranch/Fail"])
        assertEquals(StepStatus.NotRun, statusesByPath["Calculate/Branches/FailingBranch/Double"])
        assertEquals(StepStatus.Cancelled, statusesByPath["Calculate/Branches/Slow"])
        assertEquals(StepStatus.NotRun, statusesByPath["Calculate/Sum"])
        assertEquals(StepStatus.Failed, statusesByPath["Calculate"])
    }

    @Test
    fun aNodeUsedInSeveralPlacesHasAnOutputForEach() {
        val execution = run(sequence("Twice", addOne then addOne), 0)

        assertEquals(listOf(1, 2), execution.outputsOf(addOne))
    }

    @Test
    fun theGraphCanBeReadWithoutRunningIt() {
        val pipeline = sequence("Calculate", addOne then parallel("Branches", listOf(double, addOne)))

        assertEquals(
            NodeDescription("Calculate", NodeKind.Sequence, listOf(
                NodeDescription("AddOne", NodeKind.Task, emptyList()),
                NodeDescription("Branches", NodeKind.Parallel, listOf(
                    NodeDescription("Double", NodeKind.Task, emptyList()),
                    NodeDescription("AddOne", NodeKind.Task, emptyList()),
                )),
            )),
            pipeline.describe(),
        )
    }

    @Test
    fun cancellingTheCallerCancelsTheRun() {
        val started = CompletableDeferred<Unit>()
        val waiting = task(StepOf<Int, Int>("Wait") { started.complete(Unit); awaitCancellation() })
        var cancelled = false

        runBlocking {
            val run = launch {
                try {
                    runner.run(sequence("Waiting", chainOf(waiting)), 0)
                } catch (exception: CancellationException) {
                    cancelled = true
                    throw exception
                }
            }
            started.await()
            run.cancel()
            run.join()
        }

        assertTrue(cancelled)
    }
}
