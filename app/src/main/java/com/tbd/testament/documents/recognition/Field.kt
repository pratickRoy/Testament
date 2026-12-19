package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document
import javax.inject.Inject

/** One value a document type needs, with every rule that can find it. */
class Field<T : Any>(private val rules: List<FieldRule<T>>) {

    /** Every rule's candidates, highest score first, each value once with its best score. */
    suspend fun findCandidates(document: Document, context: FieldRuleContext): List<FieldCandidate<T>> =
        rules.flatMap { it.findCandidates(document, context) }
            .sortedByDescending { it.score }
            .distinctBy { it.value }
}

/** A value a rule found, and how much the rule trusts it, from 0 to 1. */
data class FieldCandidate<T : Any>(val value: T, val score: Double)

/** One way of finding a field's value. A new approach, such as a layout or language model rule, is a new implementation. */
fun interface FieldRule<T : Any> {
    suspend fun findCandidates(document: Document, context: FieldRuleContext): List<FieldCandidate<T>>
}

/**
 * What rules can use beyond the document itself. Empty for now; services a rule needs, such as a
 * language model client shared across fields, get injected here.
 */
class FieldRuleContext @Inject constructor()
