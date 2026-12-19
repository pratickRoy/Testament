package com.tbd.testament.documents.recognition

/**
 * Marks an object that defines a document type. Each Field<T> property is one value the document holds,
 * and each nested object groups related fields, e.g.
 *
 * ```
 * @TestamentDocumentDefinition
 * object SavingsAccountDocument {
 *     val bankName = Field(rules = …)
 *     object Account {
 *         val number = Field(rules = …, isValid = { … })
 *     }
 * }
 * ```
 *
 * The object must be named after its document with a `Document` suffix. From `SavingsAccountDocument` the
 * build generates `SavingsAccount` (fields become properties, nested objects nested classes),
 * `SavingsAccountCandidate`, `SavingsAccountSchema` and a Hilt module registering the schema.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
annotation class TestamentDocumentDefinition
