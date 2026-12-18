package com.tbd.testament.documents

import com.tbd.testament.TestamentStep

sealed interface DocumentStep : TestamentStep {
    /** Ask the user to pick a document. */
    data object ChooseDocument : DocumentStep

    /** The document's text and layout were read. */
    data class DocumentRead(val documentText: DocumentText) : DocumentStep
}
