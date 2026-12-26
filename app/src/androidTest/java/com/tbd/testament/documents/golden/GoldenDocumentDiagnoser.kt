package com.tbd.testament.documents.golden

import com.tbd.testament.documents.recognition.FieldCandidate
import com.tbd.testament.documents.recognition.TestamentDocumentCandidate
import java.math.BigDecimal

/** How the app's choice of document type compares with the golden type. */
enum class GoldenDocumentOutcome(val passes: Boolean) {
    /** The app picked exactly the golden type. */
    Recognized(passes = true),

    /** The document matches no type, and the app picked none. */
    CorrectlyUnrecognized(passes = true),

    /** The golden type is among several the app picked, so it asks the user. */
    RightButAsks(passes = false),

    /** The app picked only other types. */
    WrongType(passes = false),

    /** The app picked nothing, though the document has a type. */
    Missed(passes = false),

    /** The app picked a type, though the document matches none. */
    Invented(passes = false),
}

/** How a field's options compare with its golden value. */
enum class GoldenFieldOutcome(val passes: Boolean) {
    /** The only option is the golden value. */
    Correct(passes = true),

    /** The field isn't on the document, and there's no option. */
    CorrectlyEmpty(passes = true),

    /** The golden value is the top option, but there are others, so the app asks the user. */
    RightButAsks(passes = false),

    /** The golden value is an option, but not the top one. */
    RankedWrong(passes = false),

    /** No option is the golden value. */
    Wrong(passes = false),

    /** No option, though the field is on the document. */
    Missed(passes = false),

    /** An option, though the field isn't on the document. */
    Invented(passes = false),

    /** The document type has this field, but the answers don't; the answers need it added. */
    Unanswered(passes = false),

    /** The answers have this field, but the document type doesn't; it was renamed or removed. */
    NotInSchema(passes = false),
}

/**
 * One document type the finders tried: the score its scorer gave, null when it rejected the type, and whether the
 * recognizer picked it. The engine's view; the golden type is in the answers.
 */
data class DocumentTypeCandidate(val documentTypeName: String, val score: Double?, val picked: Boolean)

data class GoldenFieldDiagnosis(
    val path: String,
    val expectedValue: String?,
    val outcome: GoldenFieldOutcome,
    val options: List<FieldCandidate<*>>,
)

data class GoldenDocumentDiagnosis(
    val expectedTypeName: String?,
    val outcome: GoldenDocumentOutcome,
    val documentTypeCandidates: List<DocumentTypeCandidate>,
    val fieldDiagnoses: List<GoldenFieldDiagnosis>,
) {
    /** The app resolves the whole document without asking: the right type and every field right. */
    val passes get() = outcome.passes && fieldDiagnoses.all { it.outcome.passes }
}

/**
 * Compares what the app found in a golden document with its answers. Fields are diagnosed from the golden type's
 * candidate even when its scorer rejected it, so a field that was found shows as found.
 */
class GoldenDocumentDiagnoser {

    /**
     * [pickedCandidates] are what the recognizer chose; [everyCandidate] is every type the finders tried, rejected
     * ones included.
     */
    fun diagnose(
        answers: GoldenDocumentAnswers,
        pickedCandidates: List<TestamentDocumentCandidate>,
        everyCandidate: List<TestamentDocumentCandidate>,
    ): GoldenDocumentDiagnosis {
        val expectedCandidate = everyCandidate.find { it.documentType.simpleName == answers.documentTypeName }
        return GoldenDocumentDiagnosis(
            expectedTypeName = answers.documentTypeName,
            outcome = documentOutcome(answers.documentTypeName, pickedCandidates.map { it.documentType.simpleName }),
            documentTypeCandidates = everyCandidate.map { DocumentTypeCandidate(it.documentType.simpleName, it.score, picked = it in pickedCandidates) },
            fieldDiagnoses = fieldDiagnoses(answers.fieldValuesByPath, expectedCandidate?.fieldCandidatesByPath.orEmpty()),
        )
    }

    private fun documentOutcome(expectedTypeName: String?, pickedTypeNames: List<String>): GoldenDocumentOutcome = when {
        expectedTypeName == null -> if (pickedTypeNames.isEmpty()) GoldenDocumentOutcome.CorrectlyUnrecognized else GoldenDocumentOutcome.Invented
        pickedTypeNames.isEmpty() -> GoldenDocumentOutcome.Missed
        pickedTypeNames == listOf(expectedTypeName) -> GoldenDocumentOutcome.Recognized
        expectedTypeName in pickedTypeNames -> GoldenDocumentOutcome.RightButAsks
        else -> GoldenDocumentOutcome.WrongType
    }

    /** Every answered field in the answers' order, then any field of the type the answers leave out. */
    private fun fieldDiagnoses(
        expectedValuesByPath: Map<String, String?>,
        optionsByPath: Map<String, List<FieldCandidate<*>>>,
    ): List<GoldenFieldDiagnosis> {
        val answered = expectedValuesByPath.map { (path, expectedValue) ->
            val options = optionsByPath[path]
            val outcome = if (options == null) GoldenFieldOutcome.NotInSchema else fieldOutcome(expectedValue, options)
            GoldenFieldDiagnosis(path, expectedValue, outcome, options.orEmpty())
        }
        val unanswered = (optionsByPath - expectedValuesByPath.keys).map { (path, options) ->
            GoldenFieldDiagnosis(path, expectedValue = null, GoldenFieldOutcome.Unanswered, options)
        }
        return answered + unanswered
    }

    /** [options] are strongest first, as the field lists them. */
    private fun fieldOutcome(expectedValue: String?, options: List<FieldCandidate<*>>): GoldenFieldOutcome {
        if (expectedValue == null) return if (options.isEmpty()) GoldenFieldOutcome.CorrectlyEmpty else GoldenFieldOutcome.Invented
        val expectedIndex = options.indexOfFirst { isSameValue(it.value, expectedValue) }
        return when {
            options.isEmpty() -> GoldenFieldOutcome.Missed
            expectedIndex == -1 -> GoldenFieldOutcome.Wrong
            expectedIndex > 0 -> GoldenFieldOutcome.RankedWrong
            options.size > 1 -> GoldenFieldOutcome.RightButAsks
            else -> GoldenFieldOutcome.Correct
        }
    }

    // Amounts compare by value, and QA may type them as the document prints them, so "1,250.50" and the Indian
    // "1,00,000.00" match 1250.500 and 100000
    private fun isSameValue(foundValue: Any, answerValue: String): Boolean =
        if (foundValue is BigDecimal) answerValue.replace(",", "").trim().toBigDecimalOrNull()?.compareTo(foundValue) == 0
        else foundValue.toString() == answerValue
}
