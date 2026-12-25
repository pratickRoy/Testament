package com.tbd.testament.documents.golden

import com.tbd.testament.documents.SavingsAccount
import com.tbd.testament.documents.SavingsAccountSchema
import com.tbd.testament.documents.recognition.ExampleRecord
import com.tbd.testament.documents.recognition.ExampleRecordSchema
import com.tbd.testament.documents.recognition.RuleCandidateFinder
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

    /** The form for [documentTypeName] after the rule finder reads [lines]. */
    private fun formOf(documentTypeName: String?, vararg lines: String): GoldenTestCaseForm {
        val candidates = runBlocking { RuleCandidateFinder(schemasByDocumentType).find(documentOfLines(*lines)) }
        return GoldenTestCaseForm.of(schemasByDocumentType, candidates, documentTypeName)
    }

    private fun GoldenTestCaseForm.choose(path: String, choice: GoldenFieldChoice) =
        copy(fields = fields.map { if (it.path == path) it.copy(choice = choice) else it })

    @Test
    fun offersEveryDocumentType() {
        assertEquals(listOf("ExampleRecord", "SavingsAccount"), formOf(null, "anything").documentTypeNames)
    }

    @Test
    fun listsTheTypesFieldsWithWhatTheAppFoundAndChoosesTheFirst() {
        val form = formOf("ExampleRecord", "Title: Passbook", "PIN: 560034", "PIN: 400001")

        assertEquals(
            listOf(
                GoldenFieldForm("title", listOf("Passbook"), GoldenFieldChoice.FoundValue("Passbook")),
                GoldenFieldForm("holder.name", emptyList(), GoldenFieldChoice.TypedValue("")),
                GoldenFieldForm("holder.address.pinCode", listOf("560034", "400001"), GoldenFieldChoice.FoundValue("560034")),
            ),
            form.fields
        )
    }

    @Test
    fun aTypeTheAppDidNotRecognizeHasNoFoundValues() {
        val form = formOf("SavingsAccount", "Title: Passbook")

        assertEquals(listOf("bankName", "account.number", "account.currentBalance"), form.fields.map { it.path })
        assertTrue(form.fields.all { it.foundValues.isEmpty() })
    }

    @Test
    fun noDocumentTypeHasNoFields() {
        val answers = formOf(null, "Title: Passbook").toAnswers()

        assertEquals(GoldenDocumentAnswers(null, emptyMap()), answers)
    }

    @Test
    fun amountsAreWrittenAsPlainDigits() {
        val form = formOf("SavingsAccount", "Axis Bank", "Account No: 912010012345678", "Closing Balance: 1,00,000.00")

        assertEquals(listOf("100000.00"), form.fields.single { it.path == "account.currentBalance" }.foundValues)
    }

    @Test
    fun theFoundValuesNotChosenAreWrong() {
        val form = formOf("ExampleRecord", "Title: Passbook", "Name: Asha", "PIN: 560034", "PIN: 400001")
            .choose("holder.address.pinCode", GoldenFieldChoice.FoundValue("400001"))

        assertEquals(GoldenFieldAnswer("400001", wrongValues = listOf("560034")), form.toAnswers().fieldAnswersByPath["holder.address.pinCode"])
    }

    @Test
    fun aTypedValueMakesEveryFoundValueWrong() {
        val form = formOf("ExampleRecord", "Title: Passbook", "Name: Asha", "PIN: 560034")
            .choose("holder.address.pinCode", GoldenFieldChoice.TypedValue(" 110001 "))

        assertEquals(GoldenFieldAnswer("110001", wrongValues = listOf("560034")), form.toAnswers().fieldAnswersByPath["holder.address.pinCode"])
    }

    @Test
    fun aFieldNotOnTheDocumentHasNoValue() {
        val form = formOf("ExampleRecord", "Title: Passbook", "Name: Asha", "PIN: 560034")
            .choose("holder.address.pinCode", GoldenFieldChoice.NotOnDocument)

        assertEquals(GoldenFieldAnswer(null, wrongValues = listOf("560034")), form.toAnswers().fieldAnswersByPath["holder.address.pinCode"])
    }

    @Test
    fun isIncompleteWhileATypedValueIsBlank() {
        val form = formOf("ExampleRecord", "Title: Passbook", "PIN: 560034")

        assertFalse(form.isComplete)
        assertTrue(form.choose("holder.name", GoldenFieldChoice.TypedValue("Asha")).isComplete)
    }
}
