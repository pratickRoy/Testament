package com.tbd.testament.recognition

import com.tbd.testament.pipeline.Step
import com.tbd.testament.pipeline.StepContext
import kotlin.math.abs

/** A file the user gave: its name, and where the recognizer can open it, e.g. a content URI. */
internal data class RawFile(val name: String, val location: String)

/** A document's text as OCR read it, page by page, keeping where every line sits. */
internal data class PositionedTextLines(val documentName: String, val pages: List<PositionedTextPage>)

/** One page or image, with line positions in its own pixel coordinates. */
internal data class PositionedTextPage(val width: Int, val height: Int, val lines: List<PositionedTextLine>)

internal data class PositionedTextLine(val text: String, val bounds: TextBounds)

internal data class TextBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height get() = bottom - top
    val centerY get() = (top + bottom) / 2
    val centerX get() = (left + right) / 2

    /** Whether [other] sits on the same row: its middle is within half this line's height of this line's middle. */
    fun sharesRowWith(other: TextBounds) = abs(other.centerY - centerY) <= height / 2
}

/** Reads a raw file's text with positions. The app's runs on-device OCR; tests stub it with fixed lines. */
internal fun interface PositionedTextLineRecognizer {
    suspend fun recognize(rawFile: RawFile): PositionedTextLines
}

/** Step 1: turns the raw file into positioned text lines, the only thing later steps read. */
internal class RawFileToPositionedTextLinesConverter(
    private val recognizer: PositionedTextLineRecognizer,
) : Step<RawFile, PositionedTextLines> {
    override val name = "ConvertRawFileIntoPositionedTextLines"

    override suspend fun run(input: RawFile, context: StepContext): PositionedTextLines {
        val positionedTextLines = recognizer.recognize(input)
        val pageCount = positionedTextLines.pages.size
        val lineCount = positionedTextLines.pages.sumOf { it.lines.size }
        context.log("read $pageCount page(s), $lineCount line(s)")
        return positionedTextLines
    }
}
