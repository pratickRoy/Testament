package com.tbd.testament.auth

import android.util.Patterns
import androidx.lifecycle.ViewModel
import com.tbd.testament.MainActivity
import com.google.firebase.FirebaseException
import com.google.firebase.auth.ActionCodeSettings
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit

sealed class AuthState {
    object AuthIdInputRequest : AuthState()
    data class PhoneOtpSent(val phone: String, val verificationId: String) : AuthState()
    data class EmailLinkSent(val emailId: String) : AuthState()
    object Loading : AuthState()
    object Success : AuthState()
    data class Error(val message: String) : AuthState()
}
class AuthViewModel : ViewModel() {

    private val auth by lazy { FirebaseAuth.getInstance() }

    private val _authState = MutableStateFlow<AuthState>(AuthState.AuthIdInputRequest);
    val authState : StateFlow<AuthState> = _authState.asStateFlow()

    fun submitId(id : String, activity: MainActivity) {

        if (Patterns.PHONE.matcher(id).matches()) {
            sendPhoneOtp(id, activity)
        } else if (Patterns.EMAIL_ADDRESS.matcher(id).matches()) {
            sendEmailLink(id)
        } else {
            _authState.value = AuthState.Error("Please enter valid phone/email address");
        }
    }

    fun sendPhoneOtp(phoneNumber: String, activity: MainActivity) {

        _authState.value = AuthState.Loading

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                signInWithPhoneCredential(credential)
            }

            override fun onVerificationFailed(exception: FirebaseException) {
                _authState.value = AuthState.Error(exception.localizedMessage ?: "SMS Verification Failed")
            }

            override fun onCodeSent(verificationId: String, token: PhoneAuthProvider.ForceResendingToken) {
                _authState.value = AuthState.PhoneOtpSent(phoneNumber, verificationId);
            }

        }

        val options = PhoneAuthOptions
            .newBuilder(auth)
            .setPhoneNumber(phoneNumber)
            .setCallbacks(callbacks)
            .setActivity(activity)
            .setTimeout(60L, TimeUnit.SECONDS)
            .build()

        PhoneAuthProvider.verifyPhoneNumber(options)
    }

    fun sendEmailLink(emailId: String) {

        _authState.value = AuthState.Loading

        val actionCodeSettings = ActionCodeSettings.newBuilder()
            .setUrl("https://testament-f6532.firebaseapp.com")
            .setHandleCodeInApp(true)
            .setAndroidPackageName("com.tbd.testament", true, null)
            .build()

        auth.sendSignInLinkToEmail(emailId, actionCodeSettings)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    _authState.value = AuthState.EmailLinkSent(emailId)
                } else {
                    _authState.value = AuthState.Error(task.exception?.localizedMessage ?: "Email Verification Failed")
                }
            }
    }

    fun manuallyVerifyPhoneOtp(verificationId: String, otpId: String) {

        _authState.value = AuthState.Loading

        try {
            val credential = PhoneAuthProvider.getCredential(verificationId, otpId)
            signInWithPhoneCredential(credential)
        } catch (_: Exception) {
            _authState.value = AuthState.Error("SMS Verification Failed")
        }
    }

    fun signInWithPhoneCredential(credential: PhoneAuthCredential) {

        _authState.value = AuthState.Loading

        auth.signInWithCredential(credential)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    _authState.value = AuthState.Success
                } else {
                    _authState.value = AuthState.Error(task.exception?.localizedMessage ?: "AuthN Failed")
                }
            }
    }

    fun reset() {
        _authState.value = AuthState.AuthIdInputRequest
    }
}