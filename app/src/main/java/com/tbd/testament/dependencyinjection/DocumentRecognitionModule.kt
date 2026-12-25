package com.tbd.testament.dependencyinjection

import com.tbd.testament.documents.recognition.RuleCandidateFinder
import com.tbd.testament.documents.recognition.TestamentDocumentCandidateFinder
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object DocumentRecognitionModule {

    /** Finders in the order the recognizer tries them; a later one only runs when every earlier one found nothing accepted. */
    @Provides
    fun provideDocumentCandidateFinders(ruleCandidateFinder: RuleCandidateFinder): List<TestamentDocumentCandidateFinder> =
        listOf(ruleCandidateFinder)
}
