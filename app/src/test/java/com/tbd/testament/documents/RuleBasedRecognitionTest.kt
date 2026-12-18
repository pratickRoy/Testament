package com.tbd.testament.documents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RuleBasedRecognitionTest {

    private fun documentOf(vararg lines: String) = Document(
        name = "test.pdf",
        pages = listOf(
            DocumentPage(800, 1200, lines.mapIndexed { index, line ->
                DocumentLine(line, DocumentBounds(left = 0, top = index * 30, right = 800, bottom = index * 30 + 20))
            })
        )
    )

    private val digitsRule = TextPatternRule(Regex("""\d+""")) { it.value.toInt().takeIf { number -> number > 0 } }

    @Test
    fun textPatternRuleSkipsMatchesItCannotConvert() {
        assertEquals(
            listOf(FieldCandidate(7), FieldCandidate(42)),
            digitsRule.findCandidates(documentOf("0 7 42"))
        )
    }

    @Test
    fun knownNameRuleListsMentionsEarliestFirstAndIgnoresNamesInsideLongerOnes() {
        val bankRule = KnownNameRule(
            mapOf(
                "Bank of India" to listOf("Bank of India"),
                "State Bank of India" to listOf("State Bank of India", "SBI"),
                "Canara Bank" to listOf("Canara Bank"),
            )
        )

        assertEquals(
            listOf(FieldCandidate("Canara Bank"), FieldCandidate("State Bank of India")),
            bankRule.findCandidates(documentOf("Canara Bank", "Transfer from State Bank of India"))
        )
    }

    @Test
    fun fieldKeepsRuleOrderAndListsEachValueOnce() {
        val field = DocumentField("number", listOf(digitsRule, FieldRule { listOf(FieldCandidate(99), FieldCandidate(7)) }))

        assertEquals(
            listOf(FieldCandidate(7), FieldCandidate(99)),
            field.findCandidates(documentOf("7"))
        )
    }

    @Test
    fun fullMatchPolicyRejectsWhenAnyFieldHasNoCandidate() {
        val found = DocumentField("found", listOf(digitsRule))
        val missing = DocumentField("missing", listOf(FieldRule<Int> { emptyList() }))

        assertNull(FullMatchPolicy.chooseValues(mapOf(found to listOf(FieldCandidate(1)), missing to emptyList())))
    }

    @Test
    fun documentRecognitionReturnsWhicheverRecognizerMatches() {
        val savingsAccount = SavingsAccount("Axis Bank", "912010012345678", "1.00".toBigDecimal())
        val recognition = DocumentRecognition(setOf(DocumentRecognizer { null }, DocumentRecognizer { savingsAccount }))

        assertEquals(savingsAccount, recognition.recognize(documentOf("anything")))
    }
}
