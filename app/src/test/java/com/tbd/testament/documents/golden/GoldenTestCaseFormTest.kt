package com.tbd.testament.documents.golden

import com.tbd.testament.documents.SavingsAccount
import com.tbd.testament.documents.SavingsAccountSchema
import com.tbd.testament.documents.recognition.ExampleRecord
import com.tbd.testament.documents.recognition.ExampleRecordSchema
import com.tbd.testament.documents.recognition.RuleCandidateFinder
import com.tbd.testament.documents.recognition.TestamentDocument
import com.tbd.testament.documents.recognition.TestamentDocumentSchema
import com.tbd.testament.documents.recognition.documentOfLines
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoldenTestCaseFormTest {

    private val schemasByDocumentType: Map<Class<*>, TestamentDocumentSchema<*>> =
        mapOf(ExampleRecord::class.java to ExampleRecordSchema, SavingsAccount::class.java to SavingsAccountSchema)

    /** The form for [documentType] after the rule finder reads [lines]. */
    private fun formOf(documentType: Class<out TestamentDocument>?, vararg lines: String): GoldenTestCaseForm {
        val candidates = runBlocking { RuleCandidateFinder(schemasByDocumentType).find(documentOfLines(*lines)) }
        return GoldenTestCaseForm.of(schemasByDocumentType, candidates, documentType)
    }

    private fun GoldenTestCaseForm.choose(path: String, choice: GoldenFieldChoice) =
        copy(fields = fields.map { if (it.path == path) it.copy(choice = choice) else it })

    private fun GoldenTestCaseForm.field(path: String) = fields.single { it.path == path }

    @Test
    fun offersEveryDocumentType() {
        assertEquals(listOf(ExampleRecord::class.java, SavingsAccount::class.java), formOf(null, "anything").documentTypes)
    }

    @Test
    fun listsTheTypesFieldsWithTheirOptionsAndChoosesTheStrongest() {
        val form = formOf(ExampleRecord::class.java, "Title: Passbook", "PIN: 560034", "PIN: 400001")

        assertEquals(
            listOf(
                GoldenFieldForm("title", listOf(GoldenFieldOption("Passbook", 0.7, listOf("title label"))), GoldenFieldChoice.FoundValue("Passbook")),
                GoldenFieldForm("holder.name", emptyList(), GoldenFieldChoice.TypedValue("")),
                GoldenFieldForm(
                    "holder.address.pinCode",
                    listOf(GoldenFieldOption("560034", 0.9, listOf("PIN label")), GoldenFieldOption("400001", 0.9, listOf("PIN label"))),
                    GoldenFieldChoice.FoundValue("560034"),
                ),
            ),
            form.fields
        )
    }

    @Test
    fun offersWhatTheFieldsFoundEvenWhenTheScorerRejectedTheType() {
        // No balance, so FullMatchScorer rejects the savings account, but the account number was still found
        val form = formOf(SavingsAccount::class.java, "Axis Bank", "Account No: 912010012345678")

        assertEquals(listOf("912010012345678"), form.field("account.number").options.map { it.value })
        assertEquals(GoldenFieldChoice.TypedValue(""), form.field("account.currentBalance").choice)
    }

    @Test
    fun noDocumentTypeHasNoFields() {
        assertEquals(GoldenDocumentAnswers(null, emptyMap()), formOf(null, "Title: Passbook").toAnswers())
    }

    @Test
    fun amountsAreOfferedAsPlainDigits() {
        val form = formOf(SavingsAccount::class.java, "Axis Bank", "Account No: 912010012345678", "Closing Balance: 1,00,000.00")

        assertEquals(listOf("100000.00"), form.field("account.currentBalance").options.map { it.value })
    }

    @Test
    fun answersHoldOnlyQasValues() {
        val form = formOf(ExampleRecord::class.java, "Title: Passbook", "Name: Asha", "PIN: 560034", "PIN: 400001")
            .choose("title", GoldenFieldChoice.TypedValue(" Statement "))
            .choose("holder.name", GoldenFieldChoice.NotOnDocument)
            .choose("holder.address.pinCode", GoldenFieldChoice.FoundValue("400001"))

        assertEquals(
            GoldenDocumentAnswers("ExampleRecord", mapOf("title" to "Statement", "holder.name" to null, "holder.address.pinCode" to "400001")),
            form.toAnswers()
        )
    }

    @Test
    fun isIncompleteWhileATypedValueIsBlank() {
        val form = formOf(ExampleRecord::class.java, "Title: Passbook", "PIN: 560034")

        assertFalse(form.isComplete)
        assertTrue(form.choose("holder.name", GoldenFieldChoice.TypedValue("Asha")).isComplete)
    }
}
