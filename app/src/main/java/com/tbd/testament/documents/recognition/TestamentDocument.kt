package com.tbd.testament.documents.recognition

/** A finished document. Generated from a @TestamentDocumentDefinition, e.g. SavingsAccount. */
interface TestamentDocument

/** A document type the document might be, with every value each of its fields found. Generated per definition. */
interface TestamentDocumentCandidate {

    /** The document type this candidate is for, e.g. SavingsAccount. */
    val documentType: Class<out TestamentDocument>

    /**
     * How well the document matched this type, from the definition's scorer. Higher is better. Null when the scorer
     * rejected the type; the candidate is kept so its fields can still be inspected.
     */
    val score: Double?

    /** Every leaf field's candidates by its path, e.g. `account.number`, nested fields included, in declaration order. */
    val fieldCandidatesByPath: Map<String, List<FieldCandidate<*>>>

    /** The finished document when every field has exactly one candidate, otherwise null. */
    fun resolve(): TestamentDocument?
}
