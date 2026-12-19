package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document
import com.tbd.testament.documents.recognition.rules.KnownNameRule
import com.tbd.testament.documents.recognition.rules.TextPatternRule
import com.tbd.testament.documents.recognition.validators.LengthValidator
import com.tbd.testament.documents.recognition.validators.MinimumDigitsValidator
import com.tbd.testament.documents.recognition.validators.OneOfValidator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentRecognitionTest {

    private val digitsRule = TextPatternRule(Regex("""\d+"""), score = 0.5) { it.value.toInt().takeIf { number -> number > 0 } }

    private class FixedScoreCandidate(override val score: Double) : TestamentDocumentCandidate {
        override val fieldCandidates = emptyList<List<FieldCandidate<*>>>()
        override fun resolve(): TestamentDocument? = null
    }

    private fun finderOf(vararg candidates: TestamentDocumentCandidate) = object : TestamentDocumentCandidateFinder {
        override suspend fun find(document: Document) = candidates.toList()
    }

    private fun recognize(vararg finders: TestamentDocumentCandidateFinder) = runBlocking {
        TestamentDocumentRecognition(finders.toList()).findCandidates(documentOfLines("anything"))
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
    fun fieldDropsCandidatesThatFailItsValidators() = runBlocking {
        val field = Field(rules = listOf(digitsRule), validators = listOf(FieldValidator { it < 100 }))

        assertEquals(listOf(FieldCandidate(7, 0.5)), field.findCandidates(documentOfLines("7 420"), FieldRuleContext()))
    }

    @Test
    fun validatorsCheckLengthDigitsAndAllowedValues() {
        assertTrue(LengthValidator(3..4).isValid("1234"))
        assertFalse(LengthValidator(3..4).isValid("12345"))
        assertTrue(MinimumDigitsValidator(2).isValid("XX12"))
        assertFalse(MinimumDigitsValidator(2).isValid("XXX1"))
        assertTrue(OneOfValidator(listOf("Axis Bank")).isValid("Axis Bank"))
        assertFalse(OneOfValidator(listOf("Axis Bank")).isValid("Bank of Axis"))
    }

    @Test
    fun fullMatchScorerAddsUpEachFieldsBestScore() {
        val fieldCandidates = listOf(listOf(FieldCandidate(1, 0.5), FieldCandidate(2, 0.75)), listOf(FieldCandidate(3, 0.25)))

        assertEquals(1.0, FullMatchScorer.score(fieldCandidates))
    }

    @Test
    fun fullMatchScorerRejectsAnEmptyFieldOrAFieldScoredZero() {
        assertNull(FullMatchScorer.score(listOf(listOf(FieldCandidate(1, 0.5)), emptyList())))
        assertNull(FullMatchScorer.score(listOf(listOf(FieldCandidate(1, 0.5)), listOf(FieldCandidate(2, 0.0)))))
    }

    @Test
    fun highestScoringCandidateWins() {
        val stronger = FixedScoreCandidate(2.7)

        assertEquals(listOf(stronger), recognize(finderOf(FixedScoreCandidate(1.2), stronger)))
    }

    @Test
    fun tiedCandidatesAreAllReturned() {
        val first = FixedScoreCandidate(3.0)
        val second = FixedScoreCandidate(3.0)

        assertEquals(setOf(first, second), recognize(finderOf(first, second)).toSet())
    }

    @Test
    fun laterFinderRunsOnlyWhenEarlierOnesFindNothing() {
        val fromSecondFinder = FixedScoreCandidate(1.0)
        val fromThirdFinder = FixedScoreCandidate(5.0)

        assertEquals(listOf(fromSecondFinder), recognize(finderOf(), finderOf(fromSecondFinder), finderOf(fromThirdFinder)))
    }

    @Test
    fun noCandidatesWhenNoFinderMatches() {
        assertEquals(emptyList<TestamentDocumentCandidate>(), recognize(finderOf(), finderOf()))
    }
}
