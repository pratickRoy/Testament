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
 * Reads every golden document end to end, the same way the app does, and checks the result against its answers:
 * the document type, each field's exact value, and that no field finds a value QA marked as wrong.
 *
 * Put each `<case>.pdf` (or image) with its `<case>.answers.json` in the Git-ignored `golden-documents/`
 * folder; until the test cases are downloaded from Firebase, that's by hand. With the folder empty every test is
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

    @Before
    fun injectDependencies() = hiltRule.inject()

    @Test
    fun recognizesEachDocumentAsItsGoldenType() = assertGuardedCasesKeepBaseline(GoldenCheckKind.DocumentType)

    @Test
    fun findsExactlyTheGoldenValueForEachField() = assertGuardedCasesKeepBaseline(GoldenCheckKind.FieldValue)

    @Test
    fun neverFindsAValueMarkedWrong() = assertGuardedCasesKeepBaseline(GoldenCheckKind.WrongValue)

    /**
     * Fails when a guarded case has a failing check of [kind] that its baseline doesn't list (a regression), or a
     * listed one that now passes. Cases the baseline doesn't list yet are only reported.
     */
    private fun assertGuardedCasesKeepBaseline(kind: GoldenCheckKind) {
        val checksByCase = checksByCase()
        assumeTrue("No golden documents in golden-documents/", checksByCase.isNotEmpty())

        val knownFailuresByCase = readBaseline()
        val results = checksByCase.map { (caseName, checks) -> GoldenCaseResult(caseName, checks, kind, knownFailuresByCase[caseName]) }
        val report = results.joinToString("\n") { reportOf(it) }
        Log.i(LOG_TAG, "$kind checks\n$report")
        assertTrue(report, results.none { it.isGuarded && (it.newFailures.isNotEmpty() || it.fixedFailures.isNotEmpty()) })
    }

    /** Every case's checks. Reading a document takes seconds, so each one is read once and shared by every test. */
    private fun checksByCase(): Map<String, List<GoldenDocumentCheck>> = sharedChecksByCase ?: run {
        val assetNames = testAssets.list("").orEmpty().toList()
        val caseNames = assetNames.filter { it.endsWith(ANSWERS_SUFFIX) }.map { it.removeSuffix(ANSWERS_SUFFIX) }.sorted()
        caseNames.associateWith { caseName -> checkCase(caseName, assetNames) }.also { sharedChecksByCase = it }
    }

    private fun checkCase(caseName: String, assetNames: List<String>): List<GoldenDocumentCheck> {
        val answers = GoldenDocumentAnswers.fromJson(testAssets.open("$caseName$ANSWERS_SUFFIX").bufferedReader().use { it.readText() })
        val documentAssetName = assetNames.single { it.startsWith("$caseName.") && !it.endsWith(ANSWERS_SUFFIX) }
        return GoldenDocumentChecker().check(answers, recognize(documentAssetName))
    }

    /** Each guarded case's known failures; a case written as `case:` or `case: []` has none. */
    private fun readBaseline(): Map<String, Set<String>> {
        val baseline = testAssets.open(BASELINE_FILE).use { Yaml().load<Map<String, List<String>?>?>(it) }.orEmpty()
        return baseline.mapValues { (_, knownFailures) -> knownFailures.orEmpty().toSet() }
    }

    private fun reportOf(result: GoldenCaseResult): String = buildString {
        val checks = result.checksOfKind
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

    private companion object {
        // JUnit makes a new instance per test, so the shared results live here
        var sharedChecksByCase: Map<String, List<GoldenDocumentCheck>>? = null
    }
}

/**
 * One case's checks of one kind against its baseline entry; [knownFailures] is null for a case the baseline
 * doesn't guard yet.
 */
private data class GoldenCaseResult(
    val caseName: String,
    val checks: List<GoldenDocumentCheck>,
    val kind: GoldenCheckKind,
    val knownFailures: Set<String>?,
) {
    val isGuarded get() = knownFailures != null
    val checksOfKind get() = checks.filter { it.kind == kind }
    val newFailures get() = checksOfKind.filter { !it.passed && it.name !in knownFailures.orEmpty() }
    val fixedFailures get() = checksOfKind.filter { it.passed && it.name in knownFailures.orEmpty() }

    /** The whole baseline entry, every kind included, that accepts this case as it is today. */
    fun baselineEntry(): String {
        val failingNames = checks.filterNot { it.passed }.map { it.name }
        return if (failingNames.isEmpty()) "$caseName: []" else "$caseName:\n" + failingNames.joinToString("\n") { "  - $it" }
    }
}
