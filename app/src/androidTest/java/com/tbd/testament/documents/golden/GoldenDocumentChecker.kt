package com.tbd.testament.documents.golden

import com.tbd.testament.documents.recognition.TestamentDocumentCandidate
import java.math.BigDecimal

/**
 * One thing a golden document must get right, named without personal data so the baseline can be committed,
 * e.g. `bankName / wrong value 1`. [detail] may hold the document's values.
 */
data class GoldenDocumentCheck(val kind: GoldenCheckKind, val name: String, val passed: Boolean, val detail: String)

enum class GoldenCheckKind {
    /** The app found exactly the golden document type. */
    DocumentType,

    /** A field found exactly its golden value, so the app resolves it without asking. */
    FieldValue,

    /** A field didn't find a value QA marked as wrong. */
    WrongValue,
}

/** Compares what the app recognized in a golden document with its answers, one check per thing to get right. */
class GoldenDocumentChecker {

    fun check(answers: GoldenDocumentAnswers, candidates: List<TestamentDocumentCandidate>): List<GoldenDocumentCheck> {
        val candidate = candidates.find { it.documentType.simpleName == answers.documentTypeName }
        val fieldChecks = answers.fieldAnswersByPath.flatMap { (path, answer) -> checkField(path, answer, candidate, answers.documentTypeName) }
        return listOf(checkDocumentType(answers.documentTypeName, candidates)) + fieldChecks
    }

    /** The app found exactly the expected type, or nothing when the document matches no type. */
    private fun checkDocumentType(expectedTypeName: String?, candidates: List<TestamentDocumentCandidate>): GoldenDocumentCheck {
        val foundTypeNames = candidates.map { it.documentType.simpleName }
        val expectedTypeNames = listOfNotNull(expectedTypeName)
        return GoldenDocumentCheck(
            GoldenCheckKind.DocumentType,
            "documentType",
            passed = foundTypeNames == expectedTypeNames,
            detail = "expected $expectedTypeNames, found $foundTypeNames",
        )
    }

    /** The field's value check, then one check per wrong value. */
    private fun checkField(
        path: String,
        answer: GoldenFieldAnswer,
        candidate: TestamentDocumentCandidate?,
        expectedTypeName: String?,
    ): List<GoldenDocumentCheck> {
        // Without the expected type's candidate, nothing was found for any of its fields
        val foundValues = candidate?.fieldCandidatesByPath?.get(path)?.map { it.value }
        val notFoundDetail = if (candidate == null) "not recognized as $expectedTypeName" else "no field $path"
        val wrongValueChecks = answer.wrongValues.mapIndexed { index, wrongValue ->
            checkWrongValue("$path / wrong value ${index + 1}", wrongValue, foundValues, notFoundDetail)
        }
        return listOf(checkValue(path, answer.value, foundValues, notFoundDetail)) + wrongValueChecks
    }

    /** Exactly the right value, so the app resolves it without asking; nothing when it isn't on the document. */
    private fun checkValue(checkName: String, expectedValue: String?, foundValues: List<Any>?, notFoundDetail: String): GoldenDocumentCheck {
        if (foundValues == null) return GoldenDocumentCheck(GoldenCheckKind.FieldValue, checkName, passed = false, detail = notFoundDetail)
        val passed = when (expectedValue) {
            null -> foundValues.isEmpty()
            else -> foundValues.size == 1 && isSameValue(foundValues.single(), expectedValue)
        }
        return GoldenDocumentCheck(GoldenCheckKind.FieldValue, checkName, passed, detail = "expected ${expectedValue ?: "nothing"}, found $foundValues")
    }

    /** The wrong value isn't among the values found. */
    private fun checkWrongValue(checkName: String, wrongValue: String, foundValues: List<Any>?, notFoundDetail: String): GoldenDocumentCheck {
        if (foundValues == null) return GoldenDocumentCheck(GoldenCheckKind.WrongValue, checkName, passed = false, detail = notFoundDetail)
        return GoldenDocumentCheck(
            GoldenCheckKind.WrongValue,
            checkName,
            passed = foundValues.none { isSameValue(it, wrongValue) },
            detail = "must not find $wrongValue, found $foundValues",
        )
    }

    // Amounts compare by value, so "1250.50" matches 1250.500
    private fun isSameValue(foundValue: Any, answerValue: String): Boolean =
        if (foundValue is BigDecimal) answerValue.toBigDecimalOrNull()?.compareTo(foundValue) == 0 else foundValue.toString() == answerValue
}
