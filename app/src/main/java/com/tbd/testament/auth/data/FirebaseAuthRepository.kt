package com.tbd.testament.auth.data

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
class FirebaseAuthRepository @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    @param:ApplicationContext private val context: Context,
    private val exceptionTranslator: FirebaseExceptionTranslator,
) : AuthRepository {

    private val preferences = exceptionTranslator.translate {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    }

    override val isSignedIn: Boolean
        get() = exceptionTranslator.translate { firebaseAuth.currentUser != null }

    override val currentUserEmail: String?
        get() = exceptionTranslator.translate { firebaseAuth.currentUser?.email }

    /** Waits for Firebase to accept the send request and saves the address for link redemption. */
    override suspend fun sendEmailLink(email: String) =
        exceptionTranslator.translate(exceptionTranslator::emailLinkSendFailure) {
            val projectId = checkNotNull(firebaseAuth.app.options.projectId) { "Firebase project ID missing" }
            val actionCodeSettings = ActionCodeSettings.newBuilder()
                .setUrl("https://$projectId.firebaseapp.com")
                .setHandleCodeInApp(true)
                .setAndroidPackageName(context.packageName, true, null)
                .build()

            firebaseAuth.sendSignInLinkToEmail(email, actionCodeSettings).await()

            // The email is needed when Android opens the link, potentially in a new app process.
            preferences.edit { putString(PENDING_EMAIL_KEY, email) }
        }

    override fun prepareEmailLinkSignIn(uri: String): EmailLinkSignInRequest? = exceptionTranslator.translate {
        val link = extractEmailSignInLink(uri) ?: return@translate null
        EmailLinkSignInRequest(link, preferences.getString(PENDING_EMAIL_KEY, null))
    }

    override suspend fun signInWithEmailLink(email: String, link: String) =
        exceptionTranslator.translate(exceptionTranslator::emailLinkSignInFailure) {
            firebaseAuth.signInWithEmailLink(email, link).await()
            preferences.edit { remove(PENDING_EMAIL_KEY) }
        }

    override fun signOut() = exceptionTranslator.translate { firebaseAuth.signOut() }

    private fun extractEmailSignInLink(uri: String): String? {
        if (firebaseAuth.isSignInWithEmailLink(uri)) return uri

        val hostingLink = uri.toUri()
        if (!hostingLink.isHierarchical) return null
        val innerLink = hostingLink.getQueryParameter("link") ?: return null
        return innerLink.takeIf(firebaseAuth::isSignInWithEmailLink)
    }

    private companion object {
        const val PREFERENCES_NAME = "auth"
        const val PENDING_EMAIL_KEY = "pending_email"
    }
}
