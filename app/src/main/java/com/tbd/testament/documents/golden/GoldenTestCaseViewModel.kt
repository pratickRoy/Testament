package com.tbd.testament.documents.golden

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tbd.testament.NonRetryableException
import com.tbd.testament.documents.LastReadDocument
import com.tbd.testament.documents.recognition.TestamentDocument
import com.tbd.testament.documents.recognition.TestamentDocumentCandidate
import com.tbd.testament.documents.recognition.TestamentDocumentSchema
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/** Runs the debug build's "Save as test case" form for the document the app just read. */
@HiltViewModel
class GoldenTestCaseViewModel @Inject constructor(
    private val schemasByDocumentType: @JvmSuppressWildcards Map<Class<*>, TestamentDocumentSchema<*>>,
    private val goldenTestCaseWriter: GoldenTestCaseWriter,
) : ViewModel() {

    private val mutableState = MutableStateFlow(GoldenTestCaseState())
    val state: StateFlow<GoldenTestCaseState> = mutableState.asStateFlow()

    private var documentUri: Uri? = null
    private var candidates: List<TestamentDocumentCandidate> = emptyList()

    /**
     * Opens the form on the type the app picked, if it picked exactly one, with what each field found. Every type the
     * finders tried is kept, rejected ones included, so QA can switch to any of them.
     */
    fun open(lastReadDocument: LastReadDocument) {
        documentUri = lastReadDocument.documentUri
        candidates = lastReadDocument.recognition.everyCandidate
        val recognizedType = lastReadDocument.recognition.pickedCandidates.singleOrNull()?.documentType
        mutableState.update { it.moveTo(GoldenTestCaseStep.Editing(formFor(recognizedType))) }
    }

    /** Starts the form over on [documentType]'s fields; choices made for the previous type don't carry over. */
    fun chooseDocumentType(documentType: Class<out TestamentDocument>?) = updateForm { formFor(documentType) }

    fun chooseField(path: String, choice: GoldenFieldChoice) = updateForm { form ->
        form.copy(fields = form.fields.map { field -> if (field.path == path) field.copy(choice = choice) else field })
    }

    /** Writes the document and the answers, then moves to sharing them. */
    fun share() {
        val documentUri = documentUri ?: return
        val form = (state.value.step as? GoldenTestCaseStep.Editing)?.form?.takeIf { it.isComplete } ?: return
        mutableState.update { it.loading() }
        viewModelScope.launch {
            try {
                val caseFiles = goldenTestCaseWriter.write(documentUri, form.toAnswers())
                mutableState.update { it.moveTo(GoldenTestCaseStep.Sharing(caseFiles)) }
            } catch (exception: IOException) {
                mutableState.update { it.exception(NonRetryableException(GoldenTestCaseErrorCode.NOT_WRITTEN, exception)) }
            } catch (exception: SecurityException) {
                // The picker's read grant is gone, e.g. after the app was restored from the background
                mutableState.update { it.exception(NonRetryableException(GoldenTestCaseErrorCode.NOT_WRITTEN, exception)) }
            }
        }
    }

    fun close() {
        documentUri = null
        candidates = emptyList()
        mutableState.update { it.moveTo(GoldenTestCaseStep.Closed) }
    }

    private fun formFor(documentType: Class<out TestamentDocument>?) = GoldenTestCaseForm.of(schemasByDocumentType, candidates, documentType)

    private fun updateForm(change: (GoldenTestCaseForm) -> GoldenTestCaseForm) = mutableState.update { state ->
        val editing = state.step as? GoldenTestCaseStep.Editing ?: return@update state
        state.moveTo(GoldenTestCaseStep.Editing(change(editing.form)))
    }
}
