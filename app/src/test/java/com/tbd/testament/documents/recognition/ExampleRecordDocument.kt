package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.recognition.rules.TextPatternRule

/** A test-only definition with a top-level field, a nested object and a nested object inside that. */
@TestamentDocumentDefinition
object ExampleRecordDocument {

    val title = Field(listOf(TextPatternRule(Regex("""Title: (\w+)"""), score = 0.7) { it.groupValues[1] }))

    object Holder {

        val name = Field(listOf(TextPatternRule(Regex("""Name: (\w+)"""), score = 0.9) { it.groupValues[1] }))

        object Address {
            val pinCode = Field(listOf(TextPatternRule(Regex("""PIN: (\d{6})"""), score = 0.9) { it.groupValues[1].toInt() }))
        }
    }
}
