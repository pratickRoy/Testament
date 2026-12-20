package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document
import javax.inject.Inject

/**
 * Turns a document into the document types it might be. Tries each finder in the order set in
 * DocumentRecognitionModule; a later finder only runs when every earlier one found nothing.
 */
class TestamentDocumentRecognition @Inject constructor(
    private val finders: List<@JvmSuppressWildcards TestamentDocumentCandidateFinder>,
) {

    /** The first finder's top-scoring candidates: none when nothing matched, more than one on a tie. */
    suspend fun findCandidates(document: Document): List<TestamentDocumentCandidate> {
        for (finder in finders) {
            val candidates = finder.find(document)
            val topScore = candidates.maxOfOrNull { it.score } ?: continue
            return candidates.filter { it.score == topScore }
        }
        return emptyList()
    }
}
