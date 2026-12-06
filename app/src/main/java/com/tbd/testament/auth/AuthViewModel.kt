package com.tbd.testament.auth

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tbd.testament.BadRequestException
import com.tbd.testament.TestamentException
import com.tbd.testament.auth.data.AuthRepository
import com.tbd.testament.auth.data.EmailLinkInbox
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
        if (authRepository.isSignedIn) AuthState(step = AuthStep.Authenticated) else AuthState()
    )
    val state: StateFlow<AuthState> = _state.asStateFlow()

    // The request in progress. Starting a new one or going back cancels it,
    // so a late result can't overwrite the current screen.
    private var requestJob: Job? = null

    init {
        observeEmailLinks()
    }

    private fun observeEmailLinks() {
        viewModelScope.launch {
            emailLinkInbox.link.filterNotNull().collect {
                emailLinkInbox.take()?.let(::onEmailLinkOpened)
            }
        }
    }

    fun submitEmail(input: String) {
        val current = _state.value
        if (current.step !is AuthStep.EnterEmail || current.isLoading) return

        val email = input.trim()
        if (!isEmail(email)) {
            _state.update { it.exception(BadRequestException(AuthErrorCode.INVALID_EMAIL)) }
            return
        }
        launchRequest {
            authRepository.sendEmailLink(email)
            _state.update { it.moveTo(AuthStep.VerifyEmail(email)) }
        }
    }

    fun confirmEmail(input: String) {
        val current = _state.value
        val step = current.step as? AuthStep.ConfirmEmail ?: return
        if (current.isLoading) return

        val email = input.trim()
        if (!isEmail(email)) {
            _state.update { it.exception(BadRequestException(AuthErrorCode.INVALID_EMAIL)) }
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

    private fun onEmailLinkOpened(uri: String) {
        if (_state.value.step is AuthStep.Authenticated) return

        val request = try {
            authRepository.prepareEmailLinkSignIn(uri) ?: return
        } catch (exception: TestamentException) {
            _state.update { it.exception(exception, isLoading = it.isLoading) }
            return
        }

        val email = request.requestedEmail
        if (email == null) {
            requestJob?.cancel()
            requestJob = null
            _state.value = AuthState(step = AuthStep.ConfirmEmail(request.link))
            return
        }
        signInWithEmailLink(email, request.link)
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
}
