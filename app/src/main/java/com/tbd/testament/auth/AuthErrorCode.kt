package com.tbd.testament.auth

import androidx.annotation.StringRes
import com.tbd.testament.ErrorCode
import com.tbd.testament.R

enum class AuthErrorCode(
    override val code: String,
    @get:StringRes override val messageRes: Int,
) : ErrorCode {
    /** Input is neither a valid phone number nor a valid email. */
    INVALID_ID("AUTH_INVALID_ID", R.string.error_auth_invalid_id),

    /** Firebase couldn't send the SMS code. */
    OTP_SEND_FAILED("AUTH_OTP_SEND_FAILED", R.string.error_auth_otp_send_failed),

    /** The SMS code the user typed is wrong or expired. */
    OTP_INVALID("AUTH_OTP_INVALID", R.string.error_auth_otp_invalid),

    /** Firebase couldn't send the sign-in email. */
    EMAIL_LINK_SEND_FAILED("AUTH_EMAIL_LINK_SEND_FAILED", R.string.error_auth_email_link_send_failed),

    /** Verification passed but Firebase sign-in failed. */
    SIGN_IN_FAILED("AUTH_SIGN_IN_FAILED", R.string.error_auth_sign_in_failed),

    /** The email sign-in link is invalid, expired or already used. */
    EMAIL_LINK_INVALID("AUTH_EMAIL_LINK_INVALID", R.string.error_auth_email_link_invalid),
}
