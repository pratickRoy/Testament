package com.tbd.testament.auth

import androidx.annotation.StringRes
import com.tbd.testament.ErrorCode
import com.tbd.testament.R

enum class AuthErrorCode(
    override val code: String,
    @get:StringRes override val messageRes: Int,
) : ErrorCode {
    /** The email address is invalid. */
    INVALID_EMAIL("AUTH_INVALID_EMAIL", R.string.error_auth_invalid_email),

    /** Firebase couldn't send the sign-in email. */
    EMAIL_LINK_SEND_FAILED("AUTH_EMAIL_LINK_SEND_FAILED", R.string.error_auth_email_link_send_failed),

    /** Firebase couldn't complete sign-in. */
    SIGN_IN_FAILED("AUTH_SIGN_IN_FAILED", R.string.error_auth_sign_in_failed),

    /** The email sign-in link is invalid, expired or already used. */
    EMAIL_LINK_INVALID("AUTH_EMAIL_LINK_INVALID", R.string.error_auth_email_link_invalid),
}
