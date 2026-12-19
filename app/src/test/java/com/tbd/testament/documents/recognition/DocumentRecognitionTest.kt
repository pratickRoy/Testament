package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentRecognitionTest {

    private val digitsRule = TextPatternRule(Regex("""\d+"""), score = 0.5) { it.value.toInt().takeIf { number -> number > 0 } }

    private class FixedScoreCandidate(override val score: Double) : TestamentDocumentCandidate {
        override val fieldCandidates = emptyList<List<FieldCandidate<*>>>()
        override fun resolve(): TestamentDocument? = null
    }

    private fun finderOf(candidate: TestamentDocumentCandidate?) = object : TestamentDocumentCandidateFinder {
        override suspend fun find(document: Document) = candidate
    }

    private fun recognize(vararg candidates: TestamentDocumentCandidate?) = runBlocking {
        TestamentDocumentRecognition(candidates.map { finderOf(it) }.toSet()).findCandidates(documentOfLines("anything"))
    }

    @Test
    fun textPatternRuleSkipsMatchesItCannotConvertAndScoresTheRest() = runBlocking {
        assertEquals(
            listOf(FieldCandidate(7, 0.5), FieldCandidate(42, 0.5)),
            digitsRule.findCandidates(documentOfLines("0 7 42"), FieldRuleContext())
        )
    }

    @Test
    fun knownNameRuleListsMentionsEarliestFirstAndIgnoresNamesInsideLongerOnes() = runBlocking {
        val bankRule = KnownNameRule(
            mapOf(
                "Bank of India" to listOf("Bank of India"),
                "State Bank of India" to listOf("State Bank of India", "SBI"),
                "Canara Bank" to listOf("Canara Bank"),
            ),
            score = 0.9,
        )

        assertEquals(
            listOf(FieldCandidate("Canara Bank", 0.9), FieldCandidate("State Bank of India", 0.9)),
            bankRule.findCandidates(documentOfLines("Canara Bank", "Transfer from State Bank of India"), FieldRuleContext())
        )
    }

    @Test
    fun fieldListsHighestScoreFirstAndEachValueOnceWithItsBestScore() = runBlocking {
        val field = Field(listOf(digitsRule, FieldRule { _, _ -> listOf(FieldCandidate(99, 0.8), FieldCandidate(7, 0.9)) }))

        assertEquals(
            listOf(FieldCandidate(7, 0.9), FieldCandidate(99, 0.8)),
            field.findCandidates(documentOfLines("7"), FieldRuleContext())
        )
    }

    @Test
    fun fullMatchScorerScoresByFieldCountAndRejectsAnyMissingField() {
        assertEquals(2.0, FullMatchScorer.score(listOf(listOf(FieldCandidate(1, 0.5)), listOf(FieldCandidate(2, 0.5)))))
        assertNull(FullMatchScorer.score(listOf(listOf(FieldCandidate(1, 0.5)), emptyList())))
    }

    @Test
    fun highestScoringCandidateWins() {
        val larger = FixedScoreCandidate(4.0)

        assertEquals(listOf(larger), recognize(FixedScoreCandidate(3.0), larger, null))
    }

    @Test
    fun tiedCandidatesAreAllReturned() {
        val first = FixedScoreCandidate(3.0)
        val second = FixedScoreCandidate(3.0)

        assertEquals(setOf(first, second), recognize(first, second).toSet())
    }

    @Test
    fun noCandidatesWhenNoFinderMatches() {
        assertEquals(emptyList<TestamentDocumentCandidate>(), recognize(null))
    }
}
