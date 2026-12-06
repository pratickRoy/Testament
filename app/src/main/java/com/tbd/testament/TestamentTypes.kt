package com.tbd.testament

import androidx.annotation.StringRes

interface ErrorCode {
    val code: String
    @get:StringRes val messageRes: Int
}

enum class BaseErrorCode(
    override val code: String,
    @get:StringRes override val messageRes: Int,
) : ErrorCode {
    BAD_REQUEST("BASE_BAD_REQUEST", R.string.error_base_bad_request),
    RETRYABLE("BASE_RETRYABLE", R.string.error_base_retryable),
    NON_RETRYABLE("BASE_NON_RETRYABLE", R.string.error_base_non_retryable)
}

sealed class TestamentException(
    val errorCode: ErrorCode,
    cause: Throwable? = null
) : RuntimeException(errorCode.code, cause)

class BadRequestException(errorCode: ErrorCode = BaseErrorCode.BAD_REQUEST, cause: Throwable? = null) : TestamentException(errorCode, cause)
class NonRetryableException(errorCode: ErrorCode = BaseErrorCode.NON_RETRYABLE, cause: Throwable? = null) : TestamentException(errorCode, cause)
class RetryableException(errorCode: ErrorCode = BaseErrorCode.RETRYABLE, cause: Throwable? = null) : TestamentException(errorCode, cause)

interface TestamentStep

interface TestamentState<S : TestamentStep, T : TestamentState<S, T>> {
    val step: S
    val isLoading: Boolean
    val exception: TestamentException?

    fun copyState(step: S, isLoading: Boolean, exception: TestamentException?) : T

    /** A request started: show loading and clear any previous error. */
    fun loading() : T
        = copyState(step, isLoading = true, exception = null)

    fun exception(exception: TestamentException, isLoading: Boolean = false) : T
        = copyState(step, isLoading = isLoading, exception = exception)

    fun moveTo(nextStep: S, isLoading: Boolean = false, exception: TestamentException? = null) : T
        = copyState(nextStep, isLoading = isLoading, exception = exception)
}
