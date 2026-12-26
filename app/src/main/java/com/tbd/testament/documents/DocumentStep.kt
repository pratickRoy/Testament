package com.tbd.testament.documents

import android.net.Uri
import com.tbd.testament.TestamentStep
import com.tbd.testament.documents.recognition.TestamentDocument
import com.tbd.testament.documents.recognition.TestamentDocumentCandidate

sealed interface DocumentStep : TestamentStep {
    /** Ask the user to pick a document. */
    data object ChooseDocument : DocumentStep

    /** The user is photographing a document's pages, in order; Done reads them as one document. */
    data class TakingPhotos(val photoUris: List<Uri>) : DocumentStep

    /** Text was read, but no document type matched it. */
    data class DocumentUnrecognized(val documentName: String) : DocumentStep

    /** More than one document type tied, or a field found more than one value. */
    data class DocumentNeedsChoice(val documentName: String, val candidates: List<TestamentDocumentCandidate>) : DocumentStep

    data class DocumentRecognized(val documentName: String, val document: TestamentDocument) : DocumentStep
}
