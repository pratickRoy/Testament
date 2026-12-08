package com.tbd.testament.authentication

import com.tbd.testament.TestamentException
import com.tbd.testament.TestamentState

data class AuthenticationState(
    override val step: AuthenticationStep = AuthenticationStep.EnterEmail,
    override val isLoading: Boolean = false,
    override val exception: TestamentException? = null
) : TestamentState<AuthenticationStep, AuthenticationState> {

    override fun copyState(step: AuthenticationStep, isLoading: Boolean, exception: TestamentException?) =
        copy(step = step, isLoading = isLoading, exception = exception)
}
