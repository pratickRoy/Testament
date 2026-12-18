package com.tbd.testament.documents

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tbd.testament.TestamentException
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
    private val documentRecognition: DocumentRecognition,
) : ViewModel() {

    private val mutableState = MutableStateFlow(DocumentState())
    val state: StateFlow<DocumentState> = mutableState.asStateFlow()

    private var readJob: Job? = null

    fun readDocument(documentUri: Uri) {
        // A newer pick replaces whatever is still being read
        readJob?.cancel()
        mutableState.update { it.loading() }
        readJob = viewModelScope.launch {
            try {
                val document = documentReader.read(documentUri)
                val step = documentRecognition.recognize(document)
                    ?.let { DocumentStep.DocumentRecognized(document.name, it) }
                    ?: DocumentStep.DocumentUnrecognized(document.name)
                mutableState.update { it.moveTo(step) }
            } catch (exception: TestamentException) {
                mutableState.update { it.exception(exception) }
            }
        }
    }
}
