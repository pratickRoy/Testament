package com.tbd.testament.documents

import com.tbd.testament.TestamentException
import com.tbd.testament.TestamentState

data class DocumentState(
    override val step: DocumentStep = DocumentStep.ChooseDocument,
    override val isLoading: Boolean = false,
    override val exception: TestamentException? = null
) : TestamentState<DocumentStep, DocumentState> {

    override fun copyState(step: DocumentStep, isLoading: Boolean, exception: TestamentException?) =
        copy(step = step, isLoading = isLoading, exception = exception)
}
