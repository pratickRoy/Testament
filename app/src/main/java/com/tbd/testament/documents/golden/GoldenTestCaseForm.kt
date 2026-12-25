package com.tbd.testament.documents.golden

import com.tbd.testament.documents.recognition.FieldCandidate
import com.tbd.testament.documents.recognition.TestamentDocument
import com.tbd.testament.documents.recognition.TestamentDocumentCandidate
import com.tbd.testament.documents.recognition.TestamentDocumentSchema
import java.math.BigDecimal

/**
 * The answers QA is filling in for a document the app just read: which type it truly is, and each of that type's
 * fields. Only QA's truth leaves the form; the options are there to choose from.
 *
 * @property documentTypes every type QA can choose from
 * @property documentType the chosen type, or null for "none of these"
 */
data class GoldenTestCaseForm(
    val documentTypes: List<Class<out TestamentDocument>>,
    val documentType: Class<out TestamentDocument>?,
    val fields: List<GoldenFieldForm>,
) {
    /** Every field has an answer: a typed value can't be blank. */
    val isComplete: Boolean get() = fields.all { it.isComplete }

    // The answers name the type, since they're stored as JSON
    fun toAnswers() = GoldenDocumentAnswers(documentType?.simpleName, fields.associate { it.path to it.value })

    companion object {

        /**
         * The form for [documentType]'s fields. Each field offers what the app found for it, strongest first and
         * the first chosen, even when the type's scorer rejected it; a field with no option starts on a blank typed
         * value.
         *
         * @param candidates every type the finders tried, rejected ones included
         */
        fun of(
            schemasByDocumentType: Map<Class<*>, TestamentDocumentSchema<*>>,
            candidates: List<TestamentDocumentCandidate>,
            documentType: Class<out TestamentDocument>?,
        ): GoldenTestCaseForm {
            val schema = documentType?.let { schemasByDocumentType[it] }
            val candidate = candidates.find { it.documentType == documentType }
            val fields = schema?.fields.orEmpty().map { schemaField ->
                val options = candidate?.fieldCandidatesByPath?.get(schemaField.path).orEmpty().map { GoldenFieldOption.of(it) }
                val choice = options.firstOrNull()?.let { GoldenFieldChoice.FoundValue(it.value) } ?: GoldenFieldChoice.TypedValue("")
                GoldenFieldForm(schemaField.path, options, choice)
            }
            // Hilt keys the schemas by plain Class; each key is a document type, which asSubclass checks
            val documentTypes = schemasByDocumentType.keys.map { it.asSubclass(TestamentDocument::class.java) }.sortedBy { it.simpleName }
            return GoldenTestCaseForm(documentTypes, documentType, fields)
        }
    }
}

/** One field: the options the app found for it, and QA's choice. */
data class GoldenFieldForm(val path: String, val options: List<GoldenFieldOption>, val choice: GoldenFieldChoice) {

    val isComplete: Boolean get() = choice !is GoldenFieldChoice.TypedValue || choice.value.isNotBlank()

    /** QA's value, or null when the field isn't on the document. */
    val value: String?
        get() = when (choice) {
            is GoldenFieldChoice.FoundValue -> choice.value
            is GoldenFieldChoice.TypedValue -> choice.value.trim()
            GoldenFieldChoice.NotOnDocument -> null
        }
}

/**
 * A value the app found, as QA sees it: its text, its score, and the names of the rules that found it.
 */
data class GoldenFieldOption(val value: String, val score: Double, val ruleNames: List<String>) {

    companion object {
        fun of(candidate: FieldCandidate<*>) = GoldenFieldOption(textOf(candidate.value), candidate.score, candidate.foundBy.map { it.ruleName })

        // Amounts as plain digits, e.g. 1250.50 rather than 1.2505E+3, so answers compare by value
        private fun textOf(value: Any): String = if (value is BigDecimal) value.toPlainString() else value.toString()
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
