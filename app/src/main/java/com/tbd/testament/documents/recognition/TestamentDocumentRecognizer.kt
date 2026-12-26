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

    suspend fun recognize(document: Document): TestamentDocumentRecognition {
        val everyCandidate = mutableListOf<TestamentDocumentCandidate>()
        for (finder in finders) {
            val candidates = finder.find(document)
            everyCandidate += candidates
            val topScore = candidates.mapNotNull { it.score }.maxOrNull() ?: continue
            return TestamentDocumentRecognition(candidates.filter { it.score == topScore }, everyCandidate)
        }
        return TestamentDocumentRecognition(pickedCandidates = emptyList(), everyCandidate)
    }
}

/**
 * What recognizing a document found.
 *
 * @property pickedCandidates the first finder's top-scoring accepted candidates, which the app acts on: none when
 * nothing matched, more than one on a tie
 * @property everyCandidate every candidate from every finder that ran, rejected ones included, so a wrong or missed
 * type can still be inspected and corrected
 */
data class TestamentDocumentRecognition(
    val pickedCandidates: List<TestamentDocumentCandidate>,
    val everyCandidate: List<TestamentDocumentCandidate>,
)
