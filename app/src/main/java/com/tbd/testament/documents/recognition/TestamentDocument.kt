package com.tbd.testament.documents.recognition

/** A finished document. Generated from a @TestamentDocumentDefinition, e.g. SavingsAccount. */
interface TestamentDocument

/** A document type the document might be, with every value each of its fields found. Generated per definition. */
interface TestamentDocumentCandidate {

    /** How well the document matched this type, from the definition's scorer. Higher is better. */
    val score: Double

    /** Every leaf field's candidates, nested fields included, in declaration order. */
    val fieldCandidates: List<List<FieldCandidate<*>>>

    /** The finished document when every field has exactly one candidate, otherwise null. */
    fun resolve(): TestamentDocument?
}
