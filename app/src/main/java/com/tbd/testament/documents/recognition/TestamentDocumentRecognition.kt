package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document
import javax.inject.Inject

/** Asks every generated finder, so adding a document type changes nothing here. */
class TestamentDocumentRecognition @Inject constructor(
    private val finders: Set<@JvmSuppressWildcards TestamentDocumentCandidateFinder>,
) {

    /** Every top-scoring candidate: none when nothing matched, more than one on a tie. */
    suspend fun findCandidates(document: Document): List<TestamentDocumentCandidate> {
        val candidates = finders.mapNotNull { it.find(document) }
        val topScore = candidates.maxOfOrNull { it.score } ?: return emptyList()
        return candidates.filter { it.score == topScore }
    }
}
