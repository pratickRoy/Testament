package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document
import javax.inject.Inject

/** Runs every document type's field rules. Each generated schema registers itself, so a new type changes nothing here. */
class RuleCandidateFinder @Inject constructor(
    private val schemas: Set<@JvmSuppressWildcards TestamentDocumentSchema<*>>,
    private val fieldRuleContext: FieldRuleContext,
) : TestamentDocumentCandidateFinder {

    override suspend fun find(document: Document): List<TestamentDocumentCandidate> =
        schemas.mapNotNull { schema -> findCandidate(schema, document) }

    private suspend fun findCandidate(schema: TestamentDocumentSchema<*>, document: Document): TestamentDocumentCandidate? {
        val candidatesByField = schema.fields.associate { it.field to it.field.findCandidates(document, fieldRuleContext) }
        val score = schema.scorer.score(schema.fields.map { candidatesByField.getValue(it.field) }) ?: return null
        return schema.candidateOf(FoundCandidates(candidatesByField), score)
    }
}
