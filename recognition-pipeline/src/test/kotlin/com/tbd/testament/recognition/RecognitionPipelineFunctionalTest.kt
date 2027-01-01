package com.tbd.testament.recognition

import com.tbd.testament.pipeline.PipelineRunner
import com.tbd.testament.pipeline.StepRecord
import com.tbd.testament.recognition.estateitems.EstateItemCandidate
import com.tbd.testament.recognition.estateitems.EstateItemDefinition
import com.tbd.testament.recognition.estateitems.EstateItemField
import com.tbd.testament.recognition.estateitems.EstateItemValidityRule
import com.tbd.testament.recognition.estateitems.EveryRequirementHasACandidate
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
        val validityRule: EstateItemValidityRule = EveryRequirementHasACandidate,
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
            Mr. Asha Rao
            Branch: Koramangala, Bengaluru   IFSC: SBIN0001234
            Account Type: Savings Account
            Account Number: 30123456789
            Statement from 01-03-2026 to 31-03-2026
            Opening Balance: 10,000.00
            Closing Balance: Rs. 1,23,456.78 Cr
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("State Bank of India"),
            accountNumbers = listOf("30123456789"),
            currentBalances = listOf("123456.78"),
        ),
        savingsAccountCase(
            "a value on the line after a label ending in a colon",
            """
            HDFC BANK
            Account Type: Savings Account
            Mr. Asha Rao
            SAVINGS ACCOUNT STATEMENT
            IFSC: HDFC0000123
            A/c No. :
            50100123456789
            Available Balance :
            ₹ 45,210.50
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("HDFC Bank"),
            accountNumbers = listOf("50100123456789"),
            currentBalances = listOf("45210.50"),
        ),
        savingsAccountCase(
            "a masked account number is a partial number, and a balance as on a date",
            """
            ICICI Bank Limited
            Account Type: Savings Account
            Mr. Asha Rao
            IFSC: ICIC0000456
            Savings Account XXXXXXXX4321
            Account No: XXXXXXXX4321
            Balance as on 31/03/2026 : INR 8,900
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("ICICI Bank"),
            partialAccountNumbers = listOf("XXXXXXXX4321"),
            currentBalances = listOf("8900"),
        ),
        savingsAccountCase(
            "a full account number and a masked one are kept apart",
            """
            Axis Bank
            Account Type: Savings Account
            Mr. Asha Rao
            IFSC: UTIB0000123
            Account No: 912010012345678
            Linked A/c No: XXXXXXXX5678
            Closing Balance: 7,500.00
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("Axis Bank"),
            accountNumbers = listOf("912010012345678"),
            partialAccountNumbers = listOf("XXXXXXXX5678"),
            currentBalances = listOf("7500.00"),
        ),
        savingsAccountCase(
            "an account number written with hyphens",
            """
            The South Indian Bank Ltd
            Account Type: Savings Account
            Mr. Asha Rao
            IFSC Code: SIBL0000789
            Account Number - 0123-0530-0004-567
            Closing Balance 2,500.00
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("South Indian Bank"),
            accountNumbers = listOf("012305300004567"),
            currentBalances = listOf("2500.00"),
        ),
        // As HDFC statements print it
        savingsAccountCase(
            "the IFSC code's label may follow RTGS/NEFT, and the code may run into the next label",
            """
            HDFC BANK LIMITED
            Account Type: Savings Account
            Mr. Asha Rao
            RTGS/NEFT IFSC :HDFC0001234MICR :400240001
            Account No: 50100123456789
            Closing Balance: 1,000.00
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("HDFC Bank"),
            accountNumbers = listOf("50100123456789"),
            currentBalances = listOf("1000.00"),
        ),
        savingsAccountCase(
            "an IFSC code in a transaction doesn't name the bank",
            """
            HDFC BANK
            Account Type: Savings Account
            Mr. Asha Rao
            IFSC: HDFC0000123
            Account No: 50100123456789
            05/12/26  NEFT-SBIN0004567-RAVI KUMAR  500.00
            Closing Balance: 1,000.00
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("HDFC Bank"),
            accountNumbers = listOf("50100123456789"),
            currentBalances = listOf("1000.00"),
        ),
        savingsAccountCase(
            "a bank named in the text without a labelled IFSC code isn't found",
            """
            Axis Bank
            Account Type: Savings Account
            Mr. Asha Rao
            Account No: 912010012345678
            Closing Balance: 7,500.00
            """,
        ),
        savingsAccountCase(
            "the IFSC code of a bank outside the big banks is named from the IFSC dataset",
            """
            Savings Account Statement
            Account Type: Savings Account
            Mr. Asha Rao
            IFSC: AACX0000123
            Account No: 912010012345678
            Closing Balance: 1,000.00
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("Akhand Anand Co.op Bank"),
            accountNumbers = listOf("912010012345678"),
            currentBalances = listOf("1000.00"),
        ),
        savingsAccountCase(
            "a debit balance is negative",
            """
            Punjab National Bank
            Account Type: Savings Account
            Mr. Asha Rao
            IFSC: PUNB0012300
            Savings Fund Account
            Account Number: 1234567890123456
            Closing Balance: 250.00 Dr
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("Punjab National Bank"),
            accountNumbers = listOf("1234567890123456"),
            currentBalances = listOf("-250.00"),
        ),
        savingsAccountCase(
            "the closing balance, not the opening balance",
            """
            Axis Bank
            Account Type: Savings Account
            Mr. Asha Rao
            IFSC: UTIB0000123
            Savings Account
            Account No: 912010012345678
            Opening Balance: 5,000.00
            Closing Balance: 7,500.00
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("Axis Bank"),
            accountNumbers = listOf("912010012345678"),
            currentBalances = listOf("7500.00"),
        ),
        savingsAccountCase(
            "a statement that doesn't state its account type isn't a savings account",
            """
            Axis Bank
            Mr. Asha Rao
            IFSC: UTIB0000123
            Account Statement
            Account No: 912010012345678
            Closing Balance: 7,500.00
            """,
        ),
        savingsAccountCase(
            "a current account isn't a savings account",
            """
            Axis Bank
            Mr. Asha Rao
            IFSC: UTIB0000123
            Account Type: Current Account
            Account No: 912010012345678
            Closing Balance: 7,500.00
            """,
        ),
        savingsAccountCase(
            "every balance a label names is kept, strongest first",
            """
            Axis Bank
            Account Type: Savings Account
            Mr. Asha Rao
            IFSC: UTIB0000123
            Account No: 912010012345678
            Closing Balance: 7,500.00
            Available Balance: 7,000.00
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("Axis Bank"),
            accountNumbers = listOf("912010012345678"),
            currentBalances = listOf("7500.00", "7000.00"),
        ),
        savingsAccountCase(
            "a statement without a balance is still a savings account, since the balance is optional",
            """
            Kotak Mahindra Bank
            Account Type: Savings Account
            Mr. Asha Rao
            IFSC: KKBK0000958
            Savings Account
            Account No: 1234567890
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("Kotak Mahindra Bank"),
            accountNumbers = listOf("1234567890"),
            currentBalances = emptyList(),
        ),
        savingsAccountCase(
            "a statement without its account number isn't selected",
            """
            Kotak Mahindra Bank
            Account Type: Savings Account
            Mr. Asha Rao
            IFSC: KKBK0000958
            Savings Account
            Closing Balance: 1,000.00
            """,
        ),
        savingsAccountCase(
            "a number too short to be an account number isn't one",
            """
            Canara Bank
            Account Type: Savings Account
            Mr. Asha Rao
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
            Account Type: Savings Account
            Mr. Asha Rao
            IFSC: BARB0SAVING
            Savings Account
            Account Number: 12340100012345
            Opening Balance  Total Credits  Total Debits  Closing Balance
            10,000.00  5,000.00  2,000.00  13,000.00
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("Bank of Baroda"),
            accountNumbers = listOf("12340100012345"),
            currentBalances = emptyList(),
        ),
        // As IDFC statements print it: label, then the titled name, then the next column, on one row
        savingsAccountCase(
            "the holder's name after a title, beside its label and the next column",
            """
            STATEMENT OF ACCOUNT | IDFC FIRST
            CUSTOMER NAME | Mr. Asha Rao | ACCOUNT BRANCH | Indiranagar Branch
            ACCOUNT NO | 912010012345678
            EMAIL ID | a****@mail.in | IFSC | IDFB0040101
            NOMINATION | Registered | ACCOUNT TYPE | Savings Account
            Closing Balance: 1,000.00
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("IDFC FIRST Bank"),
            accountNumbers = listOf("912010012345678"),
            currentBalances = listOf("1000.00"),
        ),
        // As HDFC statements print it: the title on its own, the name beside it, the other column further along
        savingsAccountCase(
            "a title on its own, with the holder's name beside it",
            """
            HDFC BANK
            MR | ASHA RAO | City | : BENGALURU 560001
            12 MG ROAD BLOCK B
            Account No | :50100123456789
            RTGS/NEFT IFSC: HDFC0000123
            Nomination: Registered | Account Type | SAVINGS - RESIDENT(101)
            Closing Balance: 1,000.00
            """,
            holderNames = listOf("ASHA RAO"),
            bankNames = listOf("HDFC Bank"),
            accountNumbers = listOf("50100123456789"),
            currentBalances = listOf("1000.00"),
        ),
        savingsAccountCase(
            "a title glued inside a transaction isn't a holder",
            """
            HDFC BANK
            Account Type: Savings Account
            Mr. Asha Rao
            IFSC: HDFC0000123
            Account No: 50100123456789
            05/12/26 UPI-MRRAVIKUMAR-ravi@okaxis 500.00
            Closing Balance: 1,000.00
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("HDFC Bank"),
            accountNumbers = listOf("50100123456789"),
            currentBalances = listOf("1000.00"),
        ),
        savingsAccountCase(
            "a nominee without a title isn't the holder",
            """
            IDFC FIRST Bank
            Account Type: Savings Account
            CUSTOMER NAME | Mr. Asha Rao
            IFSC: IDFB0040101
            Account No: 912010012345678
            NOMINEE NAME | Ravi Kumar
            Closing Balance: 1,000.00
            """,
            holderNames = listOf("Asha Rao"),
            bankNames = listOf("IDFC FIRST Bank"),
            accountNumbers = listOf("912010012345678"),
            currentBalances = listOf("1000.00"),
        ),
        savingsAccountCase(
            "a statement without a titled holder name isn't selected",
            """
            Axis Bank
            Account Type: Savings Account
            IFSC: UTIB0000123
            Account No: 912010012345678
            Closing Balance: 7,500.00
            """,
        ),
    )

    /** A savings account case; with no expected values, nothing should be selected. */
    private fun savingsAccountCase(
        name: String,
        statement: String,
        holderNames: List<String> = emptyList(),
        bankNames: List<String> = emptyList(),
        accountNumbers: List<String> = emptyList(),
        partialAccountNumbers: List<String> = emptyList(),
        currentBalances: List<String> = emptyList(),
    ): PipelineCase {
        val expectedSavingsAccount = ExpectedEstateItem(
            "SavingsAccount",
            mapOf(
                "bankName" to bankNames,
                "account.number" to accountNumbers,
                "account.partialNumber" to partialAccountNumbers,
                "account.holderName" to holderNames,
                "account.type" to listOf("Savings"),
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

    /**
     * Each fixture line on its own row down the page, as OCR would return a simple document. " | " splits a row into
     * separate OCR lines side by side, as OCR returns the columns of a two-column layout.
     */
    private fun positionedTextLinesOf(documentName: String, lines: List<String>): PositionedTextLines {
        val positionedLines = lines.flatMapIndexed { row, line ->
            line.split(" | ").mapIndexed { column, text ->
                val bounds = TextBounds(
                    left = 40 + column * 190,
                    top = 40 + row * 30,
                    right = 220 + column * 190,
                    bottom = 60 + row * 30,
                )
                PositionedTextLine(text, bounds)
            }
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
            listOf(LabelledValueRule("Name", 0.9), LabelledValueRule("Card holder", 0.7)),
            isValid = { true },
        )
        val cardNumber = EstateItemField(
            "cardNumber",
            "CardNumbers",
            listOf(LabelledValueRule("Card No", 0.8)),
            isValid = { it.length >= 5 },
        )
        override val fields = listOf(holderName, cardNumber)
        override val requiredFields = listOf(holderName, cardNumber)
    }

    private object MembershipCard : EstateItemDefinition("MembershipCard") {
        val holderName = EstateItemField(
            "holderName",
            "HolderNames",
            listOf(LabelledValueRule("Name", 0.9)),
            isValid = { true },
        )
        val memberNumber = EstateItemField(
            "memberNumber",
            "MemberNumbers",
            listOf(LabelledValueRule("Member No", 0.6), LabelledValueRule("Membership No", 0.8)),
            isValid = { true },
        )
        override val fields = listOf(holderName, memberNumber)
        override val requiredFields = listOf(holderName, memberNumber)
    }
}
