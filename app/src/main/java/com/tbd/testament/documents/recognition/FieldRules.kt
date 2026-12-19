package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document

/** Every match of a pattern in the document's reading-order text, converted to a value; null skips a match. */
class TextPatternRule<T : Any>(
    private val pattern: Regex,
    private val score: Double,
    private val convert: (MatchResult) -> T?,
) : FieldRule<T> {

    override suspend fun findCandidates(document: Document, context: FieldRuleContext): List<FieldCandidate<T>> =
        pattern.findAll(document.text).mapNotNull { convert(it) }.map { FieldCandidate(it, score) }.toList()
}

/**
 * Known names, each with aliases, found in the text earliest first. A name inside a longer match isn't a
 * separate mention, e.g. "Bank of India" inside "State Bank of India".
 */
class KnownNameRule<T : Any>(aliasesByValue: Map<T, List<String>>, private val score: Double) : FieldRule<T> {

    private val patternsByValue = aliasesByValue.mapValues { (_, aliases) ->
        aliases.map { alias ->
            val words = alias.split(' ').joinToString("""\s+""") { Regex.escape(it) }
            Regex("""(?<![A-Za-z])$words(?![A-Za-z])""", RegexOption.IGNORE_CASE)
        }
    }

    override suspend fun findCandidates(document: Document, context: FieldRuleContext): List<FieldCandidate<T>> {
        val text = document.text
        val matches = patternsByValue.flatMap { (value, patterns) ->
            patterns.flatMap { pattern -> pattern.findAll(text).map { value to it.range } }
        }
        return matches
            .filterNot { (_, range) ->
                matches.any { (_, other) -> other != range && other.first <= range.first && range.last <= other.last }
            }
            .sortedBy { (_, range) -> range.first }
            .map { (value, _) -> FieldCandidate(value, score) }
    }
}
