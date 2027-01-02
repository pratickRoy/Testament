package com.tbd.testament.recognition.tables

import com.tbd.testament.recognition.PositionedTextLine
import com.tbd.testament.recognition.PositionedTextLines

/**
 * The work in progress of finding tables, passed from one IdentifyTables step to the next: the document's lines grouped
 * into rows, and the tables found so far, each step refining them for one edge case.
 */
internal data class TableLayout(
    val positionedTextLines: PositionedTextLines,
    val rowsByPage: List<List<LayoutRow>>,
    val drafts: List<TableDraft>,
)

/** Lines side by side on one page, left to right. */
internal data class LayoutRow(val page: Int, val lines: List<PositionedTextLine>) {
    val top get() = lines.minOf { it.bounds.top }
    val bottom get() = lines.maxOf { it.bounds.bottom }
    val height get() = bottom - top
    val centerY get() = (top + bottom) / 2
    val left get() = lines.minOf { it.bounds.left }
}

/** A header and where it sits across the page. */
internal data class HeaderCell(val text: String, val left: Int, val right: Int) {
    val centerX get() = (left + right) / 2
}

/**
 * A table being found: its header row, the rows under it and, once placed, its cells.
 *
 * @property consumedRows rows beside the header that turned out to be part of it, e.g. a header's second line
 */
internal data class TableDraft(
    val pages: List<Int>,
    val headerRow: LayoutRow,
    val headers: List<HeaderCell>,
    val consumedRows: List<LayoutRow> = emptyList(),
    val bodyRows: List<LayoutRow> = emptyList(),
    val cells: List<List<String?>> = emptyList(),
    val repeatedOnPages: List<Int> = emptyList(),
)

/** Text rather than an amount, date or number: at least two letters, and at most half as many digits as letters. */
internal fun PositionedTextLine.isTextLike(): Boolean {
    val letters = text.count(Char::isLetter)
    return letters >= 2 && text.count(Char::isDigit) * 2 <= letters
}

/** Whether two spans across the page overlap. */
internal fun overlaps(left: Int, right: Int, otherLeft: Int, otherRight: Int) = left < otherRight && otherLeft < right
