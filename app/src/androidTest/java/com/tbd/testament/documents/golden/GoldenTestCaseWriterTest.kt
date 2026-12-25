package com.tbd.testament.documents.golden

import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

// The document is handed over through MediaStore's Downloads collection, added in Android 10
@SdkSuppress(minSdkVersion = 29)
class GoldenTestCaseWriterTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val writer = GoldenTestCaseWriter(context)

    private fun displayNameOf(uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)!!.use { it.moveToFirst(); it.getString(0) }

    @Test
    fun namesTheCaseFromTheTimeNotTheDocumentAndReplacesThePreviousOne() {
        val documentDetails = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "statement-912010012345678.pdf")
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
        }
        val documentUri = checkNotNull(context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, documentDetails))
        try {
            checkNotNull(context.contentResolver.openOutputStream(documentUri)).use { it.write("%PDF-1.4".toByteArray()) }
            val answers = GoldenDocumentAnswers(null, emptyMap())

            runBlocking { writer.write(documentUri, answers) }
            val casesFolder = File(context.cacheDir, "golden-test-cases")
            File(casesFolder, "case-from-before.answers.json").writeText("{}")
            val caseFiles = runBlocking { writer.write(documentUri, answers) }

            val (documentName, answersName) = caseFiles.map { displayNameOf(it) }
            assertTrue(documentName, documentName.matches(Regex("""case-\d{8}-\d{6}\.pdf""")))
            assertEquals(documentName.removeSuffix(".pdf") + ".answers.json", answersName)
            assertEquals(setOf(documentName, answersName), casesFolder.list()!!.toSet())
        } finally {
            context.contentResolver.delete(documentUri, null, null)
        }
    }
}
