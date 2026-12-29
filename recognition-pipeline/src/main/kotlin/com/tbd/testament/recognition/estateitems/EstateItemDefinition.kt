package com.tbd.testament.recognition.estateitems

import com.tbd.testament.recognition.GenericBuildingBlocks

/**
 * An estate item the pipeline can recognize, e.g. a savings account: its fields, each with the rules that find it, and
 * when a candidate counts as valid. Each definition becomes its own branch of the pipeline.
 */
internal abstract class EstateItemDefinition(val name: String) {

    /** Every field, in the order the estate item declares them. */
    abstract val fields: List<EstateItemField<*>>

    /** Valid when every field has at least one candidate. */
    open fun isValid(candidate: EstateItemCandidate): Boolean = fields.all { candidate.candidatesOf(it).isNotEmpty() }
}

/**
 * One value an estate item needs, e.g. its bank name: the rules that can find it and the check a found value must pass.
 *
 * @property path where the field sits in the estate item, e.g. `account.number`; names its branch
 * @property pluralName what its steps are named after, e.g. `BankNames` for FindCandidateBankNames
 */
internal class EstateItemField<T : Any>(
    val path: String,
    val pluralName: String,
    val rules: List<FieldRule<T>>,
    val isValid: (T) -> Boolean = { true },
)

/** One way of finding a field's values in the building blocks. A new approach is a new implementation. */
internal interface FieldRule<T : Any> {
    val name: String

    fun find(buildingBlocks: GenericBuildingBlocks): List<FoundValue<T>>
}

/** One value one rule saw, before filtering, merging or ranking. */
internal data class FoundValue<T : Any>(val value: T, val score: Double, val ruleName: String)

/** A field's value once duplicates are merged: its best score, and every rule that found it with that rule's score. */
internal data class FieldCandidate<T : Any>(val value: T, val score: Double, val foundBy: List<RuleMatch>)

internal data class RuleMatch(val ruleName: String, val score: Double)

/** A field's candidates, strongest first, labelled with their field so the estate item can read each field's back. */
internal class RankedFieldCandidates(val field: EstateItemField<*>, val candidates: List<FieldCandidate<*>>) {
    override fun toString() = "${field.path}=$candidates"
}

/**
 * What one estate item's rules found in a document: every field's ranked candidates and a score, the sum of each field's
 * best candidate score, with a field that found nothing adding 0. Whether it's valid is decided by the next step.
 */
internal class EstateItemCandidate(val estateItem: EstateItemDefinition, private val rankedFields: List<RankedFieldCandidates>, val score: Double) {

    // Safe as long as each field's candidates are labelled with that field, which is how they're ranked
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> candidatesOf(field: EstateItemField<T>): List<FieldCandidate<T>> =
        rankedFields.single { it.field === field }.candidates as List<FieldCandidate<T>>

    override fun toString() = "${estateItem.name}(score=$score, " + rankedFields.joinToString { "${it.field.path}=${it.candidates.map { candidate -> candidate.value }}" } + ")"
}
