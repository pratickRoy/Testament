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

    private val savingsAccount = SavingsAccount("Axis Bank", "912010012345678", "1.00".toBigDecimal())

    /** A type whose every field finds the document's numbers, built into a fixed object. */
    private class NumbersType(fieldCount: Int, rule: FieldRule<Int>, private val created: RecognizedDocument) :
        DocumentType<RecognizedDocument> {
        override val fields = (1..fieldCount).map { DocumentField("number$it", listOf(rule)) }
        override fun create(foundValues: FoundValues) = created
    }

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
    fun fullMatchPolicyScoresByFieldCountAndRejectsAnyMissingField() {
        val first = DocumentField("first", listOf(digitsRule))
        val second = DocumentField("second", listOf(digitsRule))

        assertEquals(2, FullMatchPolicy.score(mapOf(first to listOf(FieldCandidate(1)), second to listOf(FieldCandidate(2)))))
        assertNull(FullMatchPolicy.score(mapOf(first to listOf(FieldCandidate(1)), second to emptyList())))
    }

    @Test
    fun candidateResolvesOnlyWhenEveryFieldHasOneValue() {
        val type = NumbersType(fieldCount = 1, rule = digitsRule, created = savingsAccount)

        assertEquals(savingsAccount, RuleBasedRecognizer(type).findCandidate(documentOf("7"))?.resolve())
        assertNull(RuleBasedRecognizer(type).findCandidate(documentOf("7 8"))?.resolve())
    }

    @Test
    fun typeWithMoreMatchedFieldsWins() {
        val smallerType = RuleBasedRecognizer(NumbersType(fieldCount = 3, rule = digitsRule, created = savingsAccount))
        val largerType = NumbersType(fieldCount = 4, rule = digitsRule, created = savingsAccount)
        val recognition = DocumentRecognition(setOf(smallerType, RuleBasedRecognizer(largerType)))

        assertEquals(listOf(largerType), recognition.findCandidates(documentOf("7")).map { it.documentType })
    }

    @Test
    fun tiedTypesAreAllReturnedAsCandidates() {
        val firstType = NumbersType(fieldCount = 3, rule = digitsRule, created = savingsAccount)
        val secondType = NumbersType(fieldCount = 3, rule = digitsRule, created = savingsAccount)
        val recognition = DocumentRecognition(setOf(RuleBasedRecognizer(firstType), RuleBasedRecognizer(secondType)))

        assertEquals(
            setOf(firstType, secondType),
            recognition.findCandidates(documentOf("7")).map { it.documentType }.toSet()
        )
    }

    @Test
    fun noCandidatesWhenNothingMatches() {
        val recognition = DocumentRecognition(setOf(RuleBasedRecognizer(NumbersType(1, digitsRule, savingsAccount))))

        assertEquals(emptyList<DocumentCandidate>(), recognition.findCandidates(documentOf("no numbers here")))
    }
}
