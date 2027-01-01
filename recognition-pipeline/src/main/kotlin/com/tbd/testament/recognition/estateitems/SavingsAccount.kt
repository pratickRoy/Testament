package com.tbd.testament.recognition.estateitems

import com.tbd.testament.recognition.rules.TextPatternRule
import com.tbd.testament.recognition.rules.TitledNameRule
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
    Triple("closing", 0.9, "labelled closing balance"),
    Triple("available", 0.8, "labelled available balance"),
    Triple("current", 0.75, "labelled current balance"),
    Triple("clear(?:ed)?", 0.7, "labelled cleared balance"),
    Triple("ledger", 0.65, "labelled ledger balance"),
).map { (label, score, name) ->
    BalancePattern(
        Regex(
            """\b$label\s+balance(?:\s+as\s+(?:on|of|at)\s+$DATE)?$LABEL_TO_AMOUNT$AMOUNT""",
            RegexOption.IGNORE_CASE,
        ),
        score,
        name,
    )
} + BalancePattern(
    Regex(
        """\bbalance\s+as\s+(?:on|of|at)\s+$DATE$LABEL_TO_AMOUNT$AMOUNT""",
        RegexOption.IGNORE_CASE,
    ),
    0.6,
    "labelled balance as on a date",
)

// The account's IFSC code after its label: four letters for the bank, a zero, then six characters for the branch.
// The label may follow "RTGS/NEFT" with or without a space, and the code may run into the next label, as on HDFC
// statements. Codes without a label are other banks' in transactions, so they don't count. Group 1 = the bank.
// Matches: "IFSC: SBIN0001234" (1 = "SBIN"), "IFSC Code: UTIB0000123", "RTGS/NEFT IFSC :HDFC0001234MICR :400240001"
private val labelledIfscCodePattern = Regex(
    """(?:(?<![A-Za-z])|(?<=NEFT))IFSC(?:\s+Code)?\s*[:\-]?\s*([A-Z]{4})0[A-Z0-9]{6}""",
)

// TODO: Update to docs/requirements/Project-V1-bank-accounts-and-deposits.html: the balance's "as of" date and joint
//  holders.
// Characters statements use in place of the hidden digits of a masked account number
private val MASK_CHARACTERS = setOf('X', 'x', '*')

// The value after an account label, full or masked; each account number field keeps only its own kind
private val labelledAccountNumberRule = TextPatternRule(
    accountNumberPattern,
    score = 0.9,
    name = "labelled account number",
    { match -> match.groupValues[1].replace("-", "") },
)

// The account type after its label, its first word read as the kind of account. Group 1 = that word.
// Matches: "Account Type: Savings Account" (1 = "Savings"), "ACCOUNT TYPE Savings Account",
// "Account Type SAVINGS - RESIDENT(101)" (1 = "SAVINGS"), "Account Type: Current Account" (1 = "Current")
private val labelledAccountTypePattern = Regex("""\bAccount\s+Type\s*[:\-]?\s*([A-Za-z]+)""", RegexOption.IGNORE_CASE)

// The kinds of account a statement states, by the word it uses
private val ACCOUNT_TYPES_BY_WORD = mapOf("savings" to "Savings", "current" to "Current")

/** An Indian savings account, from a statement or passbook page. */
internal object SavingsAccount : EstateItemDefinition("SavingsAccount") {

    // The labelled IFSC code names the bank: every golden statement prints it, while bank names in the text also
    // belong to the other side of transactions
    val bankName = EstateItemField(
        path = "bankName",
        pluralName = "BankNames",
        rules = listOf(
            TextPatternRule(
                labelledIfscCodePattern,
                score = 0.9,
                name = "labelled IFSC code",
                { match -> IndianBankNames.byBankCode(match.groupValues[1]) }
            )
        ),
        // The only rule takes its names from the IFSC dataset, so every name it finds is a real bank
        isValid = { true },
    )

    // Indian account numbers are 9 to 18 digits. Only a complete one counts here: a masked number goes to
    // partialAccountNumber, per the requirements
    val accountNumber = EstateItemField(
        path = "account.number",
        pluralName = "AccountNumbers",
        rules = listOf(labelledAccountNumberRule),
        isValid = { accountNumber -> accountNumber.length in 9..18 && accountNumber.all(Char::isDigit) },
    )

    // A masked account number as printed, e.g. "XXXXXXXX4321": it identifies the account but can't stand in for the
    // full number, so the app can ask for that
    val partialAccountNumber = EstateItemField(
        path = "account.partialNumber",
        pluralName = "PartialAccountNumbers",
        rules = listOf(labelledAccountNumberRule),
        isValid = { partialNumber ->
            partialNumber.any { it in MASK_CHARACTERS } && partialNumber.count(Char::isDigit) >= 4
        },
    )

    // Both golden statements print the holder right after a title, "Mr." on IDFC and "MR" on HDFC; other names on
    // them, in transactions or the nominee's, don't have a title of their own
    val holderName = EstateItemField(
        path = "account.holderName",
        pluralName = "HolderNames",
        rules = listOf(TitledNameRule(score = 0.9)),
        isValid = { holderName -> holderName.any(Char::isLetter) && holderName.none(Char::isDigit) },
    )

    // A savings account needs its type stated: both golden statements print it after an "Account Type" label, and the
    // requirements don't classify an account without explicit evidence. Other types, e.g. current, are found but fail
    // the check, so the logs say why a statement isn't a savings account
    val accountType = EstateItemField(
        path = "account.type",
        pluralName = "AccountTypes",
        rules = listOf(
            TextPatternRule(
                labelledAccountTypePattern,
                score = 0.9,
                name = "labelled account type",
                { match -> ACCOUNT_TYPES_BY_WORD[match.groupValues[1].lowercase()] },
            ),
        ),
        isValid = { accountType -> accountType == "Savings" },
    )

    // Any amount a balance label names is a possible balance, overdrawn ones included. Optional: the requirements treat
    // it as a voluntary snapshot, so a statement without a readable balance is still a savings account
    val currentBalance = EstateItemField(
        path = "account.currentBalance",
        pluralName = "CurrentBalances",
        rules = currentBalancePatternsByScore.map { TextPatternRule(it.pattern, it.score, it.name, ::readBalance) },
        isValid = { true },
    )

    override val fields = listOf(bankName, accountNumber, partialAccountNumber, holderName, accountType, currentBalance)

    // The requirements' complete savings account is bank, holder and full number; a masked number alone still makes a
    // savings account, saved with a reminder for the full number. Its type must be stated. The balance is optional
    override val requiredFields = listOf(bankName, holderName, accountNumber or partialAccountNumber, accountType)
}

private fun readBalance(match: MatchResult): BigDecimal {
    val (minusSign, digits, creditOrDebit) = match.destructured
    val amount = digits.replace(",", "").toBigDecimal()
    return if (minusSign.isNotEmpty() || creditOrDebit.equals("Dr", ignoreCase = true)) amount.negate() else amount
}
