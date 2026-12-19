package com.tbd.testament.documents

import com.tbd.testament.documents.recognition.Field
import com.tbd.testament.documents.recognition.TestamentDocumentDefinition
import com.tbd.testament.documents.recognition.rules.KnownNameRule
import com.tbd.testament.documents.recognition.rules.TextPatternRule
import com.tbd.testament.documents.recognition.validators.LengthValidator
import com.tbd.testament.documents.recognition.validators.MinimumDigitsValidator
import com.tbd.testament.documents.recognition.validators.OneOfValidator
import java.math.BigDecimal

private const val DATE = """\d{1,2}[-/. ](?:\d{1,2}|[A-Za-z]{3,9})[-/. ,]+\d{2,4}"""

// Same line as the label, or the next line when the label ends with a colon
private const val LABEL_TO_AMOUNT = """[ \t]*(?:\((?:in\s+)?(?:Rs\.?|INR|₹)\))?[ \t]*(?:[:\-][ \t]*\n?)?[ \t]*(?:(?:Rs\.?|INR|₹)[ \t]*)?"""

// Groups: 1 = minus sign, 2 = digits, 3 = Cr/Dr
private const val AMOUNT = """(-)?(\d(?:[\d,]*\d)?(?:\.\d{1,2})?)(?![\d,])(?:[ \t]*(Cr|Dr)\b)?"""

private val accountNumberPattern = Regex(
    """\b(?:account|a/c|acct)\.?\s*(?:number|no\.?|num|#)\s*[:.\-]?\s*([0-9Xx*]+(?:-[0-9Xx*]+)*)""",
    RegexOption.IGNORE_CASE,
)

// Scored by preference: a closing balance is the most reliable "current" balance on a statement
private val currentBalancePatternsByScore = listOf(
    "closing" to 0.9,
    "available" to 0.8,
    "current" to 0.75,
    "clear(?:ed)?" to 0.7,
    "ledger" to 0.65,
).map { (label, score) ->
    Regex("""\b$label\s+balance(?:\s+as\s+(?:on|of|at)\s+$DATE)?$LABEL_TO_AMOUNT$AMOUNT""", RegexOption.IGNORE_CASE) to score
} + (Regex("""\bbalance\s+as\s+(?:on|of|at)\s+$DATE$LABEL_TO_AMOUNT$AMOUNT""", RegexOption.IGNORE_CASE) to 0.6)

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

/** An Indian savings account statement or passbook page. The build generates SavingsAccount, its candidate and schema from this. */
@TestamentDocumentDefinition
object SavingsAccountDocument {

    // Statements lead with the bank's name; the IFSC code's bank is the fallback
    val bankName = Field(
        rules = listOf(
            KnownNameRule(indianBanks.associate { bank -> bank.name to listOf(bank.name) + bank.aliases }, score = 0.9),
            TextPatternRule(ifscCodePattern, score = 0.8) { match -> indianBanks.find { it.ifscPrefix == match.groupValues[1] }?.name },
        ),
        validators = listOf(OneOfValidator(indianBanks.map { it.name })),
    )

    object Account {

        // Indian account numbers are 9 to 18 digits; statements often mask all but the last few
        val number = Field(
            rules = listOf(TextPatternRule(accountNumberPattern, score = 0.9) { match -> match.groupValues[1].replace("-", "") }),
            validators = listOf(LengthValidator(9..18), MinimumDigitsValidator(4)),
        )

        val currentBalance = Field(
            rules = currentBalancePatternsByScore.map { (pattern, score) -> TextPatternRule(pattern, score, ::readBalance) },
        )
    }
}

private fun readBalance(match: MatchResult): BigDecimal {
    val (minusSign, digits, creditOrDebit) = match.destructured
    val amount = digits.replace(",", "").toBigDecimal()
    return if (minusSign.isNotEmpty() || creditOrDebit.equals("Dr", ignoreCase = true)) amount.negate() else amount
}
