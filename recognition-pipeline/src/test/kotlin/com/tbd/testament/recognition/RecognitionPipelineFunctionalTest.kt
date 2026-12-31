package com.tbd.testament.recognition

import com.tbd.testament.pipeline.PipelineRunner
import com.tbd.testament.pipeline.StepRecord
import com.tbd.testament.recognition.estateitems.EstateItemCandidate
import com.tbd.testament.recognition.estateitems.EstateItemDefinition
import com.tbd.testament.recognition.estateitems.SavingsAccount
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

    /**
     * A document's lines and the estate items it should select. [estateItems] are the ones its pipeline checks, the
     * test-only cards unless the case is about a real estate item; [validityRule] picks the pipeline's rule.
     */
    private class PipelineCase(
        val name: String,
        val lines: List<String>,
        val expectedEstateItems: List<ExpectedEstateItem>,
        val estateItems: List<EstateItemDefinition> = listOf(LibraryCard, MembershipCard),
        val validityRule: EstateItemValidityRule = EveryFieldHasACandidate,
    )

    /** A selected estate item and each field's candidate values, strongest first. */
    private data class ExpectedEstateItem(val estateItemName: String, val candidateValuesByField: Map<String, List<Any>>)

    // Lazy, since the savings account cases are declared below
    private val cases by lazy {
        listOf(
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
        ) + savingsAccountCases
    }

    /** Today's savings account rules, ported from the app, with today's cases. Made-up banks' customers and numbers. */
    private val savingsAccountCases = listOf(
        savingsAccountCase(
            "a statement with every field on a labelled line",
            """
            State Bank of India
            Branch: Koramangala, Bengaluru   IFSC: SBIN0001234
            Account Type: Savings Account
            Account Number: 30123456789
            Statement from 01-03-2026 to 31-03-2026
            Opening Balance: 10,000.00
            Closing Balance: Rs. 1,23,456.78 Cr
            """,
            bankNames = listOf("State Bank of India"), accountNumbers = listOf("30123456789"), currentBalances = listOf("123456.78"),
        ),
        savingsAccountCase(
            "a value on the line after a label ending in a colon",
            """
            HDFC BANK
            SAVINGS ACCOUNT STATEMENT
            A/c No. :
            50100123456789
            Available Balance :
            ₹ 45,210.50
            """,
            bankNames = listOf("HDFC Bank"), accountNumbers = listOf("50100123456789"), currentBalances = listOf("45210.50"),
        ),
        savingsAccountCase(
            "a masked account number and a balance as on a date",
            """
            ICICI Bank Limited
            Savings Account XXXXXXXX4321
            Account No: XXXXXXXX4321
            Balance as on 31/03/2026 : INR 8,900
            """,
            bankNames = listOf("ICICI Bank"), accountNumbers = listOf("XXXXXXXX4321"), currentBalances = listOf("8900"),
        ),
        savingsAccountCase(
            "a longer bank name wins over the shorter name inside it",
            """
            The South Indian Bank Ltd
            SB A/c Statement
            Account Number - 0123-0530-0004-567
            Closing Balance 2,500.00
            """,
            bankNames = listOf("South Indian Bank"), accountNumbers = listOf("012305300004567"), currentBalances = listOf("2500.00"),
        ),
        savingsAccountCase(
            "the IFSC code's bank when no bank name appears",
            """
            Savings Account Statement
            IFSC Code: UTIB0000123
            Account No: 912010012345678
            Closing Balance: 1,000.00
            """,
            bankNames = listOf("Axis Bank"), accountNumbers = listOf("912010012345678"), currentBalances = listOf("1000.00"),
        ),
        savingsAccountCase(
            "a debit balance is negative",
            """
            Punjab National Bank
            Savings Fund Account
            Account Number: 1234567890123456
            Closing Balance: 250.00 Dr
            """,
            bankNames = listOf("Punjab National Bank"), accountNumbers = listOf("1234567890123456"), currentBalances = listOf("-250.00"),
        ),
        savingsAccountCase(
            "the closing balance, not the opening balance",
            """
            Axis Bank
            Savings Account
            Account No: 912010012345678
            Opening Balance: 5,000.00
            Closing Balance: 7,500.00
            """,
            bankNames = listOf("Axis Bank"), accountNumbers = listOf("912010012345678"), currentBalances = listOf("7500.00"),
        ),
        savingsAccountCase(
            "a statement that never says savings",
            """
            Axis Bank
            Account Statement
            Account No: 912010012345678
            Closing Balance: 7,500.00
            """,
            bankNames = listOf("Axis Bank"), accountNumbers = listOf("912010012345678"), currentBalances = listOf("7500.00"),
        ),
        savingsAccountCase(
            "every balance a label names is kept, strongest first",
            """
            Axis Bank
            Account No: 912010012345678
            Closing Balance: 7,500.00
            Available Balance: 7,000.00
            """,
            bankNames = listOf("Axis Bank"), accountNumbers = listOf("912010012345678"), currentBalances = listOf("7500.00", "7000.00"),
        ),
        savingsAccountCase(
            "a statement missing its balance isn't selected",
            """
            Kotak Mahindra Bank
            Savings Account
            Account No: 1234567890
            """,
        ),
        savingsAccountCase(
            "a number too short to be an account number isn't one",
            """
            Canara Bank
            Savings Account
            Account No: 12345
            Closing Balance: 100.00
            """,
        ),
        // Values under their labels in the next row need layout; the label-value pairs building block changes this
        savingsAccountCase(
            "a balance in a summary table row isn't found yet",
            """
            Bank of Baroda
            Savings Account
            Account Number: 12340100012345
            Opening Balance  Total Credits  Total Debits  Closing Balance
            10,000.00  5,000.00  2,000.00  13,000.00
            """,
        ),
    )

    /** A savings account case; with no expected values, nothing should be selected. */
    private fun savingsAccountCase(
        name: String,
        statement: String,
        bankNames: List<String> = emptyList(),
        accountNumbers: List<String> = emptyList(),
        currentBalances: List<String> = emptyList(),
    ) = PipelineCase(
        name,
        statement.trimIndent().lines(),
        if (bankNames.isEmpty()) emptyList() else listOf(ExpectedEstateItem("SavingsAccount", mapOf(
            "bankName" to bankNames,
            "account.number" to accountNumbers,
            "account.currentBalance" to currentBalances.map { it.toBigDecimal() },
        ))),
        estateItems = listOf(SavingsAccount),
    )

    @Test
    fun everyCaseSelectsItsExpectedEstateItems() {
        val failures = cases.mapNotNull { case -> failureOf(case) }

        assertTrue("${failures.size} of ${cases.size} cases failed\n\n" + failures.joinToString("\n\n"), failures.isEmpty())
    }

    private fun failureOf(case: PipelineCase): String? {
        val recognizer = PositionedTextLineRecognizer { rawFile -> positionedTextLinesOf(rawFile.name, case.lines) }
        val execution = runBlocking { PipelineRunner().run(recognitionPipeline(recognizer, case.estateItems, case.validityRule), RawFile(case.name, "fixture")) }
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
