package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.recognition.rules.TextPatternRule

/** Scores by the title's best candidate alone, so tests can tell the definition's own scorer was used. */
object TitleScoreScorer : DocumentScorer {
    override fun score(fieldCandidates: List<List<FieldCandidate<*>>>): Double? = fieldCandidates.first().maxOfOrNull { it.score }
}

/** A test-only definition with a top-level field, a nested object and a nested object inside that. */
@TestamentDocumentDefinition(scorer = TitleScoreScorer::class)
object ExampleRecordDocument {

    val title = Field(listOf(TextPatternRule(Regex("""Title: (\w+)"""), score = 0.7, name = "title label") { it.groupValues[1] }))

    object Holder {

        val name = Field(listOf(TextPatternRule(Regex("""Name: (\w+)"""), score = 0.9, name = "name label") { it.groupValues[1] }))

        object Address {
            val pinCode = Field(listOf(TextPatternRule(Regex("""PIN: (\d{6})"""), score = 0.9, name = "PIN label") { it.groupValues[1].toInt() }))
        }
    }
}
