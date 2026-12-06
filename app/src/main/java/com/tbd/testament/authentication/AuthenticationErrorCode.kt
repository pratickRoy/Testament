package com.tbd.testament.authentication

import androidx.annotation.StringRes
import com.tbd.testament.ErrorCode
import com.tbd.testament.R

enum class AuthenticationErrorCode(
    override val code: String,
    @get:StringRes override val messageResource: Int,
) : ErrorCode {
    /** The email address is invalid. */
    INVALID_EMAIL("AUTHENTICATION_INVALID_EMAIL", R.string.error_authentication_invalid_email),

    /** Firebase couldn't send the sign-in email. */
    EMAIL_LINK_SEND_FAILED("AUTHENTICATION_EMAIL_LINK_SEND_FAILED", R.string.error_authentication_email_link_send_failed),

    /** Firebase couldn't complete sign-in. */
    SIGN_IN_FAILED("AUTHENTICATION_SIGN_IN_FAILED", R.string.error_authentication_sign_in_failed),

    /** The email sign-in link is invalid, expired or already used. */
    EMAIL_LINK_INVALID("AUTHENTICATION_EMAIL_LINK_INVALID", R.string.error_authentication_email_link_invalid),
}
