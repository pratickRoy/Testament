package com.tbd.testament.auth.data

import android.app.Activity
import kotlinx.coroutines.flow.Flow

/**
 * Sign-in operations. Every failure is thrown as a TestamentException
 * (BadRequest, Retryable or NonRetryable) with the original error as its cause.
 */
interface AuthRepository {

    val isSignedIn: Boolean

    /** Email or phone number of the signed-in user, if any. */
    val currentUserLabel: String?

    /**
     * Sends an SMS code. Emits CodeSent when the SMS goes out, and Verified if Firebase
     * confirms the number by itself (instant verification or SMS auto-read), in which
     * case the user is already signed in. Pass resend = true to send the code again.
     */
    fun verifyPhoneNumber(phoneNumber: String, activity: Activity, resend: Boolean): Flow<PhoneVerificationEvent>

    suspend fun signInWithOtp(verificationId: String, code: String)

    /** Sends a sign-in email and remembers the address for when the link is opened. */
    suspend fun sendEmailLink(email: String)

    /** Returns the Firebase sign-in link inside [uri], or null if it isn't one. */
    fun extractEmailSignInLink(uri: String): String?

    /** The address the last sign-in email was sent to on this device. */
    val pendingEmail: String?

    suspend fun signInWithEmailLink(email: String, link: String)

    fun signOut()
}

sealed interface PhoneVerificationEvent {
    data class CodeSent(val verificationId: String) : PhoneVerificationEvent
    data object Verified : PhoneVerificationEvent
}
