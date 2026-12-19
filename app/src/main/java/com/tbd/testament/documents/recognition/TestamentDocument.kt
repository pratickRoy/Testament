package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document

/** A finished document. Generated from a @TestamentDocumentDefinition, e.g. SavingsAccount. */
interface TestamentDocument

/** A document type the document might be, with every value each of its fields found. Generated per definition. */
interface TestamentDocumentCandidate {

    val score: Double

    /** Every leaf field's candidates, nested fields included, in declaration order. */
    val fieldCandidates: List<List<FieldCandidate<*>>>

    /** The finished document when every field has exactly one candidate, otherwise null. */
    fun resolve(): TestamentDocument?
}

/** Says whether a document might be one document type. Generated per definition and registered with Hilt. */
interface TestamentDocumentCandidateFinder {
    suspend fun find(document: Document): TestamentDocumentCandidate?
}
