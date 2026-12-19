package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document
import javax.inject.Inject

/**
 * One value a document type needs: every rule that can find it, and every check a found value must pass.
 * Validators belong to the field rather than a rule, so a value passes the same checks wherever it came from.
 */
class Field<T : Any>(
    private val rules: List<FieldRule<T>>,
    private val validators: List<FieldValidator<T>> = emptyList(),
) {

    /** Every valid candidate the rules found, highest score first, each value once with its best score. */
    suspend fun findCandidates(document: Document, context: FieldRuleContext): List<FieldCandidate<T>> =
        rules.flatMap { it.findCandidates(document, context) }
            .filter { candidate -> isValid(candidate.value) }
            .sortedByDescending { it.score }
            .distinctBy { it.value }

    fun isValid(value: T): Boolean = validators.all { it.isValid(value) }
}

/** A value a rule found, and how much the rule trusts it, from 0 to 1. */
data class FieldCandidate<T : Any>(val value: T, val score: Double)

/** One way of finding a field's value. A new approach, such as a layout rule, is a new implementation. */
fun interface FieldRule<T : Any> {
    suspend fun findCandidates(document: Document, context: FieldRuleContext): List<FieldCandidate<T>>
}

/** A check every found value must pass, e.g. an account number's length. */
fun interface FieldValidator<in T : Any> {
    fun isValid(value: T): Boolean
}

/** What rules can use beyond the document itself. Empty for now; services a rule needs get injected here. */
class FieldRuleContext @Inject constructor()
