package com.tbd.testament.recognition.estateitems

import com.tbd.testament.recognition.GenericBuildingBlocks

/**
 * An estate item the pipeline can recognize, e.g. a savings account: its fields, each with the rules that find it.
 * Each definition becomes its own branch of the pipeline.
 */
internal abstract class EstateItemDefinition(val name: String) {

    /** Every field, in the order the estate item declares them. */
    abstract val fields: List<EstateItemField<*>>

    /**
     * What a candidate needs found to be valid: each entry is a field that must have a candidate, or fields joined
     * with `or` where any one must, e.g. `listOf(bankName, accountNumber or partialAccountNumber)`. A field in no
     * entry is optional.
     */
    abstract val requiredFields: List<RequiredField>

    // Validity and scoring are pipeline-wide rules, not per estate item (see EstateItemValidityRule and
    // EstateItemScoringRule). If an edge case ever needs an item-specific rule, an open hook here is the place to
    // consider it.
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
    val isValid: (T) -> Boolean,
) : RequiredField

/** An entry of an estate item's requiredFields: one field, or any of several. */
internal sealed interface RequiredField

/** Met when any of its alternatives has a candidate. */
internal class AnyOfFields(val alternatives: List<EstateItemField<*>>) : RequiredField

/** Either side meets the requirement; chains flatten, so `a or b or c` has three alternatives. */
internal infix fun RequiredField.or(other: RequiredField) = AnyOfFields(alternativesOf(this) + alternativesOf(other))

private fun alternativesOf(required: RequiredField): List<EstateItemField<*>> = when (required) {
    is EstateItemField<*> -> listOf(required)
    is AnyOfFields -> required.alternatives
}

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

/** One field's entry in its estate item's candidates: the field, and its candidates strongest first. */
internal class RankedFieldCandidatesEntry(val field: EstateItemField<*>, val candidates: List<FieldCandidate<*>>) {
    override fun toString() = "${field.path}=$candidates"
}

/**
 * What one estate item's rules found in a document: every field's ranked candidates, and a score from the pipeline's
 * scoring rule. Whether it's valid is decided by the next step, with the pipeline's validity rule.
 */
internal class EstateItemCandidate(
    val estateItem: EstateItemDefinition,
    private val rankedFields: List<RankedFieldCandidatesEntry>,
    val score: Double,
) {

    // Safe as long as each field's candidates are labelled with that field, which is how they're ranked
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> candidatesOf(field: EstateItemField<T>): List<FieldCandidate<T>> =
        rankedFields.single { it.field === field }.candidates as List<FieldCandidate<T>>

    override fun toString(): String {
        val fields = rankedFields.joinToString { entry -> "${entry.field.path}=${entry.candidates.map { it.value }}" }
        return "${estateItem.name}(score=$score, $fields)"
    }
}
