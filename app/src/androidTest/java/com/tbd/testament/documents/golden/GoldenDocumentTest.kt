package com.tbd.testament.documents.golden

import android.content.ContentValues
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.tbd.testament.TestamentException
import com.tbd.testament.documents.DocumentReader
import com.tbd.testament.documents.recognition.TestamentDocumentCandidateFinder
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
private const val LOG_TAG = "GoldenDocumentTest"

/**
 * The release gate: the app must resolve every golden document it has seen, end to end and without asking. That is
 * exactly the golden type, and each field with exactly one option equal to its golden value, or none when it isn't
 * on the document. When a document doesn't resolve, the failure diagnoses it: every outcome, and every option with
 * its score and the rules that found it.
 *
 * Put each `<case>.pdf` (or image) with its `<case>.answers.json` in the Git-ignored `golden-documents/`
 * folder; until the test cases are downloaded from Firebase, that's by hand. With the folder empty the test is
 * skipped, not passed.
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

    @Inject
    lateinit var candidateFinders: List<@JvmSuppressWildcards TestamentDocumentCandidateFinder>

    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
    private val contentResolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver

    @Before
    fun injectDependencies() = hiltRule.inject()

    @Test
    fun everyGoldenDocumentResolves() {
        val assetNames = testAssets.list("").orEmpty().toList()
        val caseNames = assetNames.filter { it.endsWith(ANSWERS_SUFFIX) }.map { it.removeSuffix(ANSWERS_SUFFIX) }.sorted()
        assumeTrue("No golden documents in golden-documents/", caseNames.isNotEmpty())

        val diagnosesByCase = caseNames.associateWith { caseName -> diagnoseCase(caseName, assetNames) }
        val failingCases = diagnosesByCase.filterValues { !it.passes }
        val report = diagnosesByCase.entries.joinToString("\n") { (caseName, diagnosis) -> GoldenDocumentReportWriter.write(caseName, diagnosis) }
        Log.i(LOG_TAG, report)
        assertTrue("${failingCases.size} of ${caseNames.size} golden documents don't resolve\n\n$report", failingCases.isEmpty())
    }

    private fun diagnoseCase(caseName: String, assetNames: List<String>): GoldenDocumentDiagnosis {
        val answers = GoldenDocumentAnswers.fromJson(testAssets.open("$caseName$ANSWERS_SUFFIX").bufferedReader().use { it.readText() })
        val documentAssetName = assetNames.single { it.startsWith("$caseName.") && !it.endsWith(ANSWERS_SUFFIX) }
        return diagnoseDocument(documentAssetName, answers)
    }

    /**
     * Hands the document to DocumentReader as a content URI, like the picker does, then asks both the recognizer
     * (what the app picks) and every finder (every type tried, rejected ones included). A read error finds nothing.
     */
    private fun diagnoseDocument(documentAssetName: String, answers: GoldenDocumentAnswers): GoldenDocumentDiagnosis {
        val documentDetails = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, documentAssetName)
            put(MediaStore.Downloads.MIME_TYPE, MimeTypeMap.getSingleton().getMimeTypeFromExtension(documentAssetName.substringAfterLast('.')))
        }
        val documentUri = checkNotNull(contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, documentDetails))
        try {
            checkNotNull(contentResolver.openOutputStream(documentUri)).use { output ->
                testAssets.open(documentAssetName).use { it.copyTo(output) }
            }
            return runBlocking {
                val document = documentReader.read(documentUri)
                GoldenDocumentDiagnoser().diagnose(answers, documentRecognizer.findCandidates(document), candidateFinders.flatMap { it.find(document) })
            }
        } catch (exception: TestamentException) {
            Log.w(LOG_TAG, "Couldn't read $documentAssetName", exception)
            return GoldenDocumentDiagnoser().diagnose(answers, pickedCandidates = emptyList(), everyCandidate = emptyList())
        } finally {
            contentResolver.delete(documentUri, null, null)
        }
    }
}
