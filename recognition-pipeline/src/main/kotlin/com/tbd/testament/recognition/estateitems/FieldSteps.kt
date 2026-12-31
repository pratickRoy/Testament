package com.tbd.testament.recognition.estateitems

import com.tbd.testament.pipeline.Step
import com.tbd.testament.pipeline.StepContext
import com.tbd.testament.recognition.GenericBuildingBlocks

/** Runs every rule of one field and returns everything they found, unfiltered. Named e.g. FindCandidateBankNames. */
internal class CandidateValueFinder<T : Any>(private val field: EstateItemField<T>) : Step<GenericBuildingBlocks, List<FoundValue<T>>> {
    override val name = "FindCandidate${field.pluralName}"

    override suspend fun run(input: GenericBuildingBlocks, context: StepContext) = field.rules.flatMap { it.find(input) }
}

/** Drops values that fail the field's own check, e.g. an account number too short to be one. */
internal class InvalidCandidateValueFilter<T : Any>(private val field: EstateItemField<T>) : Step<List<FoundValue<T>>, List<FoundValue<T>>> {
    override val name = "FilterInvalidCandidate${field.pluralName}"

    override suspend fun run(input: List<FoundValue<T>>, context: StepContext): List<FoundValue<T>> {
        val (valid, invalid) = input.partition { field.isValid(it.value) }
        invalid.forEach { context.log("dropped ${it.value} from ${it.ruleName}: fails the field's check") }
        return valid
    }
}

/** Makes one candidate per distinct value, keeping its best score and every rule that found it. */
internal class DuplicateCandidateValueMerger<T : Any>(private val field: EstateItemField<T>) : Step<List<FoundValue<T>>, List<FieldCandidate<T>>> {
    override val name = "MergeDuplicateCandidate${field.pluralName}"

    override suspend fun run(input: List<FoundValue<T>>, context: StepContext) =
        input.groupBy { it.value }.map { (value, found) ->
            val matches = found.map { RuleMatch(it.ruleName, it.score) }.distinct().sortedByDescending { it.score }
            FieldCandidate(value, matches.first().score, matches)
        }
}

/** Orders the field's candidates strongest first and labels them with their field. */
internal class CandidateValueRanker<T : Any>(private val field: EstateItemField<T>) : Step<List<FieldCandidate<T>>, RankedFieldCandidatesEntry> {
    override val name = "RankCandidate${field.pluralName}"

    override suspend fun run(input: List<FieldCandidate<T>>, context: StepContext) =
        RankedFieldCandidatesEntry(field, input.sortedByDescending { it.score })
}
