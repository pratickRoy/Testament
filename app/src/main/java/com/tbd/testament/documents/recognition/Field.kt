package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document

/**
 * One value a document type needs: every rule that can find it, and the check a found value must pass.
 * The check belongs to the field rather than a rule, so a value passes it wherever it came from.
 */
class Field<T : Any>(
    private val rules: List<FieldRule<T>>,
    val isValid: (T) -> Boolean = { true },
) {

    /** Every valid candidate the rules found, highest score first, each value once with its best score. */
    fun findCandidates(document: Document): List<FieldCandidate<T>> =
        rules.flatMap { it.findCandidates(document) }
            .filter { candidate -> isValid(candidate.value) }
            .sortedByDescending { it.score }
            .distinctBy { it.value }
}

/** A value a rule found, and how much the rule trusts it, from 0 to 1. */
data class FieldCandidate<T : Any>(val value: T, val score: Double)

/** One way of finding a field's value. A new approach, such as a layout rule, is a new implementation. */
fun interface FieldRule<T : Any> {
    fun findCandidates(document: Document): List<FieldCandidate<T>>
}
