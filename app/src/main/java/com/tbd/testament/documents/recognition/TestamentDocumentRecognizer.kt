package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document
import javax.inject.Inject

/**
 * Recognizes which document types a document might be. Tries each finder in the order set in
 * DocumentRecognitionModule; a later finder only runs when every earlier one found nothing its scorer accepted.
 */
class TestamentDocumentRecognizer @Inject constructor(
    private val finders: List<@JvmSuppressWildcards TestamentDocumentCandidateFinder>,
) {

    /** The first finder's top-scoring accepted candidates: none when nothing matched, more than one on a tie. */
    suspend fun findCandidates(document: Document): List<TestamentDocumentCandidate> {
        for (finder in finders) {
            val candidates = finder.find(document)
            val topScore = candidates.mapNotNull { it.score }.maxOrNull() ?: continue
            return candidates.filter { it.score == topScore }
        }
        return emptyList()
    }
}
