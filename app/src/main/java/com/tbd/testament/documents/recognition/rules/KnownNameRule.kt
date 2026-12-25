package com.tbd.testament.documents.recognition.rules

import com.tbd.testament.documents.Document
import com.tbd.testament.documents.recognition.FieldCandidate
import com.tbd.testament.documents.recognition.FieldRule
import com.tbd.testament.documents.recognition.RuleMatch

/**
 * Known names, each with aliases, found in the text earliest first. A name inside a longer match isn't a
 * separate mention, e.g. "Bank of India" inside "State Bank of India". [name] marks the candidates it finds.
 */
class KnownNameRule<T : Any>(
    aliasesByValue: Map<T, List<String>>,
    private val score: Double,
    private val name: String,
) : FieldRule<T> {

    private val patternsByValue = aliasesByValue.mapValues { (_, aliases) ->
        aliases.map { alias ->
            val words = alias.split(' ').joinToString("""\s+""") { Regex.escape(it) }
            Regex("""(?<![A-Za-z])$words(?![A-Za-z])""", RegexOption.IGNORE_CASE)
        }
    }

    override fun findCandidates(document: Document): List<FieldCandidate<T>> {
        val text = document.text
        val matches = patternsByValue.flatMap { (value, patterns) ->
            patterns.flatMap { pattern -> pattern.findAll(text).map { value to it.range } }
        }
        return matches
            .filterNot { (_, range) ->
                matches.any { (_, other) -> other != range && other.first <= range.first && range.last <= other.last }
            }
            .sortedBy { (_, range) -> range.first }
            .map { (value, _) -> FieldCandidate(value, score, listOf(RuleMatch(name, score))) }
    }
}
