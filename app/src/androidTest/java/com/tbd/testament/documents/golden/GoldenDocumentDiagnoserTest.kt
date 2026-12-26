package com.tbd.testament.documents.golden

import com.tbd.testament.documents.SavingsAccount
import com.tbd.testament.documents.recognition.FieldCandidate
import com.tbd.testament.documents.recognition.RuleMatch
import com.tbd.testament.documents.recognition.TestamentDocument
import com.tbd.testament.documents.recognition.TestamentDocumentCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Beside GoldenDocumentTest, since it's only used there. */
class GoldenDocumentDiagnoserTest {

    private data class FixedCandidate(
        override val documentType: Class<out TestamentDocument>,
        override val score: Double?,
        override val fieldCandidatesByPath: Map<String, List<FieldCandidate<*>>>,
    ) : TestamentDocumentCandidate {
        override fun resolve(): TestamentDocument? = null
    }

    /** Another document type, so a wrong type can be picked. */
    private class OtherDocument : TestamentDocument

    private val diagnoser = GoldenDocumentDiagnoser()

    private fun option(value: Any, score: Double) = FieldCandidate(value, score, listOf(RuleMatch("rule", score)))

    private fun savingsAccount(score: Double?, vararg optionsByPath: Pair<String, List<FieldCandidate<*>>>) =
        FixedCandidate(SavingsAccount::class.java, score, mapOf(*optionsByPath))

    private fun answers(vararg valuesByPath: Pair<String, String?>) = GoldenDocumentAnswers("SavingsAccount", mapOf(*valuesByPath))

    private fun fieldOutcome(expectedValue: String?, vararg options: FieldCandidate<*>): GoldenFieldOutcome {
        val candidate = savingsAccount(2.0, "bankName" to options.toList())
        return diagnoser.diagnose(answers("bankName" to expectedValue), listOf(candidate), listOf(candidate)).fieldDiagnoses.single().outcome
    }

    @Test
    fun fieldOutcomeFollowsTheRubric() {
        assertEquals(GoldenFieldOutcome.Correct, fieldOutcome("Axis Bank", option("Axis Bank", 0.9)))
        assertEquals(GoldenFieldOutcome.CorrectlyEmpty, fieldOutcome(null))
        assertEquals(GoldenFieldOutcome.RightButAsks, fieldOutcome("Axis Bank", option("Axis Bank", 0.9), option("Canara Bank", 0.8)))
        assertEquals(GoldenFieldOutcome.RankedWrong, fieldOutcome("Axis Bank", option("Canara Bank", 0.9), option("Axis Bank", 0.8)))
        assertEquals(GoldenFieldOutcome.Wrong, fieldOutcome("Axis Bank", option("Canara Bank", 0.9)))
        assertEquals(GoldenFieldOutcome.Missed, fieldOutcome("Axis Bank"))
        assertEquals(GoldenFieldOutcome.Invented, fieldOutcome(null, option("Canara Bank", 0.9)))
    }

    @Test
    fun amountsMatchByValue() {
        assertEquals(GoldenFieldOutcome.Correct, fieldOutcome("1250.5", option("1250.50".toBigDecimal(), 0.9)))
    }

    @Test
    fun amountsMatchWithTheirDigitGrouping() {
        assertEquals(GoldenFieldOutcome.Correct, fieldOutcome("1,250.50", option("1250.50".toBigDecimal(), 0.9)))
        assertEquals(GoldenFieldOutcome.Correct, fieldOutcome("1,00,000.00", option("100000".toBigDecimal(), 0.9)))
        assertEquals(GoldenFieldOutcome.Wrong, fieldOutcome("1,00,000.00", option("10000".toBigDecimal(), 0.9)))
    }

    @Test
    fun diagnosesFieldsOfATypeItsScorerRejected() {
        val rejected = savingsAccount(null, "account.number" to listOf(option("912010012345678", 0.9)), "account.currentBalance" to emptyList())

        val diagnosis = diagnoser.diagnose(
            answers("account.number" to "912010012345678", "account.currentBalance" to "1250.50"),
            pickedCandidates = emptyList(),
            everyCandidate = listOf(rejected),
        )

        assertEquals(GoldenDocumentOutcome.Missed, diagnosis.outcome)
        assertEquals(listOf(GoldenFieldOutcome.Correct, GoldenFieldOutcome.Missed), diagnosis.fieldDiagnoses.map { it.outcome })
        assertEquals(listOf(DocumentTypeCandidate("SavingsAccount", null, picked = false)), diagnosis.documentTypeCandidates)
    }

    @Test
    fun documentOutcomeFollowsTheRubric() {
        val savingsAccount = savingsAccount(2.0)
        val other = FixedCandidate(OtherDocument::class.java, 2.0, emptyMap())
        fun outcome(expectedTypeName: String?, vararg picked: TestamentDocumentCandidate) =
            diagnoser.diagnose(GoldenDocumentAnswers(expectedTypeName, emptyMap()), picked.toList(), listOf(savingsAccount, other)).outcome

        assertEquals(GoldenDocumentOutcome.Recognized, outcome("SavingsAccount", savingsAccount))
        assertEquals(GoldenDocumentOutcome.CorrectlyUnrecognized, outcome(null))
        assertEquals(GoldenDocumentOutcome.RightButAsks, outcome("SavingsAccount", savingsAccount, other))
        assertEquals(GoldenDocumentOutcome.WrongType, outcome("SavingsAccount", other))
        assertEquals(GoldenDocumentOutcome.Missed, outcome("SavingsAccount"))
        assertEquals(GoldenDocumentOutcome.Invented, outcome(null, other))
    }

    @Test
    fun flagsFieldsMissingFromTheAnswersOrTheType() {
        val candidate = savingsAccount(2.0, "bankName" to listOf(option("Axis Bank", 0.9)))

        val diagnosis = diagnoser.diagnose(answers("account.holder" to "Asha"), listOf(candidate), listOf(candidate))

        assertEquals(
            listOf("account.holder" to GoldenFieldOutcome.NotInSchema, "bankName" to GoldenFieldOutcome.Unanswered),
            diagnosis.fieldDiagnoses.map { it.path to it.outcome },
        )
    }

    @Test
    fun passesOnlyWhenTheTypeAndEveryFieldResolve() {
        val resolved = savingsAccount(2.0, "bankName" to listOf(option("Axis Bank", 0.9)), "account.currentBalance" to emptyList())
        val asks = savingsAccount(2.0, "bankName" to listOf(option("Axis Bank", 0.9), option("Canara Bank", 0.8)))

        assertTrue(diagnoser.diagnose(answers("bankName" to "Axis Bank", "account.currentBalance" to null), listOf(resolved), listOf(resolved)).passes)
        assertFalse(diagnoser.diagnose(answers("bankName" to "Axis Bank"), listOf(asks), listOf(asks)).passes)
        assertFalse(
            diagnoser.diagnose(answers("bankName" to "Axis Bank", "account.currentBalance" to null), emptyList(), listOf(resolved.copy(score = null))).passes
        )
    }
}
