package com.tbd.testament.recognition

import com.tbd.testament.pipeline.Step
import com.tbd.testament.pipeline.StepContext

/**
 * Structure found in positioned text lines that means the same on any document, for every estate item's rules to read.
 * For now only the lines themselves; regions, tables, label-value pairs and typed values come next.
 */
internal data class GenericBuildingBlocks(val positionedTextLines: PositionedTextLines)

/** Step 2: identifies the generic building blocks. Passes the lines through until the first block arrives. */
internal class GenericBuildingBlockIdentifier : Step<PositionedTextLines, GenericBuildingBlocks> {
    override val name = "IdentifyGenericBuildingBlocks"

    override suspend fun run(input: PositionedTextLines, context: StepContext) = GenericBuildingBlocks(input)
}
