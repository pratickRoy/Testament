package com.tbd.testament.authentication.data

/** Passwordless email sign-in and sign-out. Failures are reported as TestamentException. */
interface AuthenticationRepository {

    /** Requests a sign-in email and remembers the address for link redemption. */
    suspend fun sendEmailLink(email: String)

    /** Redeems an incoming link using the supplied email or the address saved on this device. */
    suspend fun signInWithEmailLink(link: String, email: String? = null): EmailLinkSignInResult

    fun signOut()
}

sealed interface EmailLinkSignInResult {
    data object UnrecognizedLink : EmailLinkSignInResult
    data object EmailRequired : EmailLinkSignInResult
    data class SignedIn(val email: String) : EmailLinkSignInResult
}
