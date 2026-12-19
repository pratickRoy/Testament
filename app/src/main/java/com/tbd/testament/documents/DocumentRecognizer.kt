package com.tbd.testament.documents

import javax.inject.Inject

/**
 * Says whether a document might be one document type, and how strongly. Rule-based types are one
 * implementation (RuleBasedRecognizer); a type that needs a completely different approach can implement
 * this directly.
 */
fun interface DocumentRecognizer {
    fun findCandidate(document: Document): DocumentCandidate?
}

/** Asks every recognizer registered in DocumentRecognitionModule, so adding a type changes nothing here. */
class DocumentRecognition @Inject constructor(
    private val recognizers: Set<@JvmSuppressWildcards DocumentRecognizer>,
) {

    /** Every top-scoring candidate: none when nothing matched, more than one on a tie. */
    fun findCandidates(document: Document): List<DocumentCandidate> {
        val candidates = recognizers.mapNotNull { it.findCandidate(document) }
        val topScore = candidates.maxOfOrNull { it.score } ?: return emptyList()
        return candidates.filter { it.score == topScore }
    }
}
