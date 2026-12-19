package com.tbd.testament.documents

/** A kind of document described by its fields, and how to build it once each field has one value. */
interface DocumentType<T : RecognizedDocument> {

    val fields: List<DocumentField<*>>

    fun create(foundValues: FoundValues): T
}

/** A named value a document type needs, with the rules that can find it, most preferred first. */
class DocumentField<T : Any>(val name: String, private val rules: List<FieldRule<T>>) {

    /** Every rule's candidates in rule order, each value once. */
    fun findCandidates(document: Document): List<FieldCandidate<T>> =
        rules.flatMap { it.findCandidates(document) }.distinctBy { it.value }
}

/** The value chosen for each field, read back with the field itself so the type is known. */
class FoundValues(private val valuesByField: Map<DocumentField<*>, Any>) {

    @Suppress("UNCHECKED_CAST")
    operator fun <T : Any> get(field: DocumentField<T>): T = valuesByField.getValue(field) as T
}

/**
 * A document type the document might be, with every candidate its fields found. The same idea at two
 * levels: a field with one candidate is settled, and so is a document with one top-scoring candidate type.
 */
data class DocumentCandidate(
    val documentType: DocumentType<*>,
    val fieldCandidates: Map<DocumentField<*>, List<FieldCandidate<*>>>,
    val score: Int,
) {

    /** The finished document when every field has exactly one candidate, otherwise null. */
    fun resolve(): RecognizedDocument? {
        if (fieldCandidates.values.any { it.size != 1 }) return null
        return documentType.create(FoundValues(fieldCandidates.mapValues { (_, candidates) -> candidates.single().value }))
    }
}

/** Scores how well a document type's fields matched, or returns null when it isn't a match at all. */
fun interface MatchPolicy {
    fun score(fieldCandidates: Map<DocumentField<*>, List<FieldCandidate<*>>>): Int?
}

/** Every field must have a candidate. Types with more fields score higher, so the more specific type wins. */
object FullMatchPolicy : MatchPolicy {

    override fun score(fieldCandidates: Map<DocumentField<*>, List<FieldCandidate<*>>>): Int? =
        fieldCandidates.size.takeIf { fieldCandidates.values.none { it.isEmpty() } }
}

class RuleBasedRecognizer(
    private val documentType: DocumentType<*>,
    private val matchPolicy: MatchPolicy = FullMatchPolicy,
) : DocumentRecognizer {

    override fun findCandidate(document: Document): DocumentCandidate? {
        val fieldCandidates = documentType.fields.associateWith { it.findCandidates(document) }
        val score = matchPolicy.score(fieldCandidates) ?: return null
        return DocumentCandidate(documentType, fieldCandidates, score)
    }
}
