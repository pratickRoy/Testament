package com.tbd.testament.documents.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentScorerTest {

    @Test
    fun fullMatchScorerAddsUpEachFieldsBestScore() {
        val fieldCandidates = listOf(listOf(FieldCandidate(1, 0.5), FieldCandidate(2, 0.75)), listOf(FieldCandidate(3, 0.25)))

        assertEquals(1.0, FullMatchScorer.score(fieldCandidates))
    }

    @Test
    fun fullMatchScorerRejectsAFieldWithNoCandidates() {
        assertNull(FullMatchScorer.score(listOf(listOf(FieldCandidate(1, 0.5)), emptyList())))
    }

    @Test
    fun fullMatchScorerRejectsAFieldWhoseBestScoreIsZero() {
        assertNull(FullMatchScorer.score(listOf(listOf(FieldCandidate(1, 0.5)), listOf(FieldCandidate(2, 0.0)))))
    }

    @Test
    fun strongerEvidenceOnFewerFieldsCanBeatWeakerEvidenceOnMore() {
        val threeStrongFields = List(3) { listOf(FieldCandidate(it, 0.9)) }
        val fourWeakFields = List(4) { listOf(FieldCandidate(it, 0.3)) }

        assertEquals(true, FullMatchScorer.score(threeStrongFields)!! > FullMatchScorer.score(fourWeakFields)!!)
    }
}
