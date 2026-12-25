package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.recognition.rules.KnownNameRule
import com.tbd.testament.documents.recognition.rules.TextPatternRule
import org.junit.Assert.assertEquals
import org.junit.Test

class FieldTest {

    private val digitsRule = TextPatternRule(Regex("""\d+"""), score = 0.5, name = "digits") { it.value.toInt().takeIf { number -> number > 0 } }

    @Test
    fun textPatternRuleSkipsMatchesItCannotConvertAndScoresAndNamesTheRest() {
        assertEquals(
            listOf(FieldCandidate(7, 0.5, listOf(RuleMatch("digits", 0.5))), FieldCandidate(42, 0.5, listOf(RuleMatch("digits", 0.5)))),
            digitsRule.findCandidates(documentOfLines("0 7 42"))
        )
    }

    @Test
    fun knownNameRuleListsMentionsEarliestFirstAndIgnoresNamesInsideLongerOnes() {
        val bankRule = KnownNameRule(
            mapOf(
                "Bank of India" to listOf("Bank of India"),
                "State Bank of India" to listOf("State Bank of India", "SBI"),
                "Canara Bank" to listOf("Canara Bank"),
            ),
            score = 0.9,
            name = "bank name",
        )

        assertEquals(
            listOf(FieldCandidate("Canara Bank", 0.9, listOf(RuleMatch("bank name", 0.9))), FieldCandidate("State Bank of India", 0.9, listOf(RuleMatch("bank name", 0.9)))),
            bankRule.findCandidates(documentOfLines("Canara Bank", "Transfer from State Bank of India"))
        )
    }

    @Test
    fun knownNameRuleMatchesAliasesAcrossLineBreaksAndCase() {
        val bankRule = KnownNameRule(mapOf("State Bank of India" to listOf("State Bank of India", "SBI")), score = 0.9, name = "bank name")
        val stateBankOfIndia = FieldCandidate("State Bank of India", 0.9, listOf(RuleMatch("bank name", 0.9)))

        assertEquals(
            listOf(stateBankOfIndia, stateBankOfIndia),
            bankRule.findCandidates(documentOfLines("sbi branch", "STATE BANK OF INDIA"))
        )
    }

    @Test
    fun fieldListsHighestScoreFirstAndEachValueOnceWithItsBestScore() {
        val field = Field(listOf(digitsRule, FieldRule { _ -> listOf(FieldCandidate(99, 0.8), FieldCandidate(7, 0.9)) }))

        assertEquals(listOf(7 to 0.9, 99 to 0.8), field.findCandidates(documentOfLines("7")).map { it.value to it.score })
    }

    @Test
    fun fieldKeepsEveryRuleThatFoundAValueStrongestFirst() {
        val strongerRule = FieldRule { _ -> listOf(FieldCandidate(7, 0.9, listOf(RuleMatch("labelled number", 0.9)))) }
        val field = Field(listOf(digitsRule, strongerRule))

        assertEquals(listOf(FieldCandidate(7, 0.9, listOf(RuleMatch("labelled number", 0.9), RuleMatch("digits", 0.5)))), field.findCandidates(documentOfLines("7")))
    }

    @Test
    fun fieldDropsCandidatesThatFailItsCheck() {
        val field = Field(rules = listOf(digitsRule), isValid = { it < 100 })

        assertEquals(listOf(7), field.findCandidates(documentOfLines("7 420")).map { it.value })
    }

    @Test
    fun fieldWithNoMatchesHasNoCandidates() {
        assertEquals(emptyList<FieldCandidate<Int>>(), Field(listOf(digitsRule)).findCandidates(documentOfLines("none")))
    }
}
