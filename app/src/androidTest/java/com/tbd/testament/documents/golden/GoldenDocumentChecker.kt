package com.tbd.testament.documents.golden

import com.tbd.testament.documents.recognition.TestamentDocumentCandidate
import java.math.BigDecimal

/**
 * One thing a golden document must get right, named without personal data so known failures can be committed,
 * e.g. `idfc-first-savings-2026-12 / bankName / wrong value 1`. [detail] may hold the document's values.
 */
data class GoldenDocumentCheck(val name: String, val passed: Boolean, val detail: String)

/** Compares what the app recognized in a golden document with its answers, one check per thing to get right. */
class GoldenDocumentChecker {

    fun check(caseName: String, answers: GoldenDocumentAnswers, candidates: List<TestamentDocumentCandidate>): List<GoldenDocumentCheck> {
        val foundTypeNames = candidates.map { it.documentType.simpleName }
        val expectedTypeNames = listOfNotNull(answers.documentTypeName)
        val documentTypeCheck = GoldenDocumentCheck(
            "$caseName / documentType",
            passed = foundTypeNames == expectedTypeNames,
            detail = "expected $expectedTypeNames, found $foundTypeNames",
        )
        val candidate = candidates.find { it.documentType.simpleName == answers.documentTypeName }
        val fieldChecks = answers.fieldAnswersByPath.flatMap { (path, answer) ->
            // Without the expected type's candidate, nothing was found for any of its fields
            val foundValues = candidate?.fieldCandidatesByPath?.get(path)?.map { it.value }
            val notFoundDetail = if (candidate == null) "not recognized as ${answers.documentTypeName}" else "no field $path"
            val valueCheck = GoldenDocumentCheck(
                "$caseName / $path",
                passed = foundValues != null && when (answer.value) {
                    null -> foundValues.isEmpty()
                    // One value, so the app resolves it without asking
                    else -> foundValues.size == 1 && isSameValue(foundValues.single(), answer.value)
                },
                detail = if (foundValues == null) notFoundDetail else "expected ${answer.value ?: "nothing"}, found $foundValues",
            )
            val wrongValueChecks = answer.wrongValues.mapIndexed { index, wrongValue ->
                GoldenDocumentCheck(
                    "$caseName / $path / wrong value ${index + 1}",
                    passed = foundValues != null && foundValues.none { isSameValue(it, wrongValue) },
                    detail = if (foundValues == null) notFoundDetail else "must not find $wrongValue, found $foundValues",
                )
            }
            listOf(valueCheck) + wrongValueChecks
        }
        return listOf(documentTypeCheck) + fieldChecks
    }

    // Amounts compare by value, so "1250.50" matches 1250.500
    private fun isSameValue(foundValue: Any, answerValue: String): Boolean =
        if (foundValue is BigDecimal) answerValue.toBigDecimalOrNull()?.compareTo(foundValue) == 0 else foundValue.toString() == answerValue
}
