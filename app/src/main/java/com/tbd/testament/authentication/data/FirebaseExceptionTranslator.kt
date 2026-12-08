package com.tbd.testament.authentication.data

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.tbd.testament.BadRequestException
import com.tbd.testament.NonRetryableException
import com.tbd.testament.RetryableException
import com.tbd.testament.TestamentException
import com.tbd.testament.authentication.AuthenticationErrorCode
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/** Translates repository failures while preserving the original cause and coroutine cancellation. */
class FirebaseExceptionTranslator @Inject constructor() {

    internal inline fun <Result> translate(
        translateFailure: (Exception) -> TestamentException = ::unexpectedFailure,
        operation: () -> Result,
    ): Result = try {
        operation()
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: TestamentException) {
        throw exception
    } catch (exception: Exception) {
        throw translateFailure(exception)
    }

    internal fun emailLinkSendFailure(exception: Exception): TestamentException = when (exception) {
        is FirebaseNetworkException,
        is FirebaseTooManyRequestsException -> RetryableException(AuthenticationErrorCode.EMAIL_LINK_SEND_FAILED, exception)

        is FirebaseAuthException -> when (exception.errorCode) {
            "ERROR_INVALID_EMAIL",
            "ERROR_MISSING_EMAIL",
            "ERROR_INVALID_RECIPIENT_EMAIL" -> BadRequestException(AuthenticationErrorCode.INVALID_EMAIL, exception)

            "ERROR_QUOTA_EXCEEDED",
            "ERROR_CAPTCHA_CHECK_FAILED" -> RetryableException(AuthenticationErrorCode.EMAIL_LINK_SEND_FAILED, exception)

            else -> NonRetryableException(AuthenticationErrorCode.EMAIL_LINK_SEND_FAILED, exception)
        }

        else -> NonRetryableException(AuthenticationErrorCode.EMAIL_LINK_SEND_FAILED, exception)
    }

    internal fun emailLinkSignInFailure(exception: Exception): TestamentException = when (exception) {
        is FirebaseNetworkException,
        is FirebaseTooManyRequestsException -> RetryableException(AuthenticationErrorCode.SIGN_IN_FAILED, exception)

        is FirebaseAuthException -> when (exception.errorCode) {
            "ERROR_INVALID_ACTION_CODE",
            "ERROR_EXPIRED_ACTION_CODE" -> BadRequestException(AuthenticationErrorCode.EMAIL_LINK_INVALID, exception)
            "ERROR_INVALID_EMAIL" -> BadRequestException(AuthenticationErrorCode.INVALID_EMAIL, exception)
            else -> NonRetryableException(AuthenticationErrorCode.SIGN_IN_FAILED, exception)
        }

        else -> NonRetryableException(AuthenticationErrorCode.SIGN_IN_FAILED, exception)
    }

    private fun unexpectedFailure(exception: Exception): TestamentException =
        NonRetryableException(cause = exception)
}
