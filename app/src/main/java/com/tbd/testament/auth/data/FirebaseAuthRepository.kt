package com.tbd.testament.auth.data

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import com.google.firebase.FirebaseException
import com.google.firebase.auth.ActionCodeSettings
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.tbd.testament.BadRequestException
import com.tbd.testament.TestamentException
import com.tbd.testament.auth.AuthErrorCode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseAuthRepository @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    @param:ApplicationContext private val context: Context,
) : AuthRepository {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Needed to resend an SMS code without starting over
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null

    override val isSignedIn: Boolean
        get() = firebaseAuth.currentUser != null

    override val currentUserLabel: String?
        get() = firebaseAuth.currentUser?.let { it.email ?: it.phoneNumber }

    override fun verifyPhoneNumber(
        phoneNumber: String,
        activity: Activity,
        resend: Boolean,
    ): Flow<PhoneVerificationEvent> = callbackFlow {

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {

            // Firebase verified the number without the user typing the code
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                launch {
                    try {
                        firebaseAuth.signInWithCredential(credential).await()
                        send(PhoneVerificationEvent.Verified)
                        close()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        close(e.toPhoneSignInException())
                    }
                }
            }

            override fun onVerificationFailed(exception: FirebaseException) {
                close(exception.toOtpSendException())
            }

            override fun onCodeSent(verificationId: String, token: PhoneAuthProvider.ForceResendingToken) {
                resendToken = token
                trySend(PhoneVerificationEvent.CodeSent(verificationId))
            }

            // Firebase stopped waiting to read the SMS automatically; the user can still type the code
            override fun onCodeAutoRetrievalTimeOut(verificationId: String) {
                close()
            }
        }

        val options = PhoneAuthOptions.newBuilder(firebaseAuth)
            .setPhoneNumber(phoneNumber)
            .setTimeout(PHONE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
            .apply { if (resend) resendToken?.let { setForceResendingToken(it) } }
            .build()

        PhoneAuthProvider.verifyPhoneNumber(options)

        awaitClose()
    }

    override suspend fun signInWithOtp(verificationId: String, code: String) {
        val credential = try {
            PhoneAuthProvider.getCredential(verificationId, code)
        } catch (e: IllegalArgumentException) {
            // Only thrown when the code or verification ID is empty
            throw BadRequestException(AuthErrorCode.OTP_INVALID, e)
        }

        mapErrors({ it.toPhoneSignInException() }) {
            firebaseAuth.signInWithCredential(credential).await()
        }
    }

    override suspend fun sendEmailLink(email: String) {
        val projectId = checkNotNull(firebaseAuth.app.options.projectId) { "Firebase project ID missing" }

        val actionCodeSettings = ActionCodeSettings.newBuilder()
            // Where the browser ends up if the link is opened without the app.
            // Must be an authorized domain in the Firebase Console.
            .setUrl("https://$projectId.firebaseapp.com")
            .setHandleCodeInApp(true)
            .setAndroidPackageName(context.packageName, true, null)
            .build()

        mapErrors({ it.toEmailLinkSendException() }) {
            firebaseAuth.sendSignInLinkToEmail(email, actionCodeSettings).await()
        }

        // signInWithEmailLink needs the address again when the link is opened
        prefs.edit { putString(KEY_PENDING_EMAIL, email) }
    }

    override fun extractEmailSignInLink(uri: String): String? {
        if (firebaseAuth.isSignInWithEmailLink(uri)) return uri

        // Links opened through the hosting domain wrap the real link in a "link" parameter
        val inner = runCatching { Uri.parse(uri).getQueryParameter("link") }.getOrNull() ?: return null
        return inner.takeIf { firebaseAuth.isSignInWithEmailLink(it) }
    }

    override val pendingEmail: String?
        get() = prefs.getString(KEY_PENDING_EMAIL, null)

    override suspend fun signInWithEmailLink(email: String, link: String) {
        mapErrors({ it.toEmailLinkSignInException() }) {
            firebaseAuth.signInWithEmailLink(email, link).await()
        }
        prefs.edit { remove(KEY_PENDING_EMAIL) }
    }

    override fun signOut() {
        firebaseAuth.signOut()
        resendToken = null
    }

    /** Runs [block] and turns any Firebase failure into a TestamentException using [map]. */
    private inline fun <T> mapErrors(map: (Exception) -> TestamentException, block: () -> T): T =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: TestamentException) {
            throw e
        } catch (e: Exception) {
            throw map(e)
        }

    private companion object {
        const val PREFS_NAME = "auth"
        const val KEY_PENDING_EMAIL = "pending_email"
        const val PHONE_TIMEOUT_SECONDS = 60L
    }
}
