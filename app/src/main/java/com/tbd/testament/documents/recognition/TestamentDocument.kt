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

/** One way of finding candidates in a document, e.g. with rules. Recognition tries each in turn. */
interface TestamentDocumentCandidateFinder {

    /** Every document type the document might be; empty when none matched. */
    suspend fun find(document: Document): List<TestamentDocumentCandidate>
}
