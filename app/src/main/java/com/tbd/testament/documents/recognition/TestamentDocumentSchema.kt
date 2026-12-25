package com.tbd.testament.documents.recognition

/**
 * What code that works across document types needs to know about one of them: its fields, its scorer, and
 * how to build its candidate. Generated from each @TestamentDocumentDefinition, e.g. SavingsAccountSchema, and registered
 * with Hilt under its document type.
 */
interface TestamentDocumentSchema<C : TestamentDocumentCandidate> {

    /** Every leaf field, nested ones included, in declaration order. */
    val fields: List<SchemaField>

    val scorer: DocumentScorer

    fun candidateOf(foundCandidates: FoundCandidates, score: Double?): C
}

/** A field and where it sits in the generated classes, e.g. `account.number`. */
class SchemaField(val path: String, val field: Field<*>)

/** The candidates found for each field, read back with the field itself so the type is known. */
class FoundCandidates(private val candidatesByField: Map<Field<*>, List<FieldCandidate<*>>>) {

    // Safe as long as each field's own candidates are stored under it, which is how they're found
    @Suppress("UNCHECKED_CAST")
    operator fun <T : Any> get(field: Field<T>): List<FieldCandidate<T>> = candidatesByField.getValue(field) as List<FieldCandidate<T>>
}
