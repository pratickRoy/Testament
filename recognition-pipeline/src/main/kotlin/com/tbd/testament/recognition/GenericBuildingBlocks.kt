package com.tbd.testament.recognition

import com.tbd.testament.pipeline.Step
import com.tbd.testament.pipeline.StepContext
import kotlin.math.abs

/**
 * Structure found in positioned text lines that means the same on any document, for every estate item's rules to read.
 * Regions, tables, label-value pairs and typed values come next.
 *
 * @property textInReadingOrder every page's text, each row's lines left to right and pages separated by a blank line
 */
internal data class GenericBuildingBlocks(val positionedTextLines: PositionedTextLines, val textInReadingOrder: String)

/** Step 2: identifies the generic building blocks in the lines. */
internal class GenericBuildingBlockIdentifier : Step<PositionedTextLines, GenericBuildingBlocks> {
    override val name = "IdentifyGenericBuildingBlocks"

    override suspend fun run(input: PositionedTextLines, context: StepContext) =
        GenericBuildingBlocks(input, textInReadingOrder = input.pages.joinToString("\n\n") { page -> textInReadingOrderOf(page) })

    /** OCR returns a table's columns one after another, so lines are regrouped into rows to put each row back on one line. */
    private fun textInReadingOrderOf(page: PositionedTextPage) =
        rowsOf(page.lines).joinToString("\n") { row -> row.joinToString(" ") { it.text } }

    private fun rowsOf(lines: List<PositionedTextLine>): List<List<PositionedTextLine>> {
        val rows = mutableListOf<MutableList<PositionedTextLine>>()
        for (line in lines.sortedBy { it.bounds.centerY }) {
            val row = rows.lastOrNull()
            // Same row when the line's middle is within half a line height of the row's first line
            if (row != null && abs(line.bounds.centerY - row.first().bounds.centerY) <= row.first().bounds.height / 2) {
                row.add(line)
            } else {
                rows.add(mutableListOf(line))
            }
        }
        return rows.map { row -> row.sortedBy { it.bounds.left } }
    }
}
