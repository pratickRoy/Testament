package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Runs every document type's field rules. Each generated schema registers itself under its document type,
 * so a new type changes nothing here.
 */
class RuleCandidateFinder @Inject constructor(
    private val schemasByDocumentType: @JvmSuppressWildcards Map<Class<*>, TestamentDocumentSchema<*>>,
) : TestamentDocumentCandidateFinder {

    // Rules run regexes over the whole text, so keep them off the main thread
    override suspend fun find(document: Document): List<TestamentDocumentCandidate> = withContext(Dispatchers.Default) {
        schemasByDocumentType.values.mapNotNull { schema -> findCandidate(schema, document) }
    }

    /** The schema's candidate, or null when its scorer rejects what the fields found. */
    private fun findCandidate(schema: TestamentDocumentSchema<*>, document: Document): TestamentDocumentCandidate? {
        val candidatesByField = schema.fields.associate { it.field to it.field.findCandidates(document) }
        val score = schema.scorer.score(schema.fields.map { candidatesByField.getValue(it.field) }) ?: return null
        return schema.candidateOf(FoundCandidates(candidatesByField), score)
    }
}
