package com.tbd.testament.dependencyinjection

import com.tbd.testament.authentication.data.AuthenticationRepository
import com.tbd.testament.authentication.data.FirebaseAuthenticationRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthenticationModule {

    /** Supplies FirebaseAuthenticationRepository wherever Hilt injects AuthenticationRepository. */
    @Binds
    abstract fun bindAuthenticationRepository(repository: FirebaseAuthenticationRepository): AuthenticationRepository
}
