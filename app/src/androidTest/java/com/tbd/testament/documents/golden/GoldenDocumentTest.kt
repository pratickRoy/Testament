package com.tbd.testament.documents.golden

import android.content.ContentValues
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.tbd.testament.TestamentException
import com.tbd.testament.documents.DocumentReader
import com.tbd.testament.documents.recognition.TestamentDocumentCandidate
import com.tbd.testament.documents.recognition.TestamentDocumentRecognizer
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

private const val ANSWERS_SUFFIX = ".answers.json"
private const val KNOWN_FAILURES_FILE = "golden-document-known-failures.txt"
private const val LOG_TAG = "GoldenDocumentTest"

/**
 * Reads every golden document end to end, the same way the app does, and checks it against its answers.
 *
 * Put each `<case>.pdf` (or image) with its `<case>.answers.json` in the Git-ignored `golden-documents/`
 * folder; until the test cases are downloaded from Firebase, that's by hand. With the folder empty the test is
 * skipped, not passed. Fails on a failing check that isn't in the known failures, and on a known failure that
 * now passes.
 */
@HiltAndroidTest
// The documents reach DocumentReader through MediaStore's Downloads collection, added in Android 10
@SdkSuppress(minSdkVersion = 29)
class GoldenDocumentTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var documentReader: DocumentReader

    @Inject
    lateinit var documentRecognizer: TestamentDocumentRecognizer

    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
    private val contentResolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver

    @Before
    fun injectDependencies() = hiltRule.inject()

    @Test
    fun everyGoldenDocumentIsRecognizedAsItsAnswersSay() {
        val assetNames = testAssets.list("").orEmpty().toList()
        val caseNames = assetNames.filter { it.endsWith(ANSWERS_SUFFIX) }.map { it.removeSuffix(ANSWERS_SUFFIX) }.sorted()
        assumeTrue("No golden documents in golden-documents/", caseNames.isNotEmpty())

        val checker = GoldenDocumentChecker()
        val checks = caseNames.flatMap { caseName ->
            val answers = GoldenDocumentAnswers.fromJson(testAssets.open("$caseName$ANSWERS_SUFFIX").bufferedReader().use { it.readText() })
            val documentAssetName = assetNames.single { it.startsWith("$caseName.") && !it.endsWith(ANSWERS_SUFFIX) }
            checker.check(caseName, answers, recognize(documentAssetName))
        }

        val knownFailures = testAssets.open(KNOWN_FAILURES_FILE).bufferedReader().useLines { lines ->
            lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toSet()
        }
        val newFailures = checks.filter { !it.passed && it.name !in knownFailures }
        val fixedFailures = checks.filter { it.passed && it.name in knownFailures }
        val report = buildString {
            appendLine("${checks.count { it.passed }} of ${checks.size} checks pass")
            checks.forEach { check ->
                val status = when (check) {
                    in newFailures -> "NEW FAILURE"
                    in fixedFailures -> "NOW PASSES, remove from $KNOWN_FAILURES_FILE"
                    else -> if (check.passed) "pass" else "known failure"
                }
                appendLine("$status: ${check.name} (${check.detail})")
            }
        }
        Log.i(LOG_TAG, report)
        assertTrue(report, newFailures.isEmpty() && fixedFailures.isEmpty())
    }

    /** Hands the document to DocumentReader as a content URI, like the picker does; a read error recognizes nothing. */
    private fun recognize(documentAssetName: String): List<TestamentDocumentCandidate> {
        val documentDetails = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, documentAssetName)
            put(MediaStore.Downloads.MIME_TYPE, MimeTypeMap.getSingleton().getMimeTypeFromExtension(documentAssetName.substringAfterLast('.')))
        }
        val documentUri = checkNotNull(contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, documentDetails))
        try {
            checkNotNull(contentResolver.openOutputStream(documentUri)).use { output ->
                testAssets.open(documentAssetName).use { it.copyTo(output) }
            }
            return runBlocking { documentRecognizer.findCandidates(documentReader.read(documentUri)) }
        } catch (exception: TestamentException) {
            Log.w(LOG_TAG, "Couldn't read $documentAssetName", exception)
            return emptyList()
        } finally {
            contentResolver.delete(documentUri, null, null)
        }
    }
}
