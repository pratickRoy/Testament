package com.tbd.testament.di

import com.tbd.testament.auth.data.AuthRepository
import com.tbd.testament.auth.data.FirebaseAuthRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthModule {

    /** Supplies FirebaseAuthRepository wherever Hilt injects AuthRepository. */
    @Binds
    abstract fun bindAuthRepository(repository: FirebaseAuthRepository): AuthRepository
}
