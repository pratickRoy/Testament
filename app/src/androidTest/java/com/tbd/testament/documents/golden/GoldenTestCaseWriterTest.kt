package com.tbd.testament.documents.golden

import android.content.ContentValues
import android.provider.MediaStore
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

// The document is handed over through MediaStore's Downloads collection, added in Android 10
@SdkSuppress(minSdkVersion = 29)
class GoldenTestCaseWriterTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val writer = GoldenTestCaseWriter(context)

    @Test
    fun savesTheDocumentAndItsAnswersAsACase() {
        val documentBytes = "%PDF-1.4 not a real statement".toByteArray()
        val answers = GoldenDocumentAnswers("SavingsAccount", mapOf("bankName" to GoldenFieldAnswer("Axis Bank", wrongValues = listOf("Canara Bank"))))
        val documentDetails = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "statement.pdf")
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
        }
        val documentUri = checkNotNull(context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, documentDetails))
        val folder = checkNotNull(writer.folder)
        try {
            checkNotNull(context.contentResolver.openOutputStream(documentUri)).use { it.write(documentBytes) }

            val caseName = runBlocking { writer.write(documentUri, answers) }

            assertTrue(caseName.matches(Regex("""case-\d{8}-\d{6}""")))
            assertArrayEquals(documentBytes, File(folder, "$caseName.pdf").readBytes())
            assertEquals(answers, GoldenDocumentAnswers.fromJson(File(folder, "$caseName.answers.json").readText()))
        } finally {
            context.contentResolver.delete(documentUri, null, null)
            folder.listFiles().orEmpty().forEach { it.delete() }
        }
    }
}
