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
import org.yaml.snakeyaml.Yaml
import javax.inject.Inject

private const val ANSWERS_SUFFIX = ".answers.json"
private const val BASELINE_FILE = "golden-document-baseline.yaml"
private const val LOG_TAG = "GoldenDocumentTest"

/**
 * Reads every golden document end to end, the same way the app does, and checks it against its answers.
 *
 * Put each `<case>.pdf` (or image) with its `<case>.answers.json` in the Git-ignored `golden-documents/`
 * folder; until the test cases are downloaded from Firebase, that's by hand. With the folder empty the test is
 * skipped, not passed. Only cases in the baseline are guarded; see golden-document-baseline.yaml.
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
    private val checker = GoldenDocumentChecker()

    @Before
    fun injectDependencies() = hiltRule.inject()

    @Test
    fun everyGuardedGoldenDocumentKeepsItsBaseline() {
        val assetNames = testAssets.list("").orEmpty().toList()
        val caseNames = assetNames.filter { it.endsWith(ANSWERS_SUFFIX) }.map { it.removeSuffix(ANSWERS_SUFFIX) }.sorted()
        assumeTrue("No golden documents in golden-documents/", caseNames.isNotEmpty())

        val knownFailuresByCase = readBaseline()
        val results = caseNames.map { caseName ->
            GoldenCaseResult(caseName, checkCase(caseName, assetNames), knownFailuresByCase[caseName])
        }
        val report = results.joinToString("\n") { reportOf(it) }
        Log.i(LOG_TAG, report)
        assertTrue(report, results.none { it.isGuarded && (it.newFailures.isNotEmpty() || it.fixedFailures.isNotEmpty()) })
    }

    private fun checkCase(caseName: String, assetNames: List<String>): List<GoldenDocumentCheck> {
        val answers = GoldenDocumentAnswers.fromJson(testAssets.open("$caseName$ANSWERS_SUFFIX").bufferedReader().use { it.readText() })
        val documentAssetName = assetNames.single { it.startsWith("$caseName.") && !it.endsWith(ANSWERS_SUFFIX) }
        return checker.check(answers, recognize(documentAssetName))
    }

    /** Each guarded case's known failures; a case written as `case:` or `case: []` has none. */
    private fun readBaseline(): Map<String, Set<String>> {
        val baseline = testAssets.open(BASELINE_FILE).use { Yaml().load<Map<String, List<String>?>?>(it) }.orEmpty()
        return baseline.mapValues { (_, knownFailures) -> knownFailures.orEmpty().toSet() }
    }

    private fun reportOf(result: GoldenCaseResult): String = buildString {
        val checks = result.checks
        appendLine("${result.caseName}: ${checks.count { it.passed }} of ${checks.size} checks pass")
        checks.forEach { check ->
            val status = when {
                !result.isGuarded -> if (check.passed) "pass" else "fail"
                check in result.newFailures -> "REGRESSION"
                check in result.fixedFailures -> "NOW PASSES, remove from $BASELINE_FILE"
                check.passed -> "pass"
                else -> "known failure"
            }
            appendLine("  $status: ${check.name} (${check.detail})")
        }
        if (!result.isGuarded) {
            appendLine("  New case, not guarded yet. To guard it as it is today, add to $BASELINE_FILE:")
            appendLine(result.baselineEntry().prependIndent("    "))
        }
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

/** One case's checks against its baseline entry; [knownFailures] is null for a case the baseline doesn't guard yet. */
private data class GoldenCaseResult(val caseName: String, val checks: List<GoldenDocumentCheck>, val knownFailures: Set<String>?) {

    val isGuarded get() = knownFailures != null
    val newFailures get() = checks.filter { !it.passed && it.name !in knownFailures.orEmpty() }
    val fixedFailures get() = checks.filter { it.passed && it.name in knownFailures.orEmpty() }

    /** The baseline entry that accepts this case as it is today. */
    fun baselineEntry(): String {
        val failingNames = checks.filterNot { it.passed }.map { it.name }
        return if (failingNames.isEmpty()) "$caseName: []" else "$caseName:\n" + failingNames.joinToString("\n") { "  - $it" }
    }
}
