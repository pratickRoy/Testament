package com.tbd.testament.documents.recognition

/** Turns every field's candidates into the document's score, or null when it isn't a match at all. */
fun interface DocumentScorer {
    fun score(fieldCandidates: List<List<FieldCandidate<*>>>): Double?
}

/**
 * Every field must have a candidate with a score above zero. The score is the sum of each field's best
 * candidate score, so more fields and stronger evidence both count.
 */
object FullMatchScorer : DocumentScorer {

    override fun score(fieldCandidates: List<List<FieldCandidate<*>>>): Double? {
        val bestScores = fieldCandidates.map { candidates -> candidates.maxOfOrNull { it.score } ?: return null }
        return bestScores.takeIf { scores -> scores.all { it > 0 } }?.sum()
    }
}
