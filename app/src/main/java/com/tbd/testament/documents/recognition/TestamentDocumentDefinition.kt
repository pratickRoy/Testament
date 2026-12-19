package com.tbd.testament.documents.recognition

import kotlin.reflect.KClass

/**
 * Marks an object that defines a document type. Each Field<T> property becomes a property of type T,
 * and each nested object becomes a nested class. From `SavingsAccountDocument` the build generates
 * `SavingsAccount`, `SavingsAccountCandidate`, `SavingsAccountCandidateFinder` and its Hilt module.
 *
 * @property scorer an object that turns the fields' candidates into the document's score
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
annotation class TestamentDocumentDefinition(val scorer: KClass<out DocumentScorer> = FullMatchScorer::class)
