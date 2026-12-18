package com.tbd.testament.documents

/** A kind of document described by rules: what identifies it, its fields, and how to build it from their values. */
interface DocumentType<T : RecognizedDocument> {

    /** Each must find something before fields are looked for, e.g. a "Savings" keyword. */
    val identifyingRules: List<FieldRule<*>>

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

/** Decides whether a field's candidates are enough to call it a match, and which value each field takes. */
fun interface MatchPolicy {
    fun chooseValues(candidatesByField: Map<DocumentField<*>, List<FieldCandidate<*>>>): FoundValues?
}

/** Every field must have a candidate; each takes its most preferred one. */
object FullMatchPolicy : MatchPolicy {

    override fun chooseValues(candidatesByField: Map<DocumentField<*>, List<FieldCandidate<*>>>): FoundValues? {
        if (candidatesByField.values.any { it.isEmpty() }) return null
        return FoundValues(candidatesByField.mapValues { (_, candidates) -> candidates.first().value })
    }
}

class RuleBasedRecognizer(
    private val documentType: DocumentType<*>,
    private val matchPolicy: MatchPolicy = FullMatchPolicy,
) : DocumentRecognizer {

    override fun recognize(document: Document): RecognizedDocument? {
        if (documentType.identifyingRules.any { it.findCandidates(document).isEmpty() }) return null
        val candidatesByField = documentType.fields.associateWith { it.findCandidates(document) }
        return matchPolicy.chooseValues(candidatesByField)?.let(documentType::create)
    }
}
