package com.tbd.testament.documents

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tbd.testament.TestamentException
import com.tbd.testament.documents.recognition.TestamentDocumentRecognizer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DocumentViewModel @Inject constructor(
    private val documentReader: DocumentReader,
    private val documentRecognizer: TestamentDocumentRecognizer,
    private val documentPhotoFileCreator: DocumentPhotoFileCreator,
) : ViewModel() {

    private val mutableState = MutableStateFlow(DocumentState())
    val state: StateFlow<DocumentState> = mutableState.asStateFlow()

    private var readJob: Job? = null
    private var pendingPhotoUri: Uri? = null

    /** A new file for the camera app to save a photo into; [photoTaken] then reads it. */
    fun newPhotoUri(): Uri = documentPhotoFileCreator.create().also { pendingPhotoUri = it }

    /** Reads the photo the camera app saved, unless it was cancelled. */
    fun photoTaken(taken: Boolean) {
        val photoUri = pendingPhotoUri ?: return
        pendingPhotoUri = null
        if (taken) readDocument(photoUri)
    }

    fun readDocument(documentUri: Uri) {
        // A newer pick replaces whatever is still being read
        readJob?.cancel()
        mutableState.update { it.loading().copy(lastReadDocument = null) }
        readJob = viewModelScope.launch {
            try {
                val document = documentReader.read(documentUri)
                val recognition = documentRecognizer.recognize(document)
                val candidates = recognition.pickedCandidates
                val recognizedDocument = candidates.singleOrNull()?.resolve()
                val step = when {
                    recognizedDocument != null -> DocumentStep.DocumentRecognized(document.name, recognizedDocument)
                    candidates.isEmpty() -> DocumentStep.DocumentUnrecognized(document.name)
                    else -> DocumentStep.DocumentNeedsChoice(document.name, candidates)
                }
                mutableState.update { it.moveTo(step).copy(lastReadDocument = LastReadDocument(documentUri, recognition)) }
            } catch (exception: TestamentException) {
                mutableState.update { it.exception(exception) }
            }
        }
    }
}
