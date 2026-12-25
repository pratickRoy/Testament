package com.tbd.testament.documents.golden

import com.tbd.testament.documents.recognition.FieldCandidate

/**
 * Writes a golden document's diagnosis for a person fixing rules: each outcome, and every option with its score and
 * the rules that found it. Holds the document's values, so it only goes to the local test report and log. Lines
 * under a case start with `|`, since the test result trims leading spaces.
 *
 * ```
 * idfc-first-savings-2026-12: FAILS
 * | document type: Missed, expected SavingsAccount
 * |   SavingsAccount  rejected by its scorer
 * | bankName: RightButAsks, expected IDFC FIRST Bank
 * |   1. IDFC FIRST Bank  0.9  bank name 0.9, IFSC code 0.8
 * |   2. Canara Bank  0.8  IFSC code 0.8
 * ```
 */
object GoldenDocumentReportWriter {

    fun write(caseName: String, diagnosis: GoldenDocumentDiagnosis): String = buildString {
        appendLine("$caseName: ${if (diagnosis.passes) "resolves" else "FAILS"}")
        appendDocumentType(diagnosis)
        diagnosis.fieldDiagnoses.forEach { appendField(it) }
    }

    private fun StringBuilder.appendDocumentType(diagnosis: GoldenDocumentDiagnosis) {
        appendLine("| document type: ${diagnosis.outcome}, expected ${diagnosis.expectedTypeName ?: "none"}")
        diagnosis.documentTypeCandidates.forEach { candidate ->
            val score = candidate.score?.let { "score ${formatScore(it)}" } ?: "rejected by its scorer"
            appendLine("|   ${candidate.documentTypeName}  $score${if (candidate.picked) "  picked" else ""}")
        }
    }

    private fun StringBuilder.appendField(field: GoldenFieldDiagnosis) {
        val expected = if (field.outcome == GoldenFieldOutcome.Unanswered) "" else ", expected ${field.expectedValue ?: "nothing"}"
        appendLine("| ${field.path}: ${field.outcome}$expected")
        if (field.options.isEmpty() && field.outcome != GoldenFieldOutcome.CorrectlyEmpty) appendLine("|   no options")
        field.options.forEachIndexed { index, option -> appendLine("|   ${index + 1}. ${describeOption(option)}") }
    }

    private fun describeOption(option: FieldCandidate<*>): String {
        val foundBy = option.foundBy.joinToString { "${it.ruleName} ${formatScore(it.score)}" }.ifEmpty { "no rule named" }
        return "${option.value}  ${formatScore(option.score)}  $foundBy"
    }

    private fun formatScore(score: Double) = "%.2f".format(score).trimEnd('0').trimEnd('.')
}
