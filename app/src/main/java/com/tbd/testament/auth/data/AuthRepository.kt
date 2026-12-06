package com.tbd.testament.auth.data

/**
 * Email sign-in and session operations. Failures are reported as TestamentException.
 */
interface AuthRepository {

    val isSignedIn: Boolean

    val currentUserEmail: String?

    /** Sends a sign-in email and remembers the address for when the link is opened. */
    suspend fun sendEmailLink(email: String)

    /** Prepares an incoming sign-in link and includes the email saved on this device, if available. */
    fun prepareEmailLinkSignIn(uri: String): EmailLinkSignInRequest?

    suspend fun signInWithEmailLink(email: String, link: String)

    fun signOut()
}

data class EmailLinkSignInRequest(val link: String, val requestedEmail: String?)
