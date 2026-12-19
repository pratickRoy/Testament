package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.SavingsAccount
import com.tbd.testament.documents.SavingsAccountCandidate
import com.tbd.testament.documents.SavingsAccountSchema
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class RuleCandidateFinderTest {

    private val finder = RuleCandidateFinder(
        mapOf(ExampleRecord::class.java to ExampleRecordSchema, SavingsAccount::class.java to SavingsAccountSchema)
    )

    private fun find(vararg lines: String) = runBlocking { finder.find(documentOfLines(*lines)) }

    @Test
    fun findsACandidateForEveryTypeThatMatches() {
        val candidates = find("Title: Statement", "Axis Bank", "Account No: 912010012345678", "Closing Balance: 7,500.00")

        assertEquals(setOf(ExampleRecordCandidate::class, SavingsAccountCandidate::class), candidates.map { it::class }.toSet())
    }

    @Test
    fun leavesOutTypesWhoseScorerRejectsThem() {
        val candidates = find("Axis Bank", "Account No: 912010012345678", "Closing Balance: 7,500.00")

        assertEquals(listOf(SavingsAccountCandidate::class), candidates.map { it::class })
    }

    @Test
    fun scoresEachCandidateWithItsOwnTypesScorer() {
        val candidates = find("Title: Statement", "Axis Bank", "Account No: 912010012345678", "Closing Balance: 7,500.00")

        assertEquals(0.7, candidates.filterIsInstance<ExampleRecordCandidate>().single().score, 0.0)
        assertEquals(2.7, candidates.filterIsInstance<SavingsAccountCandidate>().single().score, 0.0001)
    }

    @Test
    fun findsNothingWhenNoTypeMatches() {
        assertEquals(emptyList<TestamentDocumentCandidate>(), find("Nothing to see here"))
    }

    @Test
    fun findsNothingWithNoRegisteredTypes() {
        assertEquals(emptyList<TestamentDocumentCandidate>(), runBlocking { RuleCandidateFinder(emptyMap()).find(documentOfLines("Title: Statement")) })
    }
}
