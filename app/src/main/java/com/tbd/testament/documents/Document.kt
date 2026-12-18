package com.tbd.testament.documents

import kotlin.math.abs

/** A PDF or image read into lines of text, keeping where each line sits so rules can use layout, not just wording. */
data class Document(val name: String, val pages: List<DocumentPage>) {

    /** Every page's text in reading order, pages separated by a blank line. Built once, since every text rule reads it. */
    val text: String by lazy { pages.joinToString("\n\n") { it.text } }
}

/** One page or image, with line positions in its own pixel coordinates. */
data class DocumentPage(val width: Int, val height: Int, val lines: List<DocumentLine>) {

    /**
     * Lines regrouped into rows by vertical position, each row left to right. OCR returns table columns
     * one after another, so this puts a table row's cells back on one line.
     */
    val text: String
        get() = rowsInReadingOrder().joinToString("\n") { row -> row.joinToString(" ") { it.text } }

    fun rowsInReadingOrder(): List<List<DocumentLine>> {
        val rows = mutableListOf<MutableList<DocumentLine>>()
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

data class DocumentLine(val text: String, val bounds: DocumentBounds)

/** A plain rectangle instead of android.graphics.Rect, so layout rules can be unit tested on the JVM. */
data class DocumentBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height: Int get() = bottom - top
    val centerY: Int get() = (top + bottom) / 2
}
