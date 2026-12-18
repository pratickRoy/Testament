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

private class IndianBank(val name: String, val ifscPrefix: String, aliases: List<String> = emptyList()) {
    val namePatterns = (listOf(name) + aliases).map { alias ->
        val words = alias.split(' ').joinToString("""\s+""") { Regex.escape(it) }
        Regex("""(?<![A-Za-z])$words(?![A-Za-z])""", RegexOption.IGNORE_CASE)
    }
}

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

/** Recognizes an Indian savings account statement or passbook page. Every field must be found. */
object SavingsAccountRecognizer : DocumentRecognizer {

    // Text rules only for now; layout rules can use document.pages
    override fun recognize(document: Document): SavingsAccount? {
        val text = document.text
        if (!savingsAccountPattern.containsMatchIn(text)) return null
        return SavingsAccount(
            bankName = findBankName(text) ?: return null,
            accountNumber = findAccountNumber(text) ?: return null,
            currentBalance = findCurrentBalance(text) ?: return null,
        )
    }

    /** The bank named earliest in the text (statements lead with it), falling back to the IFSC code's bank. */
    private fun findBankName(document: String): String? {
        val nameMatches = indianBanks.flatMap { bank ->
            bank.namePatterns.flatMap { pattern -> pattern.findAll(document).map { bank to it.range } }
        }
        // "Bank of India" inside "State Bank of India" is not a separate mention
        val standaloneMatches = nameMatches.filterNot { (_, range) ->
            nameMatches.any { (_, other) -> other != range && other.first <= range.first && range.last <= other.last }
        }
        standaloneMatches.minByOrNull { (_, range) -> range.first }?.let { (bank, _) -> return bank.name }

        return ifscCodePattern.findAll(document)
            .firstNotNullOfOrNull { match -> indianBanks.find { it.ifscPrefix == match.groupValues[1] } }
            ?.name
    }

    /** Indian account numbers are 9 to 18 digits; statements often mask all but the last few. */
    private fun findAccountNumber(document: String): String? =
        accountNumberPattern.findAll(document)
            .map { it.groupValues[1].replace("-", "") }
            .firstOrNull { candidate -> candidate.length in 9..18 && candidate.count(Char::isDigit) >= 4 }

    private fun findCurrentBalance(document: String): BigDecimal? =
        currentBalancePatterns.firstNotNullOfOrNull { pattern ->
            pattern.find(document)?.let { match ->
                val (minusSign, digits, creditOrDebit) = match.destructured
                val amount = digits.replace(",", "").toBigDecimal()
                if (minusSign.isNotEmpty() || creditOrDebit.equals("Dr", ignoreCase = true)) amount.negate() else amount
            }
        }
}
