package com.tbd.testament.documents.golden

import androidx.lifecycle.ViewModel
import com.tbd.testament.documents.recognition.TestamentDocument
import com.tbd.testament.documents.recognition.TestamentDocumentCandidate
import com.tbd.testament.documents.recognition.TestamentDocumentSchema
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/** Runs the debug build's "Save as test case" form for the document the app just read. */
@HiltViewModel
class GoldenTestCaseViewModel @Inject constructor(
    private val schemasByDocumentType: @JvmSuppressWildcards Map<Class<*>, TestamentDocumentSchema<*>>,
) : ViewModel() {

    private val mutableState = MutableStateFlow(GoldenTestCaseState())
    val state: StateFlow<GoldenTestCaseState> = mutableState.asStateFlow()

    private var candidates: List<TestamentDocumentCandidate> = emptyList()

    /**
     * Opens the form on [recognizedType], the type the app picked or null for none, with what each field found.
     *
     * @param candidates every type the finders tried, rejected ones included, so QA can switch to any of them
     */
    fun open(candidates: List<TestamentDocumentCandidate>, recognizedType: Class<out TestamentDocument>?) {
        this.candidates = candidates
        mutableState.update { it.moveTo(GoldenTestCaseStep.Editing(formFor(recognizedType))) }
    }

    /** Starts the form over on [documentType]'s fields; choices made for the previous type don't carry over. */
    fun chooseDocumentType(documentType: Class<out TestamentDocument>?) = updateForm { formFor(documentType) }

    fun chooseField(path: String, choice: GoldenFieldChoice) = updateForm { form ->
        form.copy(fields = form.fields.map { field -> if (field.path == path) field.copy(choice = choice) else field })
    }

    fun close() {
        candidates = emptyList()
        mutableState.update { it.moveTo(GoldenTestCaseStep.Closed) }
    }

    private fun formFor(documentType: Class<out TestamentDocument>?) = GoldenTestCaseForm.of(schemasByDocumentType, candidates, documentType)

    private fun updateForm(change: (GoldenTestCaseForm) -> GoldenTestCaseForm) = mutableState.update { state ->
        val editing = state.step as? GoldenTestCaseStep.Editing ?: return@update state
        state.moveTo(GoldenTestCaseStep.Editing(change(editing.form)))
    }
}
