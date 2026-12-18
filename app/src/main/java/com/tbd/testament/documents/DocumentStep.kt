package com.tbd.testament.documents

import com.tbd.testament.TestamentStep

sealed interface DocumentStep : TestamentStep {
    /** Ask the user to pick a document. */
    data object ChooseDocument : DocumentStep

    /** Text was read, but no document type fully matched it. */
    data class DocumentUnrecognized(val documentName: String) : DocumentStep

    data class DocumentRecognized(val documentName: String, val document: RecognizedDocument) : DocumentStep
}
