package com.tbd.testament.recognition

import com.tbd.testament.pipeline.PipelineRunner
import com.tbd.testament.pipeline.StepRecord
import com.tbd.testament.recognition.estateitems.EstateItemCandidate
import com.tbd.testament.recognition.estateitems.EstateItemDefinition
import com.tbd.testament.recognition.estateitems.EstateItemField
import com.tbd.testament.recognition.estateitems.EstateItemValidityRule
import com.tbd.testament.recognition.estateitems.EveryRequiredFieldHasACandidate
import com.tbd.testament.recognition.estateitems.FieldRule
import com.tbd.testament.recognition.estateitems.FoundValue
import com.tbd.testament.recognition.estateitems.SavingsAccount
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
        val validityRule: EstateItemValidityRule = EveryRequiredFieldHasACandidate,
    )

    /** A selected estate item and each field's candidate values, strongest first. */
    private data class ExpectedEstateItem(
        val estateItemName: String,
        val candidateValuesByField: Map<String, List<Any>>,
    )

    // Lazy, since the savings account cases are declared below
    private val cases by lazy {
        listOf(
            PipelineCase(
                "a library card is selected, and a membership card missing its number isn't",
                listOf("City Library", "Name: Asha Rao", "Card No: 1234567"),
                listOf(libraryCard(holderNames = listOf("Asha Rao"), cardNumbers = listOf("1234567"))),
            ),
            PipelineCase(
                "an estate item missing a field isn't selected",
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
                listOf(libraryCard(holderNames = listOf("Asha Rao"), cardNumbers = listOf("1234567"))),
            ),
            PipelineCase(
                "different values are ranked strongest first",
                listOf("Card holder: Ravi Kumar", "Name: Asha Rao", "Card No: 1234567"),
                listOf(libraryCard(holderNames = listOf("Asha Rao", "Ravi Kumar"), cardNumbers = listOf("1234567"))),
            ),
            PipelineCase(
                "of two valid estate items, only the higher scoring is selected",
                listOf("Name: Asha Rao", "Card No: 1234567", "Member No: 7654321"),
                listOf(libraryCard(holderNames = listOf("Asha Rao"), cardNumbers = listOf("1234567"))),
            ),
            PipelineCase(
                "estate items tied at the top score are all selected",
                listOf("Name: Asha Rao", "Card No: 1234567", "Membership No: 7654321"),
                listOf(
                    libraryCard(holderNames = listOf("Asha Rao"), cardNumbers = listOf("1234567")),
                    membershipCard(holderNames = listOf("Asha Rao"), memberNumbers = listOf("7654321")),
                ),
            ),
            PipelineCase("an empty document selects nothing", emptyList(), emptyList()),
            PipelineCase(
                "a pipeline with a different validity rule judges by that rule",
                listOf("Name: Asha Rao"),
                listOf(
                    libraryCard(holderNames = listOf("Asha Rao"), cardNumbers = emptyList()),
                    membershipCard(holderNames = listOf("Asha Rao"), memberNumbers = emptyList()),
                ),
                validityRule = { candidate ->
                    if (candidate.score > 0) emptyList() else listOf("found nothing at all")
                },
            ),
        ) + savingsAccountCases
    }

    /**
     * The savings account's cases, made-up statements. The bank comes only from the labelled IFSC code, since every
     * golden statement prints one and bank names in the text also belong to the other side of transactions.
     */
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
            bankNames = listOf("State Bank of India"),
            accountNumbers = listOf("30123456789"),
            currentBalances = listOf("123456.78"),
        ),
        savingsAccountCase(
            "a value on the line after a label ending in a colon",
            """
            HDFC BANK
            SAVINGS ACCOUNT STATEMENT
            IFSC: HDFC0000123
            A/c No. :
            50100123456789
            Available Balance :
            ₹ 45,210.50
            """,
            bankNames = listOf("HDFC Bank"),
            accountNumbers = listOf("50100123456789"),
            currentBalances = listOf("45210.50"),
        ),
        savingsAccountCase(
            "a masked account number and a balance as on a date",
            """
            ICICI Bank Limited
            IFSC: ICIC0000456
            Savings Account XXXXXXXX4321
            Account No: XXXXXXXX4321
            Balance as on 31/03/2026 : INR 8,900
            """,
            bankNames = listOf("ICICI Bank"),
            accountNumbers = listOf("XXXXXXXX4321"),
            currentBalances = listOf("8900"),
        ),
        savingsAccountCase(
            "an account number written with hyphens",
            """
            The South Indian Bank Ltd
            IFSC Code: SIBL0000789
            Account Number - 0123-0530-0004-567
            Closing Balance 2,500.00
            """,
            bankNames = listOf("South Indian Bank"),
            accountNumbers = listOf("012305300004567"),
            currentBalances = listOf("2500.00"),
        ),
        // As HDFC statements print it
        savingsAccountCase(
            "the IFSC code's label may follow RTGS/NEFT, and the code may run into the next label",
            """
            HDFC BANK LIMITED
            RTGS/NEFT IFSC :HDFC0001234MICR :400240001
            Account No: 50100123456789
            Closing Balance: 1,000.00
            """,
            bankNames = listOf("HDFC Bank"),
            accountNumbers = listOf("50100123456789"),
            currentBalances = listOf("1000.00"),
        ),
        savingsAccountCase(
            "an IFSC code in a transaction doesn't name the bank",
            """
            HDFC BANK
            IFSC: HDFC0000123
            Account No: 50100123456789
            05/12/26  NEFT-SBIN0004567-RAVI KUMAR  500.00
            Closing Balance: 1,000.00
            """,
            bankNames = listOf("HDFC Bank"),
            accountNumbers = listOf("50100123456789"),
            currentBalances = listOf("1000.00"),
        ),
        savingsAccountCase(
            "a bank named in the text without a labelled IFSC code isn't found",
            """
            Axis Bank
            Account No: 912010012345678
            Closing Balance: 7,500.00
            """,
        ),
        savingsAccountCase(
            "the IFSC code of a bank outside the big banks is named from the IFSC dataset",
            """
            Savings Account Statement
            IFSC: AACX0000123
            Account No: 912010012345678
            Closing Balance: 1,000.00
            """,
            bankNames = listOf("Akhand Anand Co.op Bank"),
            accountNumbers = listOf("912010012345678"),
            currentBalances = listOf("1000.00"),
        ),
        savingsAccountCase(
            "a debit balance is negative",
            """
            Punjab National Bank
            IFSC: PUNB0012300
            Savings Fund Account
            Account Number: 1234567890123456
            Closing Balance: 250.00 Dr
            """,
            bankNames = listOf("Punjab National Bank"),
            accountNumbers = listOf("1234567890123456"),
            currentBalances = listOf("-250.00"),
        ),
        savingsAccountCase(
            "the closing balance, not the opening balance",
            """
            Axis Bank
            IFSC: UTIB0000123
            Savings Account
            Account No: 912010012345678
            Opening Balance: 5,000.00
            Closing Balance: 7,500.00
            """,
            bankNames = listOf("Axis Bank"),
            accountNumbers = listOf("912010012345678"),
            currentBalances = listOf("7500.00"),
        ),
        savingsAccountCase(
            "a statement that never says savings",
            """
            Axis Bank
            IFSC: UTIB0000123
            Account Statement
            Account No: 912010012345678
            Closing Balance: 7,500.00
            """,
            bankNames = listOf("Axis Bank"),
            accountNumbers = listOf("912010012345678"),
            currentBalances = listOf("7500.00"),
        ),
        savingsAccountCase(
            "every balance a label names is kept, strongest first",
            """
            Axis Bank
            IFSC: UTIB0000123
            Account No: 912010012345678
            Closing Balance: 7,500.00
            Available Balance: 7,000.00
            """,
            bankNames = listOf("Axis Bank"),
            accountNumbers = listOf("912010012345678"),
            currentBalances = listOf("7500.00", "7000.00"),
        ),
        savingsAccountCase(
            "a statement without a balance is still a savings account, since the balance is optional",
            """
            Kotak Mahindra Bank
            IFSC: KKBK0000958
            Savings Account
            Account No: 1234567890
            """,
            bankNames = listOf("Kotak Mahindra Bank"),
            accountNumbers = listOf("1234567890"),
            currentBalances = emptyList(),
        ),
        savingsAccountCase(
            "a statement without its account number isn't selected",
            """
            Kotak Mahindra Bank
            IFSC: KKBK0000958
            Savings Account
            Closing Balance: 1,000.00
            """,
        ),
        savingsAccountCase(
            "a number too short to be an account number isn't one",
            """
            Canara Bank
            IFSC: CNRB0001234
            Savings Account
            Account No: 12345
            Closing Balance: 100.00
            """,
        ),
        // Values under their labels in the next row need layout; the label-value pairs building block changes this
        savingsAccountCase(
            "a balance in a summary table row isn't found yet, though the savings account is",
            """
            Bank of Baroda
            IFSC: BARB0SAVING
            Savings Account
            Account Number: 12340100012345
            Opening Balance  Total Credits  Total Debits  Closing Balance
            10,000.00  5,000.00  2,000.00  13,000.00
            """,
            bankNames = listOf("Bank of Baroda"),
            accountNumbers = listOf("12340100012345"),
            currentBalances = emptyList(),
        ),
    )

    /** A savings account case; with no expected values, nothing should be selected. */
    private fun savingsAccountCase(
        name: String,
        statement: String,
        bankNames: List<String> = emptyList(),
        accountNumbers: List<String> = emptyList(),
        currentBalances: List<String> = emptyList(),
    ): PipelineCase {
        val expectedSavingsAccount = ExpectedEstateItem(
            "SavingsAccount",
            mapOf(
                "bankName" to bankNames,
                "account.number" to accountNumbers,
                "account.currentBalance" to currentBalances.map { it.toBigDecimal() },
            ),
        )
        return PipelineCase(
            name,
            statement.trimIndent().lines(),
            if (bankNames.isEmpty()) emptyList() else listOf(expectedSavingsAccount),
            estateItems = listOf(SavingsAccount),
        )
    }

    private fun libraryCard(holderNames: List<String>, cardNumbers: List<String>) =
        ExpectedEstateItem("LibraryCard", mapOf("holderName" to holderNames, "cardNumber" to cardNumbers))

    private fun membershipCard(holderNames: List<String>, memberNumbers: List<String>) =
        ExpectedEstateItem("MembershipCard", mapOf("holderName" to holderNames, "memberNumber" to memberNumbers))

    @Test
    fun everyCaseSelectsItsExpectedEstateItems() {
        val failures = cases.mapNotNull { case -> failureOf(case) }

        assertTrue(
            "${failures.size} of ${cases.size} cases failed\n\n" + failures.joinToString("\n\n"),
            failures.isEmpty(),
        )
    }

    private fun failureOf(case: PipelineCase): String? {
        val recognizer = PositionedTextLineRecognizer { rawFile -> positionedTextLinesOf(rawFile.name, case.lines) }
        val pipeline = recognitionPipeline(recognizer, case.estateItems, case.validityRule)
        val execution = runBlocking { PipelineRunner().run(pipeline, RawFile(case.name, "fixture")) }
        val selectedEstateItems = if (execution.isSuccessful) execution.output.map(::expectedEstateItemOf) else null
        if (selectedEstateItems == case.expectedEstateItems) return null
        val selected = selectedEstateItems ?: "nothing: ${execution.failure}"
        return "${case.name}\n  expected ${case.expectedEstateItems}\n  selected $selected\n" +
            describe(execution.history, indent = "  ")
    }

    private fun expectedEstateItemOf(candidate: EstateItemCandidate) = ExpectedEstateItem(
        candidate.estateItem.name,
        candidate.estateItem.fields.associate { field -> field.path to candidate.candidatesOf(field).map { it.value } },
    )

    /** Each line on its own row down the page, as OCR would return a simple document. */
    private fun positionedTextLinesOf(documentName: String, lines: List<String>): PositionedTextLines {
        val positionedLines = lines.mapIndexed { index, text ->
            PositionedTextLine(text, TextBounds(40, 40 + index * 30, 760, 60 + index * 30))
        }
        return PositionedTextLines(documentName, listOf(PositionedTextPage(800, 1200, positionedLines)))
    }

    /** The run's history as an indented tree: each step's status, output and logs. */
    private fun describe(record: StepRecord, indent: String): String {
        val details = listOfNotNull(
            record.status.name,
            record.output?.let { "output $it" },
            record.error?.let { "error $it" },
        ) + record.logs.map { "log: $it" }
        val children = record.children.joinToString("") { "\n" + describe(it, "$indent  ") }
        return "$indent${record.name}: ${details.joinToString("; ")}$children"
    }

    /** A test rule: the value after "<label>:" on any line. */
    private class LabelledValueRule(private val label: String, private val score: Double) : FieldRule<String> {
        override val name = "labelled $label"

        override fun find(buildingBlocks: GenericBuildingBlocks) =
            buildingBlocks.positionedTextLines.pages.flatMap { it.lines }.mapNotNull { line ->
                Regex("""^$label:\s*(.+)$""").find(line.text)?.let { FoundValue(it.groupValues[1].trim(), score, name) }
            }
    }

    private object LibraryCard : EstateItemDefinition("LibraryCard") {
        val holderName = EstateItemField(
            "holderName",
            "HolderNames",
            required = true,
            listOf(LabelledValueRule("Name", 0.9), LabelledValueRule("Card holder", 0.7)),
            isValid = { true },
        )
        val cardNumber = EstateItemField(
            "cardNumber",
            "CardNumbers",
            required = true,
            listOf(LabelledValueRule("Card No", 0.8)),
            isValid = { it.length >= 5 },
        )
        override val fields = listOf(holderName, cardNumber)
    }

    private object MembershipCard : EstateItemDefinition("MembershipCard") {
        val holderName = EstateItemField(
            "holderName",
            "HolderNames",
            required = true,
            listOf(LabelledValueRule("Name", 0.9)),
            isValid = { true },
        )
        val memberNumber = EstateItemField(
            "memberNumber",
            "MemberNumbers",
            required = true,
            listOf(LabelledValueRule("Member No", 0.6), LabelledValueRule("Membership No", 0.8)),
            isValid = { true },
        )
        override val fields = listOf(holderName, memberNumber)
    }
}
