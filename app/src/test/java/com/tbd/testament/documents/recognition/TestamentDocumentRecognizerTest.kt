package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class TestamentDocumentRecognizerTest {

    private class FixedScoreCandidate(override val score: Double?) : TestamentDocumentCandidate {
        override val documentType = TestamentDocument::class.java
        override val fieldCandidatesByPath = emptyMap<String, List<FieldCandidate<*>>>()
        override fun resolve(): TestamentDocument? = null
    }

    /** A finder that always finds the given candidates and counts how often it was asked. */
    private class FixedFinder(vararg candidates: TestamentDocumentCandidate) : TestamentDocumentCandidateFinder {
        private val candidates = candidates.toList()
        var timesAsked = 0

        override suspend fun find(document: Document): List<TestamentDocumentCandidate> {
            timesAsked++
            return candidates
        }
    }

    private fun recognition(vararg finders: TestamentDocumentCandidateFinder) = runBlocking {
        TestamentDocumentRecognizer(finders.toList()).recognize(documentOfLines("anything"))
    }

    private fun recognize(vararg finders: TestamentDocumentCandidateFinder) = recognition(*finders).pickedCandidates

    @Test
    fun keepsOnlyTheTopScoringCandidate() {
        val stronger = FixedScoreCandidate(2.7)

        assertEquals(listOf(stronger), recognize(FixedFinder(FixedScoreCandidate(1.2), stronger)))
    }

    @Test
    fun keepsEveryCandidateTiedForTheTopScore() {
        val first = FixedScoreCandidate(3.0)
        val second = FixedScoreCandidate(3.0)

        assertEquals(listOf(first, second), recognize(FixedFinder(first, second, FixedScoreCandidate(1.0))))
    }

    @Test
    fun neverPicksACandidateItsScorerRejected() {
        val accepted = FixedScoreCandidate(1.0)

        assertEquals(listOf(accepted), recognize(FixedFinder(FixedScoreCandidate(null), accepted)))
    }

    @Test
    fun movesToTheNextFinderWhenEarlierOnesFindOnlyRejectedCandidates() {
        val fromSecondFinder = FixedScoreCandidate(1.0)

        assertEquals(listOf(fromSecondFinder), recognize(FixedFinder(FixedScoreCandidate(null)), FixedFinder(fromSecondFinder)))
    }

    @Test
    fun movesToTheNextFinderOnlyWhenEarlierOnesFindNothing() {
        val fromSecondFinder = FixedScoreCandidate(1.0)
        val thirdFinder = FixedFinder(FixedScoreCandidate(5.0))

        assertEquals(listOf(fromSecondFinder), recognize(FixedFinder(), FixedFinder(fromSecondFinder), thirdFinder))
        assertEquals(0, thirdFinder.timesAsked)
    }

    @Test
    fun keepsEveryCandidateFromEveryFinderThatRan() {
        val rejected = FixedScoreCandidate(null)
        val fromSecondFinder = FixedScoreCandidate(1.0)

        assertEquals(listOf(rejected, fromSecondFinder), recognition(FixedFinder(rejected), FixedFinder(fromSecondFinder), FixedFinder(FixedScoreCandidate(5.0))).everyCandidate)
    }

    @Test
    fun findsNothingWhenNoFinderMatches() {
        assertEquals(emptyList<TestamentDocumentCandidate>(), recognize(FixedFinder(), FixedFinder()))
    }

    @Test
    fun findsNothingWithNoFinders() {
        assertEquals(emptyList<TestamentDocumentCandidate>(), recognize())
    }
}
