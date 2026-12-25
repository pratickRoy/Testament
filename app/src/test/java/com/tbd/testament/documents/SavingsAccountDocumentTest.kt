package com.tbd.testament.documents

import com.tbd.testament.documents.recognition.FieldCandidate
import com.tbd.testament.documents.recognition.RuleMatch
import com.tbd.testament.documents.recognition.RuleCandidateFinder
import com.tbd.testament.documents.recognition.FullMatchScorer
import kotlinx.coroutines.runBlocking
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavingsAccountDocumentTest {

    /** Lays each line of the statement out on its own row of a single page, as OCR would. */
    private fun documentOf(statementText: String): Document {
        val lines = statementText.lines().mapIndexed { index, line ->
            DocumentLine(line, DocumentBounds(left = 0, top = index * 30, right = 800, bottom = index * 30 + 20))
        }
        return Document("statement.pdf", listOf(DocumentPage(800, 1200, lines)))
    }

    /** The generated candidate, found through the rule finder; null when the scorer rejects it. */
    private fun findCandidate(statementText: String): SavingsAccountCandidate? {
        val finder = RuleCandidateFinder(mapOf(SavingsAccount::class.java to SavingsAccountSchema))
        return runBlocking { finder.find(documentOf(statementText)) }.singleOrNull { it.score != null } as SavingsAccountCandidate?
    }

    private fun recognize(statementText: String): SavingsAccount? = findCandidate(statementText)?.resolve()

    @Test
    fun recognizesStatementWithAllFieldsOnLabelledLines() {
        val statementText = """
            State Bank of India
            Branch: Koramangala, Bengaluru   IFSC: SBIN0001234
            Account Type: Savings Account
            Account Number: 30123456789
            Statement from 01-03-2026 to 31-03-2026
            Opening Balance: 10,000.00
            Closing Balance: Rs. 1,23,456.78 Cr
        """.trimIndent()

        assertEquals(
            SavingsAccount("State Bank of India", SavingsAccount.Account("30123456789", "123456.78".toBigDecimal())),
            recognize(statementText)
        )
    }

    @Test
    fun readsValueOnNextLineWhenLabelEndsWithColon() {
        val statementText = """
            HDFC BANK
            SAVINGS ACCOUNT STATEMENT
            A/c No. :
            50100123456789
            Available Balance :
            ₹ 45,210.50
        """.trimIndent()

        assertEquals(
            SavingsAccount("HDFC Bank", SavingsAccount.Account("50100123456789", "45210.50".toBigDecimal())),
            recognize(statementText)
        )
    }

    @Test
    fun acceptsMaskedAccountNumberAndBalanceAsOnDate() {
        val statementText = """
            ICICI Bank Limited
            Savings Account XXXXXXXX4321
            Account No: XXXXXXXX4321
            Balance as on 31/03/2026 : INR 8,900
        """.trimIndent()

        assertEquals(
            SavingsAccount("ICICI Bank", SavingsAccount.Account("XXXXXXXX4321", "8900".toBigDecimal())),
            recognize(statementText)
        )
    }

    @Test
    fun prefersLongerBankNameOverTheShorterNameInsideIt() {
        val statementText = """
            The South Indian Bank Ltd
            SB A/c Statement
            Account Number - 0123-0530-0004-567
            Closing Balance 2,500.00
        """.trimIndent()

        assertEquals(
            SavingsAccount("South Indian Bank", SavingsAccount.Account("012305300004567", "2500.00".toBigDecimal())),
            recognize(statementText)
        )
    }

    @Test
    fun fallsBackToIfscCodeWhenNoBankNameAppears() {
        val statementText = """
            Savings Account Statement
            IFSC Code: UTIB0000123
            Account No: 912010012345678
            Closing Balance: 1,000.00
        """.trimIndent()

        assertEquals("Axis Bank", recognize(statementText)?.bankName)
    }

    @Test
    fun treatsDebitBalanceAsNegative() {
        val statementText = """
            Punjab National Bank
            Savings Fund Account
            Account Number: 1234567890123456
            Closing Balance: 250.00 Dr
        """.trimIndent()

        assertEquals("-250.00".toBigDecimal(), recognize(statementText)?.account?.currentBalance)
    }

    @Test
    fun usesClosingBalanceRatherThanOpeningBalance() {
        val statementText = """
            Axis Bank
            Savings Account
            Account No: 912010012345678
            Opening Balance: 5,000.00
            Closing Balance: 7,500.00
        """.trimIndent()

        assertEquals("7500.00".toBigDecimal(), recognize(statementText)?.account?.currentBalance)
    }

    @Test
    fun recognizesStatementThatNeverSaysSavings() {
        val statementText = """
            Axis Bank
            Account Statement
            Account No: 912010012345678
            Closing Balance: 7,500.00
        """.trimIndent()

        assertEquals(
            SavingsAccount("Axis Bank", SavingsAccount.Account("912010012345678", "7500.00".toBigDecimal())),
            recognize(statementText)
        )
    }

    @Test
    fun keepsEveryCandidateWhenAFieldFindsMoreThanOneValue() {
        val statementText = """
            Axis Bank
            Account No: 912010012345678
            Closing Balance: 7,500.00
            Available Balance: 7,000.00
        """.trimIndent()

        val candidate = findCandidate(statementText)!!

        assertEquals(
            listOf(
                FieldCandidate("7500.00".toBigDecimal(), 0.9, listOf(RuleMatch("closing balance", 0.9))),
                FieldCandidate("7000.00".toBigDecimal(), 0.8, listOf(RuleMatch("available balance", 0.8))),
            ),
            candidate.account.currentBalance
        )
        assertNull(candidate.resolve())
    }

    @Test
    fun scoresByAddingEachFieldsBestScoreByDefault() {
        val statementText = """
            Axis Bank
            Account No: 912010012345678
            Closing Balance: 7,500.00
            Available Balance: 7,000.00
        """.trimIndent()

        // Bank name 0.9, account number 0.9, closing balance 0.9 (available's 0.8 isn't the best)
        assertEquals(FullMatchScorer, SavingsAccountSchema.scorer)
        assertEquals(2.7, findCandidate(statementText)!!.score!!, 0.0001)
    }

    @Test
    fun rejectsStatementMissingAField() {
        val statementText = """
            Kotak Mahindra Bank
            Savings Account
            Account No: 1234567890
        """.trimIndent()

        assertNull(findCandidate(statementText))
    }

    @Test
    fun doesNotAcceptNumberTooShortToBeAnAccountNumber() {
        val statementText = """
            Canara Bank
            Savings Account
            Account No: 12345
            Closing Balance: 100.00
        """.trimIndent()

        assertEquals(emptyList<FieldCandidate<String>>(), SavingsAccountDocument.Account.number.findCandidates(documentOf(statementText)))
        assertNull(findCandidate(statementText))
    }

    @Test
    fun doesNotGuessBalanceFromSummaryTableRow() {
        // Values sit under their labels in the next row; without layout we can't tell which column is which
        val statementText = """
            Bank of Baroda
            Savings Account
            Account Number: 12340100012345
            Opening Balance  Total Credits  Total Debits  Closing Balance
            10,000.00  5,000.00  2,000.00  13,000.00
        """.trimIndent()

        assertEquals(emptyList<FieldCandidate<BigDecimal>>(), SavingsAccountDocument.Account.currentBalance.findCandidates(documentOf(statementText)))
        assertNull(findCandidate(statementText))
    }
}
