package com.tbd.testament.authentication

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tbd.testament.BadRequestException
import com.tbd.testament.TestamentException
import com.tbd.testament.authentication.data.AuthenticationRepository
import com.tbd.testament.authentication.data.EmailLinkSignInResult
import com.tbd.testament.authentication.data.FirebaseAuthenticationSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthenticationViewModel @Inject constructor(
    private val authenticationRepository: AuthenticationRepository,
    private val authenticationSession: FirebaseAuthenticationSession,
) : ViewModel() {

    private val mutableState = MutableStateFlow(
        authenticationSession.account?.let { AuthenticationState(AuthenticationStep.Authenticated(it.email)) }
            ?: AuthenticationState()
    )
    val state: StateFlow<AuthenticationState> = mutableState.asStateFlow()

    private var requestJob: Job? = null

    fun submitEmail(input: String) {
        allowedStep<AuthenticationStep.EnterEmail>() ?: return
        val email = validateEmail(input) ?: return

        launchRequest {
            authenticationRepository.sendEmailLink(email)
            mutableState.update { it.moveTo(AuthenticationStep.VerifyEmail(email)) }
        }
    }

    fun confirmEmail(input: String) {
        val step = allowedStep<AuthenticationStep.ConfirmEmail>() ?: return
        val email = validateEmail(input) ?: return
        signInWithEmailLink(step.link, email)
    }

    fun openEmailLink(link: String) {
        allowedStep<AuthenticationStep>(allowWhileLoading = true, accepts = ::isSignedOutStep) ?: return

        viewModelScope.launch {
            // Let an active send finish saving its email before trying to redeem a link.
            requestJob?.join()
            allowedStep<AuthenticationStep>(accepts = ::isSignedOutStep) ?: return@launch
            signInWithEmailLink(link)
        }
    }

    fun startOver() {
        allowedStep<AuthenticationStep> {
            it is AuthenticationStep.VerifyEmail || it is AuthenticationStep.ConfirmEmail
        } ?: return
        mutableState.value = AuthenticationState()
    }

    fun signOut() {
        allowedStep<AuthenticationStep.Authenticated>() ?: return
        launchRequest {
            authenticationRepository.signOut()
            mutableState.value = AuthenticationState()
        }
    }

    private fun signInWithEmailLink(link: String, email: String? = null) {
        val previousState = mutableState.value
        launchRequest {
            when (val result = authenticationRepository.signInWithEmailLink(link, email)) {
                EmailLinkSignInResult.UnrecognizedLink -> mutableState.value = previousState
                EmailLinkSignInResult.EmailRequired ->
                    mutableState.update { it.moveTo(AuthenticationStep.ConfirmEmail(link)) }
                is EmailLinkSignInResult.SignedIn ->
                    mutableState.update { it.moveTo(AuthenticationStep.Authenticated(result.email)) }
            }
        }
    }

    private inline fun <reified Step : AuthenticationStep> allowedStep(
        allowWhileLoading: Boolean = false,
        accepts: (Step) -> Boolean = { true },
    ): Step? {
        val current = mutableState.value
        if (current.isLoading && !allowWhileLoading) return null
        return (current.step as? Step)?.takeIf(accepts)
    }

    private fun isSignedOutStep(step: AuthenticationStep): Boolean = step !is AuthenticationStep.Authenticated

    private fun validateEmail(input: String): String? {
        val email = input.trim()
        if (Patterns.EMAIL_ADDRESS.matcher(email).matches()) return email
        mutableState.update { it.exception(BadRequestException(AuthenticationErrorCode.INVALID_EMAIL)) }
        return null
    }

    private fun launchRequest(operation: suspend () -> Unit) {
        mutableState.update { it.loading() }
        requestJob = viewModelScope.launch {
            try {
                operation()
            } catch (exception: TestamentException) {
                mutableState.update { it.exception(exception) }
            }
        }
    }
}
