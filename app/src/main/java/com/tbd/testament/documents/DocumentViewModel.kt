package com.tbd.testament.documents

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tbd.testament.NonRetryableException
import com.tbd.testament.TestamentException
import com.tbd.testament.documents.recognition.TestamentDocumentRecognizer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class DocumentViewModel @Inject constructor(
    private val documentReader: DocumentReader,
    private val documentRecognizer: TestamentDocumentRecognizer,
    private val documentPhotoFileCreator: DocumentPhotoFileCreator,
    private val documentPhotoCombiner: DocumentPhotoCombiner,
) : ViewModel() {

    private val mutableState = MutableStateFlow(DocumentState())
    val state: StateFlow<DocumentState> = mutableState.asStateFlow()

    private var readJob: Job? = null
    private var pendingPhotoUri: Uri? = null

    private val photoUris get() = (state.value.step as? DocumentStep.TakingPhotos)?.photoUris.orEmpty()

    /** A new file for the camera app to save the next page into; the first page starts a new document's photos. */
    fun newPhotoUri(): Uri {
        if (photoUris.isEmpty()) documentPhotoFileCreator.deleteAll()
        return documentPhotoFileCreator.create().also { pendingPhotoUri = it }
    }

    /** Adds the page the camera app saved, unless it was cancelled. */
    fun photoTaken(taken: Boolean) {
        val photoUri = pendingPhotoUri ?: return
        pendingPhotoUri = null
        if (taken) mutableState.update { it.moveTo(DocumentStep.TakingPhotos(photoUris + photoUri)) }
    }

    /** Drops a page; dropping the last one goes back to choosing a document. */
    fun removePhoto(photoUri: Uri) {
        val remaining = photoUris - photoUri
        mutableState.update { it.moveTo(if (remaining.isEmpty()) DocumentStep.ChooseDocument else DocumentStep.TakingPhotos(remaining)) }
    }

    fun cancelPhotos() = mutableState.update { it.moveTo(DocumentStep.ChooseDocument) }

    /** Reads the pages taken so far as one document. */
    fun finishPhotos() {
        val photos = photoUris.takeIf { it.isNotEmpty() } ?: return
        read {
            try {
                documentPhotoCombiner.combine(photos)
            } catch (exception: IOException) {
                throw NonRetryableException(DocumentErrorCode.UNREADABLE, exception)
            }
        }
    }

    fun readDocument(documentUri: Uri) = read { documentUri }

    /** Reads the document [documentUriOf] produces, in place of whatever is still being read. */
    private fun read(documentUriOf: suspend () -> Uri) {
        readJob?.cancel()
        // Leaving any photo step behind, so a failed read shows its error like an upload's
        mutableState.update { it.moveTo(DocumentStep.ChooseDocument, isLoading = true).copy(lastReadDocument = null) }
        readJob = viewModelScope.launch {
            try {
                val documentUri = documentUriOf()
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
