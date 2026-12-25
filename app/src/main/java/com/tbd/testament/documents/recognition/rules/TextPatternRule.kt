package com.tbd.testament.documents.recognition.rules

import com.tbd.testament.documents.Document
import com.tbd.testament.documents.recognition.FieldCandidate
import com.tbd.testament.documents.recognition.FieldRule
import com.tbd.testament.documents.recognition.RuleMatch

/**
 * Every match of a pattern in the document's reading-order text, converted to a value; null skips a match.
 * [name] says what the pattern looks for, e.g. "IFSC code", and marks the candidates it finds.
 */
class TextPatternRule<T : Any>(
    private val pattern: Regex,
    private val score: Double,
    private val name: String,
    private val convert: (MatchResult) -> T?,
) : FieldRule<T> {

    override fun findCandidates(document: Document): List<FieldCandidate<T>> =
        pattern.findAll(document.text).mapNotNull { convert(it) }.map { FieldCandidate(it, score, listOf(RuleMatch(name, score))) }.toList()
}
