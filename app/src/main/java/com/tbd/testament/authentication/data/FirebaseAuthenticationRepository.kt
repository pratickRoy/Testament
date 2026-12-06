package com.tbd.testament.authentication.data

import android.content.Context
import androidx.core.content.edit
import androidx.core.net.toUri
import com.google.firebase.auth.ActionCodeSettings
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseAuthenticationRepository @Inject constructor(
    private val firebaseAuthentication: FirebaseAuth,
    @param:ApplicationContext private val context: Context,
    private val exceptionTranslator: FirebaseExceptionTranslator,
) : AuthenticationRepository {

    private val preferences = exceptionTranslator.translate {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    }

    override fun getCurrentSignedInUser(): SignedInUser? = exceptionTranslator.translate {
        firebaseAuthentication.currentUser?.let { SignedInUser(it.email) }
    }

    /** Waits for Firebase to accept the send request and saves the address for link redemption. */
    override suspend fun sendEmailLink(email: String) =
        exceptionTranslator.translate(exceptionTranslator::emailLinkSendFailure) {
            val projectId = checkNotNull(firebaseAuthentication.app.options.projectId) { "Firebase project ID missing" }
            val actionCodeSettings = ActionCodeSettings.newBuilder()
                .setUrl("https://$projectId.firebaseapp.com")
                .setHandleCodeInApp(true)
                .setAndroidPackageName(context.packageName, true, null)
                .build()

            firebaseAuthentication.sendSignInLinkToEmail(email, actionCodeSettings).await()

            // The email is needed when Android opens the link, potentially in a new app process.
            preferences.edit { putString(PENDING_EMAIL_KEY, email) }
        }

    override suspend fun signInWithEmailLink(link: String, email: String?): EmailLinkSignInResult =
        exceptionTranslator.translate(exceptionTranslator::emailLinkSignInFailure) {
            val firebaseLink = extractEmailSignInLink(link)
                ?: return@translate EmailLinkSignInResult.UnrecognizedLink
            val requestedEmail = email ?: preferences.getString(PENDING_EMAIL_KEY, null)
                ?: return@translate EmailLinkSignInResult.EmailRequired
            val result = firebaseAuthentication.signInWithEmailLink(requestedEmail, firebaseLink).await()
            preferences.edit { remove(PENDING_EMAIL_KEY) }
            EmailLinkSignInResult.SignedIn(result.user?.email ?: requestedEmail)
        }

    override fun signOut() = exceptionTranslator.translate { firebaseAuthentication.signOut() }

    private fun extractEmailSignInLink(uri: String): String? {
        if (firebaseAuthentication.isSignInWithEmailLink(uri)) return uri

        val hostingLink = uri.toUri()
        if (!hostingLink.isHierarchical) return null
        val innerLink = hostingLink.getQueryParameter("link") ?: return null
        return innerLink.takeIf(firebaseAuthentication::isSignInWithEmailLink)
    }

    private companion object {
        const val PREFERENCES_NAME = "auth"
        const val PENDING_EMAIL_KEY = "pending_email"
    }
}
