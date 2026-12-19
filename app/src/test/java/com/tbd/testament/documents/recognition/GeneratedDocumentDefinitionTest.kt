package com.tbd.testament.documents.recognition

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Checks the classes the processor generated from ExampleRecordDocument. */
class GeneratedDocumentDefinitionTest {

    private fun findCandidate(vararg lines: String) =
        runBlocking { ExampleRecordCandidateFinder(FieldRuleContext()).find(documentOfLines(*lines)) }

    @Test
    fun resolvesIntoNestedDocumentClasses() {
        val candidate = findCandidate("Title: Passbook", "Name: Asha", "PIN: 560034")

        assertEquals(
            ExampleRecord("Passbook", ExampleRecord.Holder("Asha", ExampleRecord.Holder.Address(560034))),
            candidate?.resolve()
        )
    }

    @Test
    fun listsFieldCandidatesInDeclarationOrderIncludingNestedFields() {
        val candidate = findCandidate("Title: Passbook", "Name: Asha", "PIN: 560034")

        assertEquals(
            listOf(listOf(FieldCandidate("Passbook", 0.7)), listOf(FieldCandidate("Asha", 0.9)), listOf(FieldCandidate(560034, 0.9))),
            candidate?.fieldCandidates
        )
    }

    @Test
    fun usesTheScorerNamedInTheDefinition() {
        // TitleScoreScorer ignores the missing fields, so this is still a candidate, just not resolvable
        val candidate = findCandidate("Title: Passbook")

        assertEquals(0.7, candidate?.score)
        assertEquals(emptyList<FieldCandidate<Int>>(), candidate?.holder?.address?.pinCode)
        assertNull(candidate?.resolve())
    }

    @Test
    fun noCandidateWhenTheScorerRejectsIt() {
        assertNull(findCandidate("Name: Asha", "PIN: 560034"))
    }

    @Test
    fun doesNotResolveWhenANestedFieldHasMoreThanOneValue() {
        val candidate = findCandidate("Title: Passbook", "Name: Asha", "PIN: 560034", "PIN: 400001")

        assertEquals(2, candidate?.holder?.address?.pinCode?.size)
        assertNull(candidate?.resolve())
    }
}
