package com.tbd.testament.documents.golden

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tbd.testament.NonRetryableException
import com.tbd.testament.documents.DocumentRecognition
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

    private var recognition: DocumentRecognition? = null

    /** Opens the form on the type the app recognized, if any, with what it found for each field. */
    fun open(recognition: DocumentRecognition) {
        this.recognition = recognition
        val recognizedTypeName = recognition.candidates.firstOrNull()?.documentType?.simpleName
        mutableState.update { it.moveTo(GoldenTestCaseStep.Editing(formFor(recognizedTypeName))) }
    }

    fun chooseDocumentType(documentTypeName: String?) = updateForm { formFor(documentTypeName) }

    fun chooseFieldAnswer(path: String, choice: GoldenFieldChoice) = updateForm { form ->
        form.copy(fields = form.fields.map { field -> if (field.path == path) field.copy(choice = choice) else field })
    }

    fun save() {
        val documentUri = recognition?.documentUri ?: return
        val form = (state.value.step as? GoldenTestCaseStep.Editing)?.form?.takeIf { it.isComplete } ?: return
        mutableState.update { it.loading() }
        viewModelScope.launch {
            try {
                val caseName = goldenTestCaseWriter.write(documentUri, form.toAnswers())
                mutableState.update { it.moveTo(GoldenTestCaseStep.Saved(caseName, goldenTestCaseWriter.folder?.path.orEmpty())) }
            } catch (exception: IOException) {
                mutableState.update { it.exception(NonRetryableException(GoldenTestCaseErrorCode.NOT_SAVED, exception)) }
            } catch (exception: SecurityException) {
                // The picker's read grant is gone, e.g. after the app was restored from the background
                mutableState.update { it.exception(NonRetryableException(GoldenTestCaseErrorCode.NOT_SAVED, exception)) }
            }
        }
    }

    fun close() {
        recognition = null
        mutableState.update { it.moveTo(GoldenTestCaseStep.Closed) }
    }

    private fun formFor(documentTypeName: String?) =
        GoldenTestCaseForm.of(schemasByDocumentType, recognition?.candidates.orEmpty(), documentTypeName)

    private fun updateForm(change: (GoldenTestCaseForm) -> GoldenTestCaseForm) = mutableState.update { state ->
        val editing = state.step as? GoldenTestCaseStep.Editing ?: return@update state
        state.moveTo(GoldenTestCaseStep.Editing(change(editing.form)))
    }
}
