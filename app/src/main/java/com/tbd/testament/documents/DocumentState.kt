package com.tbd.testament.documents

import com.tbd.testament.TestamentException
import com.tbd.testament.TestamentState

/** @property recognition what the last read found, for the debug build's "Save as test case"; null while reading */
data class DocumentState(
    override val step: DocumentStep = DocumentStep.ChooseDocument,
    override val isLoading: Boolean = false,
    override val exception: TestamentException? = null,
    val recognition: DocumentRecognition? = null,
) : TestamentState<DocumentStep, DocumentState> {

    override fun copyState(step: DocumentStep, isLoading: Boolean, exception: TestamentException?) =
        copy(step = step, isLoading = isLoading, exception = exception)
}
