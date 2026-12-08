package com.tbd.testament.authentication

import com.tbd.testament.TestamentStep

sealed interface AuthenticationStep : TestamentStep {
    /** Ask for an email address. */
    data object EnterEmail : AuthenticationStep

    /** Sign-in email sent: wait for the user to open the link. */
    data class VerifyEmail(val email: String) : AuthenticationStep

    /** A sign-in link was opened but we don't know which email it was sent to: ask for it. */
    data class ConfirmEmail(val link: String) : AuthenticationStep

    data class Authenticated(val email: String?) : AuthenticationStep
}
