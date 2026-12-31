package com.tbd.testament.recognition.estateitems

import com.tbd.testament.recognition.rules.KnownNameRule
import com.tbd.testament.recognition.rules.TextPatternRule
import java.math.BigDecimal

// A day, month and year with any common separator.
// Matches: "31-03-2026", "31/03/26", "31 Mar 2026", "01 March, 2026"
private const val DATE = """\d{1,2}[-/. ](?:\d{1,2}|[A-Za-z]{3,9})[-/. ,]+\d{2,4}"""

// What can sit between a balance label and its amount: an optional "(INR)", an optional ":" or "-" (after
// which the amount may be on the next line), and an optional currency.
// Matches (between "Balance" and the amount): ": ", " : Rs. ", " (INR) ", " :\n₹ "
private const val LABEL_TO_AMOUNT = """[ \t]*(?:\((?:in\s+)?(?:Rs\.?|INR|₹)\))?[ \t]*(?:[:\-][ \t]*\n?)?[ \t]*(?:(?:Rs\.?|INR|₹)[ \t]*)?"""

// An amount with Indian or Western digit grouping, up to two decimals, and an optional Cr/Dr. It never
// stops inside a longer number. Groups: 1 = minus sign, 2 = digits, 3 = Cr/Dr.
// Matches: "8,900", "1,23,456.78", "-250.00" (1 = "-"), "250.00 Dr" (3 = "Dr"), "1,000.00 Cr"
private const val AMOUNT = """(-)?(\d(?:[\d,]*\d)?(?:\.\d{1,2})?)(?![\d,])(?:[ \t]*(Cr|Dr)\b)?"""

// An account number after its label; digits, X or * for masked digits, and hyphens. Group 1 = the number.
// Matches: "Account Number: 30123456789", "A/c No. : 50100123456789", "Acct # 0123-0530-0004-567",
// "Account No: XXXXXXXX4321". Length and digit count are checked by the field, not here.
private val accountNumberPattern = Regex(
    """\b(?:account|a/c|acct)\.?\s*(?:number|no\.?|num|#)\s*[:.\-]?\s*([0-9Xx*]+(?:-[0-9Xx*]+)*)""",
    RegexOption.IGNORE_CASE,
)

// A labelled balance, optionally "as on <date>", then its amount. Scored by preference: a closing balance is
// the most reliable "current" balance on a statement.
// Matches: "Closing Balance: Rs. 1,23,456.78 Cr", "Available Balance :\n₹ 45,210.50",
// "Clear Balance as on 31/03/2026 : 7,000.00", "Cleared Balance (INR) 7,000.00",
// and, with no label before it, "Balance as on 31-Mar-2026 : INR 8,900"
private class BalancePattern(val pattern: Regex, val score: Double, val name: String)

private val currentBalancePatternsByScore = listOf(
    Triple("closing", 0.9, "closing balance"),
    Triple("available", 0.8, "available balance"),
    Triple("current", 0.75, "current balance"),
    Triple("clear(?:ed)?", 0.7, "cleared balance"),
    Triple("ledger", 0.65, "ledger balance"),
).map { (label, score, name) ->
    BalancePattern(Regex("""\b$label\s+balance(?:\s+as\s+(?:on|of|at)\s+$DATE)?$LABEL_TO_AMOUNT$AMOUNT""", RegexOption.IGNORE_CASE), score, name)
} + BalancePattern(Regex("""\bbalance\s+as\s+(?:on|of|at)\s+$DATE$LABEL_TO_AMOUNT$AMOUNT""", RegexOption.IGNORE_CASE), 0.6, "balance as on a date")

// An IFSC code: four letters for the bank, a zero, then six characters for the branch. Group 1 = the bank.
// Matches: "SBIN0001234" (1 = "SBIN"), "UTIB0000123" (1 = "UTIB")
private val ifscCodePattern = Regex("""\b([A-Z]{4})0[A-Z0-9]{6}\b""")

private class IndianBank(val name: String, val ifscPrefix: String, val aliases: List<String> = emptyList())

private val indianBanks = listOf(
    IndianBank("State Bank of India", "SBIN", listOf("SBI")),
    IndianBank("HDFC Bank", "HDFC"),
    IndianBank("ICICI Bank", "ICIC"),
    IndianBank("Axis Bank", "UTIB"),
    IndianBank("Kotak Mahindra Bank", "KKBK", listOf("Kotak Bank")),
    IndianBank("Punjab National Bank", "PUNB", listOf("PNB")),
    IndianBank("Bank of Baroda", "BARB"),
    IndianBank("Canara Bank", "CNRB"),
    IndianBank("Union Bank of India", "UBIN"),
    IndianBank("Bank of India", "BKID"),
    IndianBank("Indian Bank", "IDIB"),
    IndianBank("Central Bank of India", "CBIN"),
    IndianBank("Indian Overseas Bank", "IOBA"),
    IndianBank("UCO Bank", "UCBA"),
    IndianBank("Bank of Maharashtra", "MAHB"),
    IndianBank("Punjab & Sind Bank", "PSIB", listOf("Punjab and Sind Bank")),
    IndianBank("IDBI Bank", "IBKL"),
    IndianBank("IndusInd Bank", "INDB"),
    IndianBank("Yes Bank", "YESB"),
    IndianBank("IDFC FIRST Bank", "IDFB", listOf("IDFC Bank")),
    IndianBank("Federal Bank", "FDRL"),
    IndianBank("South Indian Bank", "SIBL"),
    IndianBank("RBL Bank", "RATN"),
    IndianBank("Bandhan Bank", "BDBL"),
    IndianBank("AU Small Finance Bank", "AUBL"),
    IndianBank("Karur Vysya Bank", "KVBL"),
    IndianBank("City Union Bank", "CIUB"),
    IndianBank("Karnataka Bank", "KARB"),
    IndianBank("Standard Chartered", "SCBL"),
    IndianBank("HSBC", "HSBC"),
    IndianBank("Citibank", "CITI"),
    IndianBank("DBS Bank", "DBSS"),
)

/** An Indian savings account, from a statement or passbook page. Its rules are today's, ported from the app unchanged. */
internal object SavingsAccount : EstateItemDefinition("SavingsAccount") {

    // Statements lead with the bank's name; the IFSC code's bank is the fallback
    val bankName = EstateItemField(
        path = "bankName",
        pluralName = "BankNames",
        rules = listOf(
            KnownNameRule(indianBanks.associate { bank -> bank.name to listOf(bank.name) + bank.aliases }, score = 0.9, name = "bank name"),
            TextPatternRule(ifscCodePattern, score = 0.8, name = "IFSC code") { match ->
                indianBanks.find { it.ifscPrefix == match.groupValues[1] }?.name
            },
        ),
        isValid = { bankName -> indianBanks.any { it.name == bankName } },
    )

    // Indian account numbers are 9 to 18 digits; statements often mask all but the last few
    val accountNumber = EstateItemField(
        path = "account.number",
        pluralName = "AccountNumbers",
        rules = listOf(TextPatternRule(accountNumberPattern, score = 0.9, name = "account number label") { match ->
            match.groupValues[1].replace("-", "")
        }),
        isValid = { accountNumber -> accountNumber.length in 9..18 && accountNumber.count(Char::isDigit) >= 4 },
    )

    // Any amount a balance label names is a possible balance, overdrawn ones included
    val currentBalance = EstateItemField(
        path = "account.currentBalance",
        pluralName = "CurrentBalances",
        rules = currentBalancePatternsByScore.map { TextPatternRule(it.pattern, it.score, it.name, ::readBalance) },
        isValid = { true },
    )

    override val fields = listOf(bankName, accountNumber, currentBalance)
}

private fun readBalance(match: MatchResult): BigDecimal {
    val (minusSign, digits, creditOrDebit) = match.destructured
    val amount = digits.replace(",", "").toBigDecimal()
    return if (minusSign.isNotEmpty() || creditOrDebit.equals("Dr", ignoreCase = true)) amount.negate() else amount
}
