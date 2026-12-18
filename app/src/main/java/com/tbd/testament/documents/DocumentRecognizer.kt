package com.tbd.testament.documents

import javax.inject.Inject

/**
 * Turns a read document into a recognized one, or null. Rule-based document types are one implementation
 * (RuleBasedRecognizer); a type that needs a completely different approach can implement this directly.
 */
fun interface DocumentRecognizer {
    fun recognize(document: Document): RecognizedDocument?
}

/** Tries every recognizer registered in DocumentRecognitionModule, so adding a type changes nothing here. */
class DocumentRecognition @Inject constructor(
    private val recognizers: Set<@JvmSuppressWildcards DocumentRecognizer>,
) {

    // Set order isn't guaranteed: once types can overlap, choosing between matching types belongs here
    fun recognize(document: Document): RecognizedDocument? =
        recognizers.firstNotNullOfOrNull { it.recognize(document) }
}
