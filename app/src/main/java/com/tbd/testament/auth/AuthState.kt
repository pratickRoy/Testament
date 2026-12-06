package com.tbd.testament.auth

import com.tbd.testament.TestamentException
import com.tbd.testament.TestamentState

data class AuthState(
    override val step: AuthStep = AuthStep.EnterEmail,
    override val isLoading: Boolean = false,
    override val exception: TestamentException? = null
) : TestamentState<AuthStep, AuthState> {

    override fun copyState(step: AuthStep, isLoading: Boolean, exception: TestamentException?) =
        copy(step = step, isLoading = isLoading, exception = exception)
}
