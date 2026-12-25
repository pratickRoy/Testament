package com.tbd.testament.documents.recognition

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Checks the classes the processor generated from ExampleRecordDocument. */
class GeneratedDocumentDefinitionTest {

    /** The generated candidate, found through the rule finder; null when the scorer rejects it. */
    private fun findCandidate(vararg lines: String): ExampleRecordCandidate? {
        val finder = RuleCandidateFinder(mapOf(ExampleRecord::class.java to ExampleRecordSchema))
        return runBlocking { finder.find(documentOfLines(*lines)) }.singleOrNull { it.score != null } as ExampleRecordCandidate?
    }

    private fun candidateOf(vararg lines: String): ExampleRecordCandidate = findCandidate(*lines)!!

    @Test
    fun documentClassMirrorsTheDefinitionsNesting() {
        val record = ExampleRecord(title = "Passbook", holder = ExampleRecord.Holder(name = "Asha", address = ExampleRecord.Holder.Address(pinCode = 560034)))

        assertEquals(560034, record.holder.address.pinCode)
    }

    @Test
    fun schemaListsEveryFieldWithItsPathInDeclarationOrder() {
        assertEquals(listOf("title", "holder.name", "holder.address.pinCode"), ExampleRecordSchema.fields.map { it.path })
        assertEquals(
            listOf(ExampleRecordDocument.title, ExampleRecordDocument.Holder.name, ExampleRecordDocument.Holder.Address.pinCode),
            ExampleRecordSchema.fields.map { it.field }
        )
    }

    @Test
    fun schemaCarriesTheScorerNamedInTheDefinition() {
        assertEquals(TitleScoreScorer, ExampleRecordSchema.scorer)
    }

    @Test
    fun candidateCarriesItsScore() {
        assertEquals(0.7, candidateOf("Title: Passbook", "Name: Asha", "PIN: 560034").score!!, 0.0)
    }

    @Test
    fun noCandidateWhenTheScorerRejectsIt() {
        assertNull(findCandidate("Name: Asha", "PIN: 560034"))
    }

    @Test
    fun candidateNestedClassesAreNamedAsCandidates() {
        val holder: ExampleRecordCandidate.HolderCandidate = candidateOf("Title: Passbook", "Name: Asha").holder

        assertEquals(listOf(FieldCandidate("Asha", 0.9, listOf(RuleMatch("name label", 0.9)))), holder.name)
        assertEquals(emptyList<FieldCandidate<Int>>(), holder.address.pinCode)
        assertEquals(ExampleRecordCandidate.HolderCandidate.AddressCandidate::class, holder.address::class)
    }

    @Test
    fun candidateOfPutsEachFieldsCandidatesInItsTypedProperty() {
        val candidate = candidateOf("Title: Passbook", "Name: Asha", "PIN: 560034", "PIN: 400001")

        assertEquals(listOf(FieldCandidate("Passbook", 0.7, listOf(RuleMatch("title label", 0.7)))), candidate.title)
        assertEquals(listOf(FieldCandidate(560034, 0.9, listOf(RuleMatch("PIN label", 0.9))), FieldCandidate(400001, 0.9, listOf(RuleMatch("PIN label", 0.9)))), candidate.holder.address.pinCode)
    }

    @Test
    fun candidateNamesItsDocumentType() {
        assertEquals(ExampleRecord::class.java, candidateOf("Title: Passbook").documentType)
    }

    @Test
    fun listsFieldCandidatesByPathInDeclarationOrderIncludingNestedFields() {
        val candidate = candidateOf("Title: Passbook", "Name: Asha", "PIN: 560034")

        assertEquals(
            listOf(
                "title" to listOf(FieldCandidate("Passbook", 0.7, listOf(RuleMatch("title label", 0.7)))),
                "holder.name" to listOf(FieldCandidate("Asha", 0.9, listOf(RuleMatch("name label", 0.9)))),
                "holder.address.pinCode" to listOf(FieldCandidate(560034, 0.9, listOf(RuleMatch("PIN label", 0.9)))),
            ),
            candidate.fieldCandidatesByPath.toList()
        )
    }

    @Test
    fun resolvesIntoTheDocumentClassWhenEveryFieldHasOneValue() {
        assertEquals(
            ExampleRecord("Passbook", ExampleRecord.Holder("Asha", ExampleRecord.Holder.Address(560034))),
            candidateOf("Title: Passbook", "Name: Asha", "PIN: 560034").resolve()
        )
    }

    @Test
    fun doesNotResolveWhenAFieldHasNoValue() {
        assertNull(candidateOf("Title: Passbook", "Name: Asha").resolve())
    }

    @Test
    fun doesNotResolveWhenANestedFieldHasMoreThanOneValue() {
        assertNull(candidateOf("Title: Passbook", "Name: Asha", "PIN: 560034", "PIN: 400001").resolve())
    }
}
