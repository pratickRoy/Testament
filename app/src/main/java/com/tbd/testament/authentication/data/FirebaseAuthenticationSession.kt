package com.tbd.testament.authentication.data

import com.google.firebase.auth.FirebaseAuth
import javax.inject.Inject

class FirebaseAuthenticationSession @Inject constructor(
    private val firebaseAuthentication: FirebaseAuth,
    private val exceptionTranslator: FirebaseExceptionTranslator,
) {

    val account: SignedInAccount?
        get() = exceptionTranslator.translate {
            firebaseAuthentication.currentUser?.let { SignedInAccount(it.email) }
        }

    data class SignedInAccount(val email: String?)
}
