package com.tbd.testament.documents

/** One way of finding a field's value. A new approach, such as a layout rule, is a new implementation. */
fun interface FieldRule<T : Any> {
    fun findCandidates(document: Document): List<FieldCandidate<T>>
}

// Where a candidate was found can be added here when the picker UI needs it, without changing rules
data class FieldCandidate<T : Any>(val value: T)

/** Every match of a pattern in the document's reading-order text, converted to a value; null skips a match. */
class TextPatternRule<T : Any>(
    private val pattern: Regex,
    private val convert: (MatchResult) -> T?,
) : FieldRule<T> {

    override fun findCandidates(document: Document): List<FieldCandidate<T>> =
        pattern.findAll(document.text).mapNotNull { convert(it) }.map { FieldCandidate(it) }.toList()
}

/**
 * Known names, each with aliases, found in the text earliest first. A name inside a longer match isn't a
 * separate mention, e.g. "Bank of India" inside "State Bank of India".
 */
class KnownNameRule<T : Any>(aliasesByValue: Map<T, List<String>>) : FieldRule<T> {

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
            .map { (value, _) -> FieldCandidate(value) }
    }
}
