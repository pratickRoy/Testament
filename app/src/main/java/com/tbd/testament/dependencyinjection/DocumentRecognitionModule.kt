package com.tbd.testament.dependencyinjection

import com.tbd.testament.documents.DocumentRecognizer
import com.tbd.testament.documents.RuleBasedRecognizer
import com.tbd.testament.documents.SavingsAccountType
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
object DocumentRecognitionModule {

    /** Each document type registers its recognizer here with one more @IntoSet provider. */
    @Provides
    @IntoSet
    fun provideSavingsAccountRecognizer(): DocumentRecognizer = RuleBasedRecognizer(SavingsAccountType)
}
