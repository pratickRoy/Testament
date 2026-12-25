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
import org.junit.Test

class GoldenTestCaseViewModelTest {

    private val schemasByDocumentType: Map<Class<*>, TestamentDocumentSchema<*>> =
        mapOf(ExampleRecord::class.java to ExampleRecordSchema, SavingsAccount::class.java to SavingsAccountSchema)

    private val viewModel = GoldenTestCaseViewModel(schemasByDocumentType)

    private val candidates = runBlocking {
        RuleCandidateFinder(schemasByDocumentType).find(documentOfLines("Title: Passbook", "Axis Bank", "Account No: 912010012345678"))
    }

    private val form get() = (viewModel.state.value.step as GoldenTestCaseStep.Editing).form

    @Test
    fun opensOnTheRecognizedTypeWithWhatEachFieldFound() {
        viewModel.open(candidates, ExampleRecord::class.java)

        assertEquals(ExampleRecord::class.java, form.documentType)
        assertEquals(GoldenFieldChoice.FoundValue("Passbook"), form.fields.single { it.path == "title" }.choice)
    }

    @Test
    fun switchingTypeOffersWhatThatTypeFoundEvenIfItsScorerRejectedIt() {
        viewModel.open(candidates, ExampleRecord::class.java)
        viewModel.chooseDocumentType(SavingsAccount::class.java)

        assertEquals(listOf("bankName", "account.number", "account.currentBalance"), form.fields.map { it.path })
        assertEquals(GoldenFieldChoice.FoundValue("912010012345678"), form.fields.single { it.path == "account.number" }.choice)
    }

    @Test
    fun choosingAFieldChangesOnlyThatField() {
        viewModel.open(candidates, ExampleRecord::class.java)
        val before = form

        viewModel.chooseField("holder.name", GoldenFieldChoice.TypedValue("Asha"))

        assertEquals(GoldenFieldChoice.TypedValue("Asha"), form.fields.single { it.path == "holder.name" }.choice)
        assertEquals(before.fields.filter { it.path != "holder.name" }, form.fields.filter { it.path != "holder.name" })
    }

    @Test
    fun closingAndChoosingAfterwardsLeavesItClosed() {
        viewModel.open(candidates, null)
        viewModel.close()
        viewModel.chooseField("title", GoldenFieldChoice.NotOnDocument)

        assertEquals(GoldenTestCaseStep.Closed, viewModel.state.value.step)
    }
}
