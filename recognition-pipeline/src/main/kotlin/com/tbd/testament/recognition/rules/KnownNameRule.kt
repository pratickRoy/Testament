package com.tbd.testament.recognition.rules

import com.tbd.testament.recognition.GenericBuildingBlocks
import com.tbd.testament.recognition.estateitems.FieldRule
import com.tbd.testament.recognition.estateitems.FoundValue

/**
 * Known names, each with aliases, found in the text in reading order, earliest first. A name inside a longer match
 * isn't a separate mention, e.g. "Bank of India" inside "State Bank of India". [name] marks the values it finds.
 */
internal class KnownNameRule<T : Any>(
    aliasesByValue: Map<T, List<String>>,
    private val score: Double,
    override val name: String,
) : FieldRule<T> {

    private val patternsByValue = aliasesByValue.mapValues { (_, aliases) ->
        aliases.map { alias ->
            val words = alias.split(' ').joinToString("""\s+""") { Regex.escape(it) }
            Regex("""(?<![A-Za-z])$words(?![A-Za-z])""", RegexOption.IGNORE_CASE)
        }
    }

    override fun find(buildingBlocks: GenericBuildingBlocks): List<FoundValue<T>> {
        val text = buildingBlocks.textInReadingOrder
        val matches = patternsByValue.flatMap { (value, patterns) ->
            patterns.flatMap { pattern -> pattern.findAll(text).map { value to it.range } }
        }
        return matches
            .filterNot { (_, range) ->
                matches.any { (_, other) -> other != range && other.first <= range.first && range.last <= other.last }
            }
            .sortedBy { (_, range) -> range.first }
            .map { (value, _) -> FoundValue(value, score, name) }
    }
}
