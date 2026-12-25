package com.tbd.testament.documents.golden

import android.net.Uri
import androidx.annotation.StringRes
import com.tbd.testament.ErrorCode
import com.tbd.testament.R
import com.tbd.testament.TestamentException
import com.tbd.testament.TestamentState
import com.tbd.testament.TestamentStep

sealed interface GoldenTestCaseStep : TestamentStep {
    /** The form isn't open. */
    data object Closed : GoldenTestCaseStep

    /** QA is filling in the answers. */
    data class Editing(val form: GoldenTestCaseForm) : GoldenTestCaseStep

    /** The case is written; the share sheet should open with its files. */
    data class Sharing(val caseFiles: List<Uri>) : GoldenTestCaseStep
}

data class GoldenTestCaseState(
    override val step: GoldenTestCaseStep = GoldenTestCaseStep.Closed,
    override val isLoading: Boolean = false,
    override val exception: TestamentException? = null
) : TestamentState<GoldenTestCaseStep, GoldenTestCaseState> {

    override fun copyState(step: GoldenTestCaseStep, isLoading: Boolean, exception: TestamentException?) =
        copy(step = step, isLoading = isLoading, exception = exception)
}

enum class GoldenTestCaseErrorCode(
    override val code: String,
    @get:StringRes override val messageResource: Int,
) : ErrorCode {
    /** The document or its answers couldn't be written. */
    NOT_WRITTEN("GOLDEN_TEST_CASE_NOT_WRITTEN", R.string.error_golden_test_case_not_written),
}
