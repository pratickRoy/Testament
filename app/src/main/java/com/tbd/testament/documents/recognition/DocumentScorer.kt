package com.tbd.testament.documents.recognition

/** Turns every field's candidates into the document's score, or null when it isn't a match at all. */
fun interface DocumentScorer {
    fun score(fieldCandidates: List<List<FieldCandidate<*>>>): Double?
}

/** Every field must have a candidate. Types with more fields score higher, so the more specific type wins. */
object FullMatchScorer : DocumentScorer {

    override fun score(fieldCandidates: List<List<FieldCandidate<*>>>): Double? =
        fieldCandidates.size.toDouble().takeIf { fieldCandidates.none { it.isEmpty() } }
}
