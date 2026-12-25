package com.tbd.testament.documents.golden

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

private const val GOLDEN_DOCUMENTS_FOLDER = "golden-documents"

/**
 * Saves a document and QA's answers as a golden test case: `<case>.pdf` (or image) and `<case>.answers.json`, the
 * files GoldenDocumentTest reads. They go in the app's external files, where `adb pull` reaches them.
 */
class GoldenTestCaseWriter @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /** The folder the cases are saved in, e.g. for `adb pull`. */
    val folder: File? get() = context.getExternalFilesDir(GOLDEN_DOCUMENTS_FOLDER)

    /** Returns the new case's name, from the time it was saved so it carries no personal data. */
    suspend fun write(documentUri: Uri, answers: GoldenDocumentAnswers): String = withContext(Dispatchers.IO) {
        val folder = folder ?: throw IOException("External files unavailable")
        val caseName = "case-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(context.contentResolver.getType(documentUri)) ?: "pdf"
        val input = context.contentResolver.openInputStream(documentUri) ?: throw IOException("Document stream unavailable")
        input.use { source -> File(folder, "$caseName.$extension").outputStream().use { source.copyTo(it) } }
        File(folder, "$caseName.answers.json").writeText(answers.toJson())
        caseName
    }
}
