package com.tbd.testament.documents.golden

import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.tbd.testament.documents.Document
import com.tbd.testament.documents.DocumentBounds
import com.tbd.testament.documents.DocumentLine
import com.tbd.testament.documents.DocumentPage
import com.tbd.testament.documents.LastReadDocument
import com.tbd.testament.documents.SavingsAccount
import com.tbd.testament.documents.SavingsAccountSchema
import com.tbd.testament.documents.recognition.RuleCandidateFinder
import com.tbd.testament.documents.recognition.TestamentDocumentRecognition
import com.tbd.testament.documents.recognition.TestamentDocumentRecognizer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** On a device, since the form keeps the document's URI and sharing writes real files. */
// The document is handed over through MediaStore's Downloads collection, added in Android 10
@SdkSuppress(minSdkVersion = 29)
class GoldenTestCaseViewModelTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val schemasByDocumentType = mapOf<Class<*>, SavingsAccountSchema>(SavingsAccount::class.java to SavingsAccountSchema)
    private val viewModel = GoldenTestCaseViewModel(schemasByDocumentType, GoldenTestCaseWriter(context))
    private val documentBytes = "%PDF-1.4 not a real statement".toByteArray()
    private val documentUri = insertDocument()

    private val form get() = (viewModel.state.value.step as GoldenTestCaseStep.Editing).form

    @After
    fun deleteDocument() {
        context.contentResolver.delete(documentUri, null, null)
    }

    private fun insertDocument(): Uri {
        val documentDetails = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "statement.pdf")
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
        }
        val uri = checkNotNull(context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, documentDetails))
        checkNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(documentBytes) }
        return uri
    }

    /** What the app's recognizer finds in a document of [lines]. */
    private fun recognitionOf(vararg lines: String): TestamentDocumentRecognition {
        val documentLines = lines.mapIndexed { index, line -> DocumentLine(line, DocumentBounds(0, index * 30, 800, index * 30 + 20)) }
        val document = Document("statement.pdf", listOf(DocumentPage(800, 1200, documentLines)))
        return runBlocking { TestamentDocumentRecognizer(listOf(RuleCandidateFinder(schemasByDocumentType))).recognize(document) }
    }

    private fun open(vararg lines: String) = viewModel.open(LastReadDocument(documentUri, recognitionOf(*lines)))

    @Test
    fun opensOnThePickedTypeWithWhatEachFieldFound() {
        open("Axis Bank", "Account No: 912010012345678", "Closing Balance: 1,250.50")

        assertEquals(SavingsAccount::class.java, form.documentType)
        assertEquals(GoldenFieldChoice.FoundValue("1250.50"), form.fields.single { it.path == "account.currentBalance" }.choice)
    }

    @Test
    fun choosingATypeTheScorerRejectedStillOffersWhatItsFieldsFound() {
        open("Axis Bank", "Account No: 912010012345678")
        assertNull(form.documentType)

        viewModel.chooseDocumentType(SavingsAccount::class.java)

        assertEquals(GoldenFieldChoice.FoundValue("912010012345678"), form.fields.single { it.path == "account.number" }.choice)
    }

    @Test
    fun choosingAFieldChangesOnlyThatField() {
        open("Axis Bank", "Account No: 912010012345678", "Closing Balance: 1,250.50")
        val before = form

        viewModel.chooseField("bankName", GoldenFieldChoice.TypedValue("HDFC Bank"))

        assertEquals(GoldenFieldChoice.TypedValue("HDFC Bank"), form.fields.single { it.path == "bankName" }.choice)
        assertEquals(before.fields.drop(1), form.fields.drop(1))
    }

    @Test
    fun sharesTheDocumentAndQasAnswers() {
        open("Axis Bank", "Account No: 912010012345678")
        viewModel.chooseDocumentType(SavingsAccount::class.java)
        viewModel.chooseField("account.currentBalance", GoldenFieldChoice.TypedValue("1250.50"))

        viewModel.share()
        val sharing = runBlocking { withTimeout(5_000) { viewModel.state.first { it.step is GoldenTestCaseStep.Sharing } }.step as GoldenTestCaseStep.Sharing }

        val (documentFile, answersFile) = sharing.caseFiles
        assertArrayEquals(documentBytes, context.contentResolver.openInputStream(documentFile)!!.use { it.readBytes() })
        assertEquals(
            GoldenDocumentAnswers("SavingsAccount", mapOf("bankName" to "Axis Bank", "account.number" to "912010012345678", "account.currentBalance" to "1250.50")),
            GoldenDocumentAnswers.fromJson(context.contentResolver.openInputStream(answersFile)!!.use { it.reader().readText() }),
        )
    }

    @Test
    fun choicesAfterClosingAreIgnored() {
        open("Axis Bank")
        viewModel.close()
        viewModel.chooseField("bankName", GoldenFieldChoice.NotOnDocument)

        assertEquals(GoldenTestCaseStep.Closed, viewModel.state.value.step)
    }
}
