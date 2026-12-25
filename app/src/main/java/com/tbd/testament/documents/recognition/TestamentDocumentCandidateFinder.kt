package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document

/** One way of finding which document types a document might be, e.g. with each type's field rules. */
interface TestamentDocumentCandidateFinder {

    /** A candidate for every document type tried, the ones its scorer rejected included, with a null score. */
    suspend fun find(document: Document): List<TestamentDocumentCandidate>
}
