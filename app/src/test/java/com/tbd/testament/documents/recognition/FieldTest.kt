package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.recognition.rules.KnownNameRule
import com.tbd.testament.documents.recognition.rules.TextPatternRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class FieldTest {

    private val digitsRule = TextPatternRule(Regex("""\d+"""), score = 0.5) { it.value.toInt().takeIf { number -> number > 0 } }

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
    fun knownNameRuleMatchesAliasesAcrossLineBreaksAndCase() = runBlocking {
        val bankRule = KnownNameRule(mapOf("State Bank of India" to listOf("State Bank of India", "SBI")), score = 0.9)

        assertEquals(
            listOf(FieldCandidate("State Bank of India", 0.9), FieldCandidate("State Bank of India", 0.9)),
            bankRule.findCandidates(documentOfLines("sbi branch", "STATE BANK OF INDIA"), FieldRuleContext())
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
    fun fieldDropsCandidatesThatFailItsCheck() = runBlocking {
        val field = Field(rules = listOf(digitsRule), isValid = { it < 100 })

        assertEquals(listOf(FieldCandidate(7, 0.5)), field.findCandidates(documentOfLines("7 420"), FieldRuleContext()))
    }

    @Test
    fun fieldWithNoMatchesHasNoCandidates() = runBlocking {
        assertEquals(emptyList<FieldCandidate<Int>>(), Field(listOf(digitsRule)).findCandidates(documentOfLines("none"), FieldRuleContext()))
    }
}
