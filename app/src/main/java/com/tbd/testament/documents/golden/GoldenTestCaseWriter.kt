package com.tbd.testament.documents.golden

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.tbd.testament.sharedFilesAuthority
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

// Matches the FileProvider's cache path in the manifest
private const val CASES_FOLDER = "golden-test-cases"

/**
 * Writes a document and QA's answers as a golden test case, `<case>.pdf` (or image) and `<case>.answers.json`, the
 * files GoldenDocumentTest reads. They go in the app's cache, replacing the previous case, and come back as content
 * URIs another app can read, e.g. Google Drive through the share sheet.
 */
class GoldenTestCaseWriter @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /** The document's file, then its answers'. The case is named from the time, so it carries no personal data. */
    suspend fun write(documentUri: Uri, answers: GoldenDocumentAnswers): List<Uri> = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, CASES_FOLDER).apply { deleteRecursively() }
        if (!folder.mkdirs()) throw IOException("Couldn't create $CASES_FOLDER")
        val caseName = "case-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(context.contentResolver.getType(documentUri)) ?: "pdf"
        val documentFile = File(folder, "$caseName.$extension")
        val input = context.contentResolver.openInputStream(documentUri) ?: throw IOException("Document stream unavailable")
        input.use { source -> documentFile.outputStream().use { source.copyTo(it) } }
        val answersFile = File(folder, "$caseName.answers.json").apply { writeText(answers.toJson()) }
        listOf(documentFile, answersFile).map { FileProvider.getUriForFile(context, context.sharedFilesAuthority, it) }
    }
}

/** The share sheet for a written case, letting the receiving app read its files. */
fun goldenTestCaseShareIntent(caseFiles: List<Uri>, chooserTitle: String): Intent {
    val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(caseFiles))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return Intent.createChooser(send, chooserTitle)
}
