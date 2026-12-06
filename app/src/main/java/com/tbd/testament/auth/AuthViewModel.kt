package com.tbd.testament.auth

import android.app.Activity
import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tbd.testament.BadRequestException
import com.tbd.testament.TestamentException
import com.tbd.testament.auth.data.AuthRepository
import com.tbd.testament.auth.data.EmailLinkInbox
import com.tbd.testament.auth.data.PhoneVerificationEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val emailLinkInbox: EmailLinkInbox,
) : ViewModel() {

    private val _state = MutableStateFlow(
        AuthState(step = if (authRepository.isSignedIn) AuthStep.Authenticated else AuthStep.EnterId)
    )
    val state: StateFlow<AuthState> = _state.asStateFlow()

    // The request in progress. Starting a new one or going back cancels it,
    // so a late result can't overwrite the current screen.
    private var requestJob: Job? = null

    init {
        // Sign-in links opened while (or before) this screen is showing
        viewModelScope.launch {
            emailLinkInbox.link.filterNotNull().collect {
                emailLinkInbox.take()?.let(::onEmailLinkOpened)
            }
        }
    }

    fun submitId(input: String, activity: Activity) {
        val current = _state.value
        if (current.step !is AuthStep.EnterId || current.isLoading) return

        val id = input.trim()
        val phoneNumber = normalizePhoneNumber(id)

        when {
            isEmail(id) -> sendEmailLink(id)
            phoneNumber != null -> sendPhoneOtp(phoneNumber, activity, resend = false)
            else -> _state.update { it.exception(BadRequestException(AuthErrorCode.INVALID_ID)) }
        }
    }

    fun verifyOtp(code: String) {
        val current = _state.value
        val step = current.step as? AuthStep.EnterOtp ?: return
        if (current.isLoading) return

        launchRequest {
            authRepository.signInWithOtp(step.verificationId, code)
            _state.update { it.moveTo(AuthStep.Authenticated) }
        }
    }

    fun resendOtp(activity: Activity) {
        val current = _state.value
        val step = current.step as? AuthStep.EnterOtp ?: return
        if (current.isLoading) return

        sendPhoneOtp(step.phoneNumber, activity, resend = true)
    }

    fun confirmEmail(input: String) {
        val current = _state.value
        val step = current.step as? AuthStep.ConfirmEmail ?: return
        if (current.isLoading) return

        val email = input.trim()
        if (!isEmail(email)) {
            _state.update { it.exception(BadRequestException(AuthErrorCode.INVALID_ID)) }
            return
        }
        signInWithEmailLink(email, step.link)
    }

    /** Back to the start, cancelling anything in progress. */
    fun reset() {
        requestJob?.cancel()
        requestJob = null
        _state.value = AuthState()
    }

    private fun sendPhoneOtp(phoneNumber: String, activity: Activity, resend: Boolean) = launchRequest {
        // Keeps listening after the code is sent, in case Firebase reads the SMS by itself
        authRepository.verifyPhoneNumber(phoneNumber, activity, resend).collect { event ->
            when (event) {
                is PhoneVerificationEvent.CodeSent ->
                    _state.update { it.moveTo(AuthStep.EnterOtp(phoneNumber, event.verificationId)) }

                PhoneVerificationEvent.Verified ->
                    _state.update { it.moveTo(AuthStep.Authenticated) }
            }
        }
    }

    private fun sendEmailLink(email: String) = launchRequest {
        authRepository.sendEmailLink(email)
        _state.update { it.moveTo(AuthStep.VerifyEmail(email)) }
    }

    private fun onEmailLinkOpened(uri: String) {
        val link = authRepository.extractEmailSignInLink(uri) ?: return
        if (_state.value.step is AuthStep.Authenticated) return

        val email = authRepository.pendingEmail
        if (email == null) {
            // Link opened on a device that didn't request it (or after a reinstall)
            requestJob?.cancel()
            _state.value = AuthState(step = AuthStep.ConfirmEmail(link))
            return
        }
        signInWithEmailLink(email, link)
    }

    private fun signInWithEmailLink(email: String, link: String) = launchRequest {
        authRepository.signInWithEmailLink(email, link)
        _state.update { it.moveTo(AuthStep.Authenticated) }
    }

    /** Shows loading, runs [block], and shows any TestamentException it throws. */
    private fun launchRequest(block: suspend () -> Unit) {
        requestJob?.cancel()
        _state.update { it.loading() }
        requestJob = viewModelScope.launch {
            try {
                block()
                // Stop loading if the request ended without moving to another step
                _state.update { if (it.isLoading) it.copyState(it.step, false, null) else it }
            } catch (e: TestamentException) {
                _state.update { it.exception(e) }
            }
        }
    }

    private fun isEmail(input: String) = Patterns.EMAIL_ADDRESS.matcher(input).matches()

    /** Returns the number in E.164 format (+<country code><number>), or null if it isn't one. */
    private fun normalizePhoneNumber(input: String): String? {
        val compact = input.filterNot { it == ' ' || it == '-' || it == '(' || it == ')' }
        return compact.takeIf { E164.matches(it) }
    }

    private companion object {
        val E164 = Regex("^\\+[1-9]\\d{6,14}$")
    }
}
