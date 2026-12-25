package com.tbd.testament.documents

import android.net.Uri
import com.tbd.testament.TestamentException
import com.tbd.testament.TestamentState
import com.tbd.testament.documents.recognition.TestamentDocumentRecognition

/** @property lastReadDocument what the last read found, for the debug build's "Save as test case"; null while reading */
data class DocumentState(
    override val step: DocumentStep = DocumentStep.ChooseDocument,
    override val isLoading: Boolean = false,
    override val exception: TestamentException? = null,
    val lastReadDocument: LastReadDocument? = null,
) : TestamentState<DocumentStep, DocumentState> {

    override fun copyState(step: DocumentStep, isLoading: Boolean, exception: TestamentException?) =
        copy(step = step, isLoading = isLoading, exception = exception)
}

/** A document the app read and what recognizing it found. */
data class LastReadDocument(val documentUri: Uri, val recognition: TestamentDocumentRecognition)
