package com.tbd.testament.documents.golden

import com.tbd.testament.TestamentException
import com.tbd.testament.TestamentState
import com.tbd.testament.TestamentStep

sealed interface GoldenTestCaseStep : TestamentStep {
    /** The form isn't open. */
    data object Closed : GoldenTestCaseStep

    /** QA is filling in the answers. */
    data class Editing(val form: GoldenTestCaseForm) : GoldenTestCaseStep
}

data class GoldenTestCaseState(
    override val step: GoldenTestCaseStep = GoldenTestCaseStep.Closed,
    override val isLoading: Boolean = false,
    override val exception: TestamentException? = null
) : TestamentState<GoldenTestCaseStep, GoldenTestCaseState> {

    override fun copyState(step: GoldenTestCaseStep, isLoading: Boolean, exception: TestamentException?) =
        copy(step = step, isLoading = isLoading, exception = exception)
}
