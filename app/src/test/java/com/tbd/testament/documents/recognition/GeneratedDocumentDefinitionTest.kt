package com.tbd.testament.documents.recognition

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Checks the classes the processor generated from ExampleRecordDocument, run through the rule finder. */
class GeneratedDocumentDefinitionTest {

    private fun findCandidate(vararg lines: String): ExampleRecordCandidate? {
        val candidates = runBlocking { RuleCandidateFinder(setOf(ExampleRecordSchema), FieldRuleContext()).find(documentOfLines(*lines)) }
        return candidates.singleOrNull() as ExampleRecordCandidate?
    }

    @Test
    fun schemaListsEveryFieldWithItsPathInDeclarationOrder() {
        assertEquals(listOf("title", "holder.name", "holder.address.pinCode"), ExampleRecordSchema.fields.map { it.path })
        assertEquals(ExampleRecordDocument.Holder.Address.pinCode, ExampleRecordSchema.fields.last().field)
    }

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
