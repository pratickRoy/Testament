package com.tbd.testament.auth

import com.tbd.testament.TestamentStep

sealed interface AuthStep : TestamentStep {
    /** Ask for an email address. */
    data object EnterEmail : AuthStep

    /** Sign-in email sent: wait for the user to open the link. */
    data class VerifyEmail(val email: String) : AuthStep

    /** A sign-in link was opened but we don't know which email it was sent to: ask for it. */
    data class ConfirmEmail(val link: String) : AuthStep

    data object Authenticated : AuthStep
}
