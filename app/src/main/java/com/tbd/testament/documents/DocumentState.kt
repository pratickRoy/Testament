package com.tbd.testament.documents

import com.tbd.testament.TestamentException
import com.tbd.testament.TestamentState
import com.tbd.testament.TestamentStep

sealed interface DocumentStep : TestamentStep {
    /** Nothing uploaded yet. */
    data object NoDocument : DocumentStep

    data class Read(val documentText: DocumentText) : DocumentStep
}

data class DocumentState(
    override val step: DocumentStep = DocumentStep.NoDocument,
    override val isLoading: Boolean = false,
    override val exception: TestamentException? = null
) : TestamentState<DocumentStep, DocumentState> {

    override fun copyState(step: DocumentStep, isLoading: Boolean, exception: TestamentException?) =
        copy(step = step, isLoading = isLoading, exception = exception)
}
