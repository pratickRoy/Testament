package com.tbd.testament.auth.data

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.tbd.testament.BadRequestException
import com.tbd.testament.NonRetryableException
import com.tbd.testament.RetryableException
import com.tbd.testament.TestamentException
import com.tbd.testament.auth.AuthErrorCode

// Maps Firebase failures to Testament exceptions. The Firebase exception is always kept as the cause.

/** A failed SMS send (onVerificationFailed). */
internal fun Exception?.toOtpSendException(): TestamentException = when (this) {
    // Phone number is badly formatted or missing (ERROR_INVALID_PHONE_NUMBER, ERROR_MISSING_PHONE_NUMBER)
    is FirebaseAuthInvalidCredentialsException ->
        BadRequestException(AuthErrorCode.INVALID_ID, this)

    // No connection, or the SMS quota / rate limit for this device or project was hit
    is FirebaseNetworkException,
    is FirebaseTooManyRequestsException ->
        RetryableException(AuthErrorCode.OTP_SEND_FAILED, this)

    // Other auth errors: some are temporary, the rest are app or project setup problems
    // (ERROR_APP_NOT_AUTHORIZED, ERROR_OPERATION_NOT_ALLOWED, missing Activity, ...)
    is FirebaseAuthException -> when (errorCode) {
        "ERROR_QUOTA_EXCEEDED",
        "ERROR_CAPTCHA_CHECK_FAILED",
        "ERROR_WEB_CONTEXT_CANCELED" -> RetryableException(AuthErrorCode.OTP_SEND_FAILED, this)
        else -> NonRetryableException(AuthErrorCode.OTP_SEND_FAILED, this)
    }

    // Internal or configuration errors, e.g. CONFIGURATION_NOT_FOUND
    else -> NonRetryableException(AuthErrorCode.OTP_SEND_FAILED, this)
}

/** A failed phone sign-in (signInWithCredential). A wrong or expired code is the expected failure. */
internal fun Exception?.toPhoneSignInException(): TestamentException = when (this) {
    // No connection, or too many attempts
    is FirebaseNetworkException,
    is FirebaseTooManyRequestsException ->
        RetryableException(AuthErrorCode.SIGN_IN_FAILED, this)

    is FirebaseAuthException -> when (errorCode) {
        // Wrong, missing or expired code: the user needs to re-enter it or request a new one
        "ERROR_INVALID_VERIFICATION_CODE",
        "ERROR_MISSING_VERIFICATION_CODE",
        "ERROR_SESSION_EXPIRED" -> BadRequestException(AuthErrorCode.OTP_INVALID, this)

        // Other problems, e.g. ERROR_INVALID_VERIFICATION_ID (app bug) or ERROR_USER_DISABLED
        else -> NonRetryableException(AuthErrorCode.SIGN_IN_FAILED, this)
    }

    // Internal errors, or no exception reported at all
    else -> NonRetryableException(AuthErrorCode.SIGN_IN_FAILED, this)
}

/** A failed sign-in email send (sendSignInLinkToEmail). */
internal fun Exception?.toEmailLinkSendException(): TestamentException = when (this) {
    // No connection, or too many emails sent
    is FirebaseNetworkException,
    is FirebaseTooManyRequestsException ->
        RetryableException(AuthErrorCode.EMAIL_LINK_SEND_FAILED, this)

    is FirebaseAuthException -> when (errorCode) {
        // The email address itself is wrong: the user needs to fix it
        "ERROR_INVALID_EMAIL",
        "ERROR_MISSING_EMAIL",
        "ERROR_INVALID_RECIPIENT_EMAIL" -> BadRequestException(AuthErrorCode.INVALID_ID, this)

        // Temporary limits or a failed bot check
        "ERROR_QUOTA_EXCEEDED",
        "ERROR_CAPTCHA_CHECK_FAILED" -> RetryableException(AuthErrorCode.EMAIL_LINK_SEND_FAILED, this)

        // Setup problems, e.g. ERROR_OPERATION_NOT_ALLOWED (email link sign-in disabled),
        // ERROR_UNAUTHORIZED_DOMAIN or ERROR_INVALID_HOSTING_LINK_DOMAIN (bad ActionCodeSettings)
        else -> NonRetryableException(AuthErrorCode.EMAIL_LINK_SEND_FAILED, this)
    }

    // Internal or configuration errors, e.g. CONFIGURATION_NOT_FOUND, or no exception reported
    else -> NonRetryableException(AuthErrorCode.EMAIL_LINK_SEND_FAILED, this)
}

/** A failed email-link sign-in (signInWithEmailLink). */
internal fun Exception?.toEmailLinkSignInException(): TestamentException = when (this) {
    // No connection, or too many attempts
    is FirebaseNetworkException,
    is FirebaseTooManyRequestsException ->
        RetryableException(AuthErrorCode.SIGN_IN_FAILED, this)

    is FirebaseAuthException -> when (errorCode) {
        // Link already used, expired or malformed: the user needs a new email
        "ERROR_INVALID_ACTION_CODE",
        "ERROR_EXPIRED_ACTION_CODE" -> BadRequestException(AuthErrorCode.EMAIL_LINK_INVALID, this)

        // The email typed on the confirm step doesn't match the link
        "ERROR_INVALID_EMAIL" -> BadRequestException(AuthErrorCode.INVALID_ID, this)

        // Other problems, e.g. ERROR_USER_DISABLED
        else -> NonRetryableException(AuthErrorCode.SIGN_IN_FAILED, this)
    }

    else -> NonRetryableException(AuthErrorCode.SIGN_IN_FAILED, this)
}
