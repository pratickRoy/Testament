package com.tbd.testament.documents.golden

import com.tbd.testament.documents.recognition.TestamentDocumentCandidate
import com.tbd.testament.documents.recognition.TestamentDocumentSchema
import java.math.BigDecimal

/**
 * The answers QA is filling in for a document the app just read: which type it is, and each of that type's fields.
 *
 * @property documentTypeNames every type QA can choose from
 * @property documentTypeName the chosen type, or null for "none of these"
 */
data class GoldenTestCaseForm(
    val documentTypeNames: List<String>,
    val documentTypeName: String?,
    val fields: List<GoldenFieldForm>,
) {
    /** Every field has an answer: a typed value can't be blank. */
    val isComplete: Boolean get() = fields.all { it.isComplete }

    fun toAnswers() = GoldenDocumentAnswers(documentTypeName, fields.associate { it.path to it.toAnswer() })

    companion object {

        /**
         * The form for [documentTypeName]'s fields, each with the values the app found for it and the first one
         * chosen; a field with none starts on a blank typed value.
         */
        fun of(
            schemasByDocumentType: Map<Class<*>, TestamentDocumentSchema<*>>,
            candidates: List<TestamentDocumentCandidate>,
            documentTypeName: String?,
        ): GoldenTestCaseForm {
            val schema = schemasByDocumentType.entries.find { it.key.simpleName == documentTypeName }?.value
            val candidate = candidates.find { it.documentType.simpleName == documentTypeName }
            val fields = schema?.fields.orEmpty().map { schemaField ->
                val foundValues = candidate?.fieldCandidatesByPath?.get(schemaField.path).orEmpty().map { textOf(it.value) }
                val choice = foundValues.firstOrNull()?.let { GoldenFieldChoice.FoundValue(it) } ?: GoldenFieldChoice.TypedValue("")
                GoldenFieldForm(schemaField.path, foundValues, choice)
            }
            return GoldenTestCaseForm(schemasByDocumentType.keys.map { it.simpleName }.sorted(), documentTypeName, fields)
        }

        // Amounts as plain digits, e.g. 1250.50 rather than 1.2505E+3, so answers compare by value
        private fun textOf(value: Any): String = if (value is BigDecimal) value.toPlainString() else value.toString()
    }
}

/** One field: the values the app found for it, and QA's choice. */
data class GoldenFieldForm(val path: String, val foundValues: List<String>, val choice: GoldenFieldChoice) {

    val isComplete: Boolean get() = choice !is GoldenFieldChoice.TypedValue || choice.value.isNotBlank()

    /** QA's value, with every other value the app found recorded as wrong. */
    fun toAnswer(): GoldenFieldAnswer {
        val value = when (choice) {
            is GoldenFieldChoice.FoundValue -> choice.value
            is GoldenFieldChoice.TypedValue -> choice.value.trim()
            GoldenFieldChoice.NotOnDocument -> null
        }
        return GoldenFieldAnswer(value, wrongValues = foundValues.filter { it != value })
    }
}

sealed interface GoldenFieldChoice {

    /** One of the values the app found is right. */
    data class FoundValue(val value: String) : GoldenFieldChoice

    /** The right value is something the app didn't find. */
    data class TypedValue(val value: String) : GoldenFieldChoice

    /** The field isn't on this document. */
    data object NotOnDocument : GoldenFieldChoice
}
