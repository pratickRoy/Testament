package com.tbd.testament.recognition.tables

import com.tbd.testament.pipeline.Step
import com.tbd.testament.pipeline.StepContext
import com.tbd.testament.recognition.PositionedTextLine
import com.tbd.testament.recognition.PositionedTextLines
import kotlin.math.abs

/*
 * The steps that find tables, one per edge case, in the order IdentifyTables runs them. Each takes the layout so far
 * and returns it refined; adding, changing or removing an edge case touches only its own step.
 */

/** Groups each page's lines into rows: lines whose middles are within half a line height sit side by side. */
internal class LineRowGrouper : Step<PositionedTextLines, TableLayout> {
    override val name = "GroupLinesIntoRows"

    override suspend fun run(input: PositionedTextLines, context: StepContext) = TableLayout(
        input,
        rowsByPage = input.pages.mapIndexed { index, page -> rowsOf(page = index + 1, page.lines) },
        drafts = emptyList(),
    )

    private fun rowsOf(page: Int, lines: List<PositionedTextLine>): List<LayoutRow> {
        val rows = mutableListOf<MutableList<PositionedTextLine>>()
        for (line in lines.sortedBy { it.bounds.centerY }) {
            val row = rows.lastOrNull()
            if (row != null && row.first().bounds.sharesRowWith(line.bounds)) {
                row.add(line)
            } else {
                rows.add(mutableListOf(line))
            }
        }
        return rows.map { row -> LayoutRow(page, row.sortedBy { it.bounds.left }) }
    }
}

/** Starts a table at every row of three or more pieces of text side by side, e.g. "Opening Balance | … | Closing Balance". */
internal class HeaderRowFinder : Step<TableLayout, TableLayout> {
    override val name = "FindHeaderRows"

    override suspend fun run(input: TableLayout, context: StepContext): TableLayout {
        val drafts = input.rowsByPage.flatten()
            .filter { row -> row.lines.size >= 3 && row.lines.all { it.isTextLike() } }
            .map { row ->
                TableDraft(
                    pages = listOf(row.page),
                    headerRow = row,
                    headers = row.lines.map { HeaderCell(it.text, it.bounds.left, it.bounds.right) },
                )
            }
        context.log("found ${drafts.size} header row(s)")
        return input.copy(drafts = drafts)
    }
}

/**
 * Joins the lines of a header written over two or three lines, e.g. "Transaction" above "Date": a row of text right
 * above or below the header row joins it, each line into the header it sits over, or as a new header where it sits
 * over none.
 */
internal class SplitHeaderJoiner : Step<TableLayout, TableLayout> {
    override val name = "JoinHeadersSplitOverTwoLines"

    override suspend fun run(input: TableLayout, context: StepContext): TableLayout {
        val headerRows = input.drafts.map { it.headerRow }.toSet()
        val drafts = input.drafts.map { draft ->
            val pageRows = input.rowsByPage[draft.headerRow.page - 1]
            val index = pageRows.indexOf(draft.headerRow)
            val above = pageRows.getOrNull(index - 1)?.takeIf { isPartOfHeader(it, draft.headerRow, headerRows) }
            val below = pageRows.getOrNull(index + 1)?.takeIf { isPartOfHeader(it, draft.headerRow, headerRows) }
            if (above == null && below == null) return@map draft
            var headers = draft.headers
            above?.lines?.forEach { headers = join(headers, it, before = true) }
            below?.lines?.forEach { headers = join(headers, it, before = false) }
            context.log("joined a header's other lines: ${headers.joinToString(" | ") { it.text }}")
            draft.copy(headers = headers.sortedBy { it.left }, consumedRows = listOfNotNull(above, below))
        }
        return input.copy(drafts = drafts)
    }

    private fun isPartOfHeader(row: LayoutRow, headerRow: LayoutRow, headerRows: Set<LayoutRow>) =
        row !in headerRows &&
            abs(row.centerY - headerRow.centerY) <= headerRow.height * 3 / 2 &&
            row.lines.all { it.isTextLike() }

    private fun join(headers: List<HeaderCell>, line: PositionedTextLine, before: Boolean): List<HeaderCell> {
        val over = headers.firstOrNull { overlaps(it.left, it.right, line.bounds.left, line.bounds.right) }
            ?: return headers + HeaderCell(line.text, line.bounds.left, line.bounds.right)
        val joined = HeaderCell(
            text = if (before) "${line.text} ${over.text}" else "${over.text} ${line.text}",
            left = minOf(over.left, line.bounds.left),
            right = maxOf(over.right, line.bounds.right),
        )
        return headers.map { if (it === over) joined else it }
    }
}

/**
 * Ends each table where the rows stop: at a gap of more than twice the header's height, or at another table's header.
 * A header with no rows under it isn't a table.
 */
internal class TableEnder : Step<TableLayout, TableLayout> {
    override val name = "EndTablesAtAGap"

    override suspend fun run(input: TableLayout, context: StepContext): TableLayout {
        val headerRows = input.drafts.map { it.headerRow }.toSet()
        val consumedRows = input.drafts.flatMap { it.consumedRows }.toSet()
        val drafts = input.drafts
            .filter { it.headerRow !in consumedRows }
            .map { draft ->
                val pageRows = input.rowsByPage[draft.headerRow.page - 1]
                draft.copy(bodyRows = bodyRowsOf(draft, pageRows, headerRows))
            }
            .filter { it.bodyRows.isNotEmpty() }
        context.log("kept ${drafts.size} table(s) with rows under their header")
        return input.copy(drafts = drafts)
    }

    private fun bodyRowsOf(draft: TableDraft, pageRows: List<LayoutRow>, headerRows: Set<LayoutRow>): List<LayoutRow> {
        val otherHeaderRows = headerRows - draft.headerRow
        val ownRows = listOf(draft.headerRow) + draft.consumedRows
        var previousBottom = ownRows.maxOf { it.bottom }
        val bodyRows = mutableListOf<LayoutRow>()
        for (row in pageRows.drop(ownRows.maxOf { pageRows.indexOf(it) } + 1)) {
            if (row in otherHeaderRows || row.top - previousBottom > draft.headerRow.height * 2) break
            bodyRows += row
            previousBottom = row.bottom
        }
        return bodyRows
    }
}

/**
 * Joins a cell's text that wraps onto the next line, e.g. a long narration: a row that starts noticeably further right
 * than the table's rows do continues the row above it.
 */
internal class ContinuationLineJoiner : Step<TableLayout, TableLayout> {
    override val name = "JoinContinuationLinesIntoTheirRow"

    override suspend fun run(input: TableLayout, context: StepContext): TableLayout {
        val drafts = input.drafts.map { draft ->
            val rowsStartAt = draft.bodyRows.first().left
            val indent = draft.headerRow.height * 2
            val joined = draft.bodyRows.fold(emptyList<LayoutRow>()) { rows, row ->
                val previous = rows.lastOrNull()
                if (previous != null && row.left > rowsStartAt + indent) {
                    rows.dropLast(1) + LayoutRow(row.page, previous.lines + row.lines)
                } else {
                    rows + row
                }
            }
            val continuationCount = draft.bodyRows.size - joined.size
            if (continuationCount > 0) context.log("joined $continuationCount continuation line(s)")
            draft.copy(bodyRows = joined)
        }
        return input.copy(drafts = drafts)
    }
}

/**
 * Splits a header OCR read as one piece over two columns, e.g. "Value Dt Withdrawal Amt.": when the values under it
 * fall into two tight groups apart from each other, its words are split between them.
 */
internal class MergedHeaderCellSplitter : Step<TableLayout, TableLayout> {
    override val name = "SplitHeaderCellsMergedByOcr"

    override suspend fun run(input: TableLayout, context: StepContext): TableLayout {
        val drafts = input.drafts.map { draft ->
            val bodyLines = draft.bodyRows.flatMap { it.lines }
            val headers = draft.headers.flatMap { header ->
                val centers = bodyLines
                    .filter { nearestHeader(draft.headers, it) === header }
                    .map { it.bounds.centerX }
                    .sorted()
                val split = splitByValues(header, centers) ?: return@flatMap listOf(header)
                context.log("split \"${header.text}\" into ${split.joinToString(" | ") { it.text }}")
                split
            }
            draft.copy(headers = headers)
        }
        return input.copy(drafts = drafts)
    }

    private fun splitByValues(header: HeaderCell, centers: List<Int>): List<HeaderCell>? {
        val words = header.text.split(" ").filter { it.isNotBlank() }
        if (words.size < 2 || centers.size < 2) return null
        val gapIndex = (1 until centers.size).maxBy { centers[it] - centers[it - 1] }
        val (leftGroup, rightGroup) = centers.take(gapIndex) to centers.drop(gapIndex)
        val gap = rightGroup.first() - leftGroup.last()
        val tight = maxOf(leftGroup.last() - leftGroup.first(), rightGroup.last() - rightGroup.first()) <= gap / 2
        if (gap <= (header.right - header.left) / 3 || !tight) return null
        val splitAt = (leftGroup.last() + rightGroup.first()) / 2
        val widthPerCharacter = (header.right - header.left).toDouble() / header.text.length
        var characters = 0
        val wordCenters = words.map { word ->
            val center = header.left + ((characters + word.length / 2.0) * widthPerCharacter).toInt()
            characters += word.length + 1
            word to center
        }
        val leftWords = wordCenters.filter { it.second < splitAt }.map { it.first }
        val rightWords = wordCenters.filter { it.second >= splitAt }.map { it.first }
        if (leftWords.isEmpty() || rightWords.isEmpty()) return null
        val boundary = header.left + ((leftWords.joinToString(" ").length + 0.5) * widthPerCharacter).toInt()
        return listOf(
            HeaderCell(leftWords.joinToString(" "), header.left, boundary),
            HeaderCell(rightWords.joinToString(" "), boundary, header.right),
        )
    }
}

/**
 * Places every value under the header whose middle is nearest its own, since values often sit offset from their header,
 * e.g. right-aligned amounts under a wider label. A header with nothing under it in a row leaves that cell empty, e.g.
 * a summary printing no value for one of its columns; several pieces under one header join, left to right.
 */
internal class ValuePlacer : Step<TableLayout, TableLayout> {
    override val name = "PlaceValuesUnderNearestHeader"

    override suspend fun run(input: TableLayout, context: StepContext): TableLayout {
        val drafts = input.drafts.map { draft ->
            val cells = draft.bodyRows.map { row ->
                draft.headers.map { header ->
                    row.lines.filter { nearestHeader(draft.headers, it) === header }
                        .sortedBy { it.bounds.left }
                        .joinToString(" ") { it.text.trim() }
                        .ifEmpty { null }
                }
            }
            draft.copy(cells = cells)
        }
        return input.copy(drafts = drafts)
    }
}

/**
 * Joins a table carried onto the next page, e.g. a long list of transactions: the last table on a page continues into
 * the first table on the next page with the same headers.
 */
internal class ContinuedTableJoiner : Step<TableLayout, TableLayout> {
    override val name = "JoinTablesContinuedOnTheNextPage"

    override suspend fun run(input: TableLayout, context: StepContext): TableLayout {
        val drafts = input.drafts.sortedWith(compareBy({ it.pages.first() }, { it.headerRow.top })).toMutableList()
        var joinedAny = true
        while (joinedAny) {
            joinedAny = false
            for (earlier in drafts.toList()) {
                val lastPage = earlier.pages.last()
                if (!isLastTableOn(lastPage, earlier, drafts)) continue
                val continuation = drafts.firstOrNull {
                    it.pages.first() == lastPage + 1 && normalized(it.headers) == normalized(earlier.headers)
                } ?: continue
                drafts[drafts.indexOf(earlier)] = earlier.copy(
                    pages = earlier.pages + continuation.pages,
                    bodyRows = earlier.bodyRows + continuation.bodyRows,
                    cells = earlier.cells + continuation.cells,
                )
                drafts.remove(continuation)
                context.log("joined \"${earlier.headers.first().text}\" table on page $lastPage with its continuation")
                joinedAny = true
                break
            }
        }
        return input.copy(drafts = drafts)
    }
}

/** Whether no table starts below [table] on [page]; a table continued onto [page] sits at its top. */
private fun isLastTableOn(page: Int, table: TableDraft, tables: List<TableDraft>): Boolean {
    val positionOnPage = if (table.pages.first() == page) table.headerRow.top else -1
    return tables.none { it !== table && it.pages.first() == page && it.headerRow.top > positionOnPage }
}

/** Marks a table printed on several pages, e.g. a summary at the top of each page, with every page it's on. */
internal class RepeatedTableMarker : Step<TableLayout, TableLayout> {
    override val name = "MarkTablesRepeatedOnEveryPage"

    override suspend fun run(input: TableLayout, context: StepContext): TableLayout {
        val tablesByHeaders = input.drafts.groupBy { normalized(it.headers) }
        val drafts = input.drafts.map { draft ->
            // A table continued onto the next page spans pages but isn't repeated; only separate copies are
            val copies = tablesByHeaders.getValue(normalized(draft.headers))
            if (copies.size < 2) return@map draft
            draft.copy(repeatedOnPages = copies.flatMap { it.pages }.distinct().sorted())
        }
        drafts.filter { it.repeatedOnPages.isNotEmpty() }.distinctBy { normalized(it.headers) }.forEach {
            context.log("\"${it.headers.first().text}\" table is printed on pages ${it.repeatedOnPages.joinToString()}")
        }
        return input.copy(drafts = drafts)
    }
}

private fun nearestHeader(headers: List<HeaderCell>, line: PositionedTextLine) =
    headers.minBy { abs(it.centerX - line.bounds.centerX) }

private fun normalized(headers: List<HeaderCell>) =
    headers.joinToString("|") { it.text.lowercase().replace(Regex("""\s+"""), " ").trim() }
