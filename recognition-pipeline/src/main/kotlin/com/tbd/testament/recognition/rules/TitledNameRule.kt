package com.tbd.testament.recognition.rules

import com.tbd.testament.recognition.GenericBuildingBlocks
import com.tbd.testament.recognition.PositionedTextLine
import com.tbd.testament.recognition.estateitems.FieldRule
import com.tbd.testament.recognition.estateitems.FoundValue

// Titles as a word of their own, with or without a full stop
private val TITLES = setOf("MR", "MRS", "MS", "MISS")

/**
 * A person's name right after their title, without the title: the rest of a line that starts with one, e.g.
 * "Mr. Asha Rao" on IDFC statements, or the next line on the same row when the title stands alone, e.g. "MR" beside
 * "ASHA RAO" on HDFC statements. Reads the positioned lines, since two-column layouts run a name into the next
 * column's text in reading order. A title glued inside other text, as in a transaction's "UPI-MRRAVI...", isn't one.
 */
internal class TitledNameRule(private val score: Double) : FieldRule<String> {
    override val name = "titled name"

    override fun find(buildingBlocks: GenericBuildingBlocks): List<FoundValue<String>> =
        buildingBlocks.positionedTextLines.pages.flatMap { page ->
            page.lines.mapNotNull { line -> nameAfterTitle(line, page.lines) }
        }.map { FoundValue(it, score, name) }

    private fun nameAfterTitle(line: PositionedTextLine, pageLines: List<PositionedTextLine>): String? {
        val words = line.text.trim().split(Regex("""\s+"""))
        if (words.first().trimEnd('.').uppercase() !in TITLES) return null
        val restOfLine = words.drop(1).joinToString(" ")
        if (restOfLine.isNotEmpty()) return restOfLine
        return pageLines
            .filter { it.bounds.left > line.bounds.right && line.bounds.sharesRowWith(it.bounds) }
            .minByOrNull { it.bounds.left }
            ?.text
            ?.trim()
    }
}
