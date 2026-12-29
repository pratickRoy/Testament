package com.tbd.testament.recognition

import com.tbd.testament.pipeline.PipelineRunner
import com.tbd.testament.pipeline.StepRecord
import com.tbd.testament.recognition.assets.AssetCandidate
import com.tbd.testament.recognition.assets.AssetDefinition
import com.tbd.testament.recognition.assets.AssetField
import com.tbd.testament.recognition.assets.FieldRule
import com.tbd.testament.recognition.assets.FoundValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pipeline's one functional test: a raw file goes in, the selected assets come out, through every real step.
 * Only OCR is stubbed, returning each case's lines. Each case is a fixture; an edge case is a new fixture, not a new
 * test. A failing case prints the run's history, so it shows which step went wrong.
 */
class RecognitionPipelineFunctionalTest {

    private class PipelineCase(val name: String, val lines: List<String>, val expectedAssets: List<ExpectedAsset>)

    /** A selected asset and each field's candidate values, strongest first. */
    private data class ExpectedAsset(val assetName: String, val candidateValuesByField: Map<String, List<Any>>)

    private val cases = listOf(
        PipelineCase(
            "a library card is selected, and a membership card missing its number isn't",
            listOf("City Library", "Name: Asha Rao", "Card No: 1234567"),
            listOf(ExpectedAsset("LibraryCard", mapOf("holderName" to listOf("Asha Rao"), "cardNumber" to listOf("1234567")))),
        ),
        PipelineCase(
            "an asset missing a field isn't selected",
            listOf("City Library", "Name: Asha Rao"),
            emptyList(),
        ),
        PipelineCase(
            "a value failing its field's check is dropped",
            listOf("Name: Asha Rao", "Card No: 12"),
            emptyList(),
        ),
        PipelineCase(
            "the same value found by two rules is one candidate",
            listOf("Name: Asha Rao", "Card holder: Asha Rao", "Card No: 1234567"),
            listOf(ExpectedAsset("LibraryCard", mapOf("holderName" to listOf("Asha Rao"), "cardNumber" to listOf("1234567")))),
        ),
        PipelineCase(
            "different values are ranked strongest first",
            listOf("Card holder: Ravi Kumar", "Name: Asha Rao", "Card No: 1234567"),
            listOf(ExpectedAsset("LibraryCard", mapOf("holderName" to listOf("Asha Rao", "Ravi Kumar"), "cardNumber" to listOf("1234567")))),
        ),
        PipelineCase(
            "of two valid assets, only the higher scoring is selected",
            listOf("Name: Asha Rao", "Card No: 1234567", "Member No: 7654321"),
            listOf(ExpectedAsset("LibraryCard", mapOf("holderName" to listOf("Asha Rao"), "cardNumber" to listOf("1234567")))),
        ),
        PipelineCase(
            "assets tied at the top score are all selected",
            listOf("Name: Asha Rao", "Card No: 1234567", "Membership No: 7654321"),
            listOf(
                ExpectedAsset("LibraryCard", mapOf("holderName" to listOf("Asha Rao"), "cardNumber" to listOf("1234567"))),
                ExpectedAsset("MembershipCard", mapOf("holderName" to listOf("Asha Rao"), "memberNumber" to listOf("7654321"))),
            ),
        ),
        PipelineCase("an empty document selects nothing", emptyList(), emptyList()),
    )

    @Test
    fun everyCaseSelectsItsExpectedAssets() {
        val failures = cases.mapNotNull { case -> failureOf(case) }

        assertTrue("${failures.size} of ${cases.size} cases failed\n\n" + failures.joinToString("\n\n"), failures.isEmpty())
    }

    private fun failureOf(case: PipelineCase): String? {
        val recognizer = PositionedTextLineRecognizer { rawFile -> positionedTextLinesOf(rawFile.name, case.lines) }
        val execution = runBlocking { PipelineRunner().run(recognitionPipeline(recognizer, listOf(LibraryCard, MembershipCard)), RawFile(case.name, "fixture")) }
        val selectedAssets = if (execution.isSuccessful) execution.output.map(::expectedAssetOf) else null
        if (selectedAssets == case.expectedAssets) return null
        return "${case.name}\n  expected ${case.expectedAssets}\n  selected ${selectedAssets ?: "nothing: ${execution.failure}"}\n" +
            describe(execution.history, indent = "  ")
    }

    private fun expectedAssetOf(candidate: AssetCandidate) =
        ExpectedAsset(candidate.asset.name, candidate.asset.fields.associate { field -> field.path to candidate.candidatesOf(field).map { it.value } })

    /** Each line on its own row down the page, as OCR would return a simple document. */
    private fun positionedTextLinesOf(documentName: String, lines: List<String>) = PositionedTextLines(
        documentName,
        listOf(PositionedTextPage(800, 1200, lines.mapIndexed { index, text -> PositionedTextLine(text, TextBounds(40, 40 + index * 30, 760, 60 + index * 30)) })),
    )

    /** The run's history as an indented tree: each step's status, output and logs. */
    private fun describe(record: StepRecord, indent: String): String {
        val details = listOfNotNull(record.status.name, record.output?.let { "output $it" }, record.error?.let { "error $it" }) + record.logs.map { "log: $it" }
        return "$indent${record.name}: ${details.joinToString("; ")}" + record.children.joinToString("") { "\n" + describe(it, "$indent  ") }
    }

    /** A test rule: the value after "<label>:" on any line. */
    private class LabelledValueRule(private val label: String, private val score: Double) : FieldRule<String> {
        override val name = "$label label"

        override fun find(buildingBlocks: GenericBuildingBlocks) =
            buildingBlocks.positionedTextLines.pages.flatMap { it.lines }.mapNotNull { line ->
                Regex("""^$label:\s*(.+)$""").find(line.text)?.let { FoundValue(it.groupValues[1].trim(), score, name) }
            }
    }

    private object LibraryCard : AssetDefinition("LibraryCard") {
        val holderName = AssetField("holderName", "HolderNames", listOf(LabelledValueRule("Name", 0.9), LabelledValueRule("Card holder", 0.7)))
        val cardNumber = AssetField("cardNumber", "CardNumbers", listOf(LabelledValueRule("Card No", 0.8)), isValid = { it.length >= 5 })
        override val fields = listOf(holderName, cardNumber)
    }

    private object MembershipCard : AssetDefinition("MembershipCard") {
        val holderName = AssetField("holderName", "HolderNames", listOf(LabelledValueRule("Name", 0.9)))
        val memberNumber = AssetField("memberNumber", "MemberNumbers", listOf(LabelledValueRule("Member No", 0.6), LabelledValueRule("Membership No", 0.8)))
        override val fields = listOf(holderName, memberNumber)
    }
}
