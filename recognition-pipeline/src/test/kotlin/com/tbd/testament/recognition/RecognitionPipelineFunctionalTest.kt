package com.tbd.testament.recognition

import com.tbd.testament.pipeline.PipelineRunner
import com.tbd.testament.pipeline.StepRecord
import com.tbd.testament.recognition.estateitems.EstateItemCandidate
import com.tbd.testament.recognition.estateitems.EstateItemDefinition
import com.tbd.testament.recognition.estateitems.EstateItemField
import com.tbd.testament.recognition.estateitems.EstateItemValidityRule
import com.tbd.testament.recognition.estateitems.EveryFieldHasACandidate
import com.tbd.testament.recognition.estateitems.FieldRule
import com.tbd.testament.recognition.estateitems.FoundValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pipeline's one functional test: a raw file goes in, the selected estate items come out, through every real step.
 * Only OCR is stubbed, returning each case's lines. Each case is a fixture; an edge case is a new fixture, not a new
 * test. A failing case prints the run's history, so it shows which step went wrong.
 */
class RecognitionPipelineFunctionalTest {

    /** A document's lines and the estate items it should select; [validityRule] picks the pipeline's rule. */
    private class PipelineCase(
        val name: String,
        val lines: List<String>,
        val expectedEstateItems: List<ExpectedEstateItem>,
        val validityRule: EstateItemValidityRule = EveryFieldHasACandidate,
    )

    /** A selected estate item and each field's candidate values, strongest first. */
    private data class ExpectedEstateItem(val estateItemName: String, val candidateValuesByField: Map<String, List<Any>>)

    private val cases = listOf(
        PipelineCase(
            "a library card is selected, and a membership card missing its number isn't",
            listOf("City Library", "Name: Asha Rao", "Card No: 1234567"),
            listOf(ExpectedEstateItem("LibraryCard", mapOf("holderName" to listOf("Asha Rao"), "cardNumber" to listOf("1234567")))),
        ),
        PipelineCase(
            "an estateItem missing a field isn't selected",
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
            listOf(ExpectedEstateItem("LibraryCard", mapOf("holderName" to listOf("Asha Rao"), "cardNumber" to listOf("1234567")))),
        ),
        PipelineCase(
            "different values are ranked strongest first",
            listOf("Card holder: Ravi Kumar", "Name: Asha Rao", "Card No: 1234567"),
            listOf(ExpectedEstateItem("LibraryCard", mapOf("holderName" to listOf("Asha Rao", "Ravi Kumar"), "cardNumber" to listOf("1234567")))),
        ),
        PipelineCase(
            "of two valid estateItems, only the higher scoring is selected",
            listOf("Name: Asha Rao", "Card No: 1234567", "Member No: 7654321"),
            listOf(ExpectedEstateItem("LibraryCard", mapOf("holderName" to listOf("Asha Rao"), "cardNumber" to listOf("1234567")))),
        ),
        PipelineCase(
            "estateItems tied at the top score are all selected",
            listOf("Name: Asha Rao", "Card No: 1234567", "Membership No: 7654321"),
            listOf(
                ExpectedEstateItem("LibraryCard", mapOf("holderName" to listOf("Asha Rao"), "cardNumber" to listOf("1234567"))),
                ExpectedEstateItem("MembershipCard", mapOf("holderName" to listOf("Asha Rao"), "memberNumber" to listOf("7654321"))),
            ),
        ),
        PipelineCase("an empty document selects nothing", emptyList(), emptyList()),
        PipelineCase(
            "a pipeline with a different validity rule judges by that rule",
            listOf("Name: Asha Rao"),
            listOf(
                ExpectedEstateItem("LibraryCard", mapOf("holderName" to listOf("Asha Rao"), "cardNumber" to emptyList())),
                ExpectedEstateItem("MembershipCard", mapOf("holderName" to listOf("Asha Rao"), "memberNumber" to emptyList())),
            ),
            validityRule = { candidate -> if (candidate.score > 0) emptyList() else listOf("found nothing at all") },
        ),
    )

    @Test
    fun everyCaseSelectsItsExpectedEstateItems() {
        val failures = cases.mapNotNull { case -> failureOf(case) }

        assertTrue("${failures.size} of ${cases.size} cases failed\n\n" + failures.joinToString("\n\n"), failures.isEmpty())
    }

    private fun failureOf(case: PipelineCase): String? {
        val recognizer = PositionedTextLineRecognizer { rawFile -> positionedTextLinesOf(rawFile.name, case.lines) }
        val execution = runBlocking { PipelineRunner().run(recognitionPipeline(recognizer, listOf(LibraryCard, MembershipCard), case.validityRule), RawFile(case.name, "fixture")) }
        val selectedEstateItems = if (execution.isSuccessful) execution.output.map(::expectedEstateItemOf) else null
        if (selectedEstateItems == case.expectedEstateItems) return null
        return "${case.name}\n  expected ${case.expectedEstateItems}\n  selected ${selectedEstateItems ?: "nothing: ${execution.failure}"}\n" +
            describe(execution.history, indent = "  ")
    }

    private fun expectedEstateItemOf(candidate: EstateItemCandidate) =
        ExpectedEstateItem(candidate.estateItem.name, candidate.estateItem.fields.associate { field -> field.path to candidate.candidatesOf(field).map { it.value } })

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

    private object LibraryCard : EstateItemDefinition("LibraryCard") {
        val holderName = EstateItemField("holderName", "HolderNames", listOf(LabelledValueRule("Name", 0.9), LabelledValueRule("Card holder", 0.7)), isValid = { true })
        val cardNumber = EstateItemField("cardNumber", "CardNumbers", listOf(LabelledValueRule("Card No", 0.8)), isValid = { it.length >= 5 })
        override val fields = listOf(holderName, cardNumber)
    }

    private object MembershipCard : EstateItemDefinition("MembershipCard") {
        val holderName = EstateItemField("holderName", "HolderNames", listOf(LabelledValueRule("Name", 0.9)), isValid = { true })
        val memberNumber = EstateItemField("memberNumber", "MemberNumbers", listOf(LabelledValueRule("Member No", 0.6), LabelledValueRule("Membership No", 0.8)), isValid = { true })
        override val fields = listOf(holderName, memberNumber)
    }
}
