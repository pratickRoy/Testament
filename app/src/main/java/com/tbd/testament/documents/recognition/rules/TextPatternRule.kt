package com.tbd.testament.documents.recognition.rules

import com.tbd.testament.documents.Document
import com.tbd.testament.documents.recognition.FieldCandidate
import com.tbd.testament.documents.recognition.FieldRule
import com.tbd.testament.documents.recognition.FieldRuleContext

/** Every match of a pattern in the document's reading-order text, converted to a value; null skips a match. */
class TextPatternRule<T : Any>(
    private val pattern: Regex,
    private val score: Double,
    private val convert: (MatchResult) -> T?,
) : FieldRule<T> {

    override suspend fun findCandidates(document: Document, context: FieldRuleContext): List<FieldCandidate<T>> =
        pattern.findAll(document.text).mapNotNull { convert(it) }.map { FieldCandidate(it, score) }.toList()
}
