package com.tbd.testament.authentication.data

/** Passwordless email sign-in and current-user operations. Failures are reported as TestamentException. */
interface AuthenticationRepository {

    /** Returns the current account, or null when the user is signed out. */
    fun getCurrentSignedInUser(): SignedInUser?

    /** Requests a sign-in email and remembers the address for link redemption. */
    suspend fun sendEmailLink(email: String)

    /** Redeems an incoming link using the supplied email or the address saved on this device. */
    suspend fun signInWithEmailLink(link: String, email: String? = null): EmailLinkSignInResult

    fun signOut()
}

data class SignedInUser(val email: String?)

sealed interface EmailLinkSignInResult {
    data object UnrecognizedLink : EmailLinkSignInResult
    data object EmailRequired : EmailLinkSignInResult
    data class SignedIn(val email: String) : EmailLinkSignInResult
}
