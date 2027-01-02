package com.tbd.testament.recognition

import com.tbd.testament.pipeline.PipelineNode
import com.tbd.testament.pipeline.Step
import com.tbd.testament.pipeline.StepContext
import com.tbd.testament.pipeline.sequence
import com.tbd.testament.pipeline.task
import com.tbd.testament.pipeline.then
import com.tbd.testament.recognition.tables.ContinuationLineJoiner
import com.tbd.testament.recognition.tables.ContinuedTableJoiner
import com.tbd.testament.recognition.tables.HeaderRowFinder
import com.tbd.testament.recognition.tables.LineRowGrouper
import com.tbd.testament.recognition.tables.MergedHeaderCellSplitter
import com.tbd.testament.recognition.tables.RepeatedTableMarker
import com.tbd.testament.recognition.tables.SplitHeaderJoiner
import com.tbd.testament.recognition.tables.Table
import com.tbd.testament.recognition.tables.TableEnder
import com.tbd.testament.recognition.tables.TableLayout
import com.tbd.testament.recognition.tables.ValuePlacer

/**
 * Structure found in positioned text lines that means the same on any document, for every estate item's rules to read.
 *
 * @property textInReadingOrder every page's text, each row's lines left to right and pages separated by a blank line
 * @property tables every column table, e.g. a balance summary or a list of transactions
 */
internal data class GenericBuildingBlocks(
    val positionedTextLines: PositionedTextLines,
    val textInReadingOrder: String,
    val tables: List<Table>,
)

/**
 * Step 2: identifies the generic building blocks. Tables are found by IdentifyTables, one step per edge case, each
 * refining the tables found so far.
 */
internal fun identifyGenericBuildingBlocks(): PipelineNode<PositionedTextLines, GenericBuildingBlocks> = sequence(
    "IdentifyGenericBuildingBlocks",
    task(LineRowGrouper()) then
        sequence(
            "IdentifyTables",
            task(HeaderRowFinder()) then
                task(SplitHeaderJoiner()) then
                task(TableEnder()) then
                task(ContinuationLineJoiner()) then
                task(MergedHeaderCellSplitter()) then
                task(ValuePlacer()) then
                task(ContinuedTableJoiner()) then
                task(RepeatedTableMarker()),
        ) then
        task(GenericBuildingBlocksAssembler()),
)

/** Puts the building blocks together: the text in reading order from the rows, and the tables found. */
internal class GenericBuildingBlocksAssembler : Step<TableLayout, GenericBuildingBlocks> {
    override val name = "AssembleGenericBuildingBlocks"

    override suspend fun run(input: TableLayout, context: StepContext) = GenericBuildingBlocks(
        input.positionedTextLines,
        // OCR returns a table's columns one after another, so each row's lines go back on one line
        textInReadingOrder = input.rowsByPage.joinToString("\n\n") { rows ->
            rows.joinToString("\n") { row -> row.lines.joinToString(" ") { it.text } }
        },
        tables = input.drafts.map { draft ->
            Table(draft.pages, draft.headers.map { it.text }, draft.cells, draft.repeatedOnPages)
        },
    )
}
