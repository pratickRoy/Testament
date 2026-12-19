package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document
import javax.inject.Inject

/**
 * Tries each finder in order and keeps the first one's top-scoring candidates. Finders, and their order,
 * come from DocumentRecognitionModule.
 */
class TestamentDocumentRecognition @Inject constructor(
    private val finders: List<@JvmSuppressWildcards TestamentDocumentCandidateFinder>,
) {

    /** Every top-scoring candidate: none when nothing matched, more than one on a tie. */
    suspend fun findCandidates(document: Document): List<TestamentDocumentCandidate> {
        for (finder in finders) {
            val candidates = finder.find(document)
            val topScore = candidates.maxOfOrNull { it.score } ?: continue
            return candidates.filter { it.score == topScore }
        }
        return emptyList()
    }
}
