package com.tbd.testament.documents

import java.math.BigDecimal

private const val DATE = """\d{1,2}[-/. ](?:\d{1,2}|[A-Za-z]{3,9})[-/. ,]+\d{2,4}"""

// Same line as the label, or the next line when the label ends with a colon
private const val LABEL_TO_AMOUNT = """[ \t]*(?:\((?:in\s+)?(?:Rs\.?|INR|₹)\))?[ \t]*(?:[:\-][ \t]*\n?)?[ \t]*(?:(?:Rs\.?|INR|₹)[ \t]*)?"""

// Groups: 1 = minus sign, 2 = digits, 3 = Cr/Dr
private const val AMOUNT = """(-)?(\d(?:[\d,]*\d)?(?:\.\d{1,2})?)(?![\d,])(?:[ \t]*(Cr|Dr)\b)?"""

private val savingsAccountPattern = Regex("""\bsavings?\b|\bSB\s*A/?c\b""", RegexOption.IGNORE_CASE)

private val accountNumberPattern = Regex(
    """\b(?:account|a/c|acct)\.?\s*(?:number|no\.?|num|#)\s*[:.\-]?\s*([0-9Xx*]+(?:-[0-9Xx*]+)*)""",
    RegexOption.IGNORE_CASE,
)

// Ordered by preference: a closing balance is the most reliable "current" balance on a statement
private val currentBalancePatterns =
    listOf("closing", "available", "current", "clear(?:ed)?", "ledger").map { label ->
        Regex("""\b$label\s+balance(?:\s+as\s+(?:on|of|at)\s+$DATE)?$LABEL_TO_AMOUNT$AMOUNT""", RegexOption.IGNORE_CASE)
    } + Regex("""\bbalance\s+as\s+(?:on|of|at)\s+$DATE$LABEL_TO_AMOUNT$AMOUNT""", RegexOption.IGNORE_CASE)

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

/** An Indian savings account statement or passbook page. */
object SavingsAccountType : DocumentType<SavingsAccount> {

    // Statements lead with the bank's name; the IFSC code's bank is the fallback
    val bankName = DocumentField(
        "bankName",
        listOf(
            KnownNameRule(indianBanks.associate { bank -> bank.name to listOf(bank.name) + bank.aliases }),
            TextPatternRule(ifscCodePattern) { match -> indianBanks.find { it.ifscPrefix == match.groupValues[1] }?.name },
        )
    )

    // Indian account numbers are 9 to 18 digits; statements often mask all but the last few
    val accountNumber = DocumentField(
        "accountNumber",
        listOf(
            TextPatternRule(accountNumberPattern) { match ->
                match.groupValues[1].replace("-", "")
                    .takeIf { candidate -> candidate.length in 9..18 && candidate.count(Char::isDigit) >= 4 }
            },
        )
    )

    val currentBalance = DocumentField("currentBalance", currentBalancePatterns.map { TextPatternRule(it, ::readBalance) })

    override val identifyingRules = listOf(TextPatternRule(savingsAccountPattern) { it.value })

    override val fields = listOf(bankName, accountNumber, currentBalance)

    override fun create(foundValues: FoundValues) = SavingsAccount(
        bankName = foundValues[bankName],
        accountNumber = foundValues[accountNumber],
        currentBalance = foundValues[currentBalance],
    )

    private fun readBalance(match: MatchResult): BigDecimal {
        val (minusSign, digits, creditOrDebit) = match.destructured
        val amount = digits.replace(",", "").toBigDecimal()
        return if (minusSign.isNotEmpty() || creditOrDebit.equals("Dr", ignoreCase = true)) amount.negate() else amount
    }
}
