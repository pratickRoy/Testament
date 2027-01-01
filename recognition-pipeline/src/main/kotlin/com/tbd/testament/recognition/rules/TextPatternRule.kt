package com.tbd.testament.recognition.rules

import com.tbd.testament.recognition.GenericBuildingBlocks
import com.tbd.testament.recognition.estateitems.FieldRule
import com.tbd.testament.recognition.estateitems.FoundValue

/**
 * Every match of a pattern in the text in reading order, converted to a value; null skips a match. [name] says what
 * the pattern looks for, e.g. "IFSC code", and marks the values it finds.
 */
internal class TextPatternRule<T : Any>(
    private val pattern: Regex,
    private val score: Double,
    override val name: String,
    private val convert: (MatchResult) -> T?,
) : FieldRule<T> {

    override fun find(buildingBlocks: GenericBuildingBlocks): List<FoundValue<T>> =
        pattern.findAll(buildingBlocks.textInReadingOrder).mapNotNull { convert(it) }.map { FoundValue(it, score, name) }.toList()
}
