package com.tbd.testament.recognition.estateitems

/**
 * How the pipeline decides an estate item candidate is valid. One rule for the whole pipeline, swappable per pipeline
 * definition, so rules can be compared on the same documents.
 */
internal fun interface EstateItemValidityRule {

    /** Why the candidate is invalid, one reason per problem; empty when it's valid. */
    fun reasonsInvalid(candidate: EstateItemCandidate): List<String>
}

/** The current rule: each required field has a candidate, and each choice of fields has one for any of them. */
internal object EveryRequirementHasACandidate : EstateItemValidityRule {
    override fun reasonsInvalid(candidate: EstateItemCandidate) = candidate.estateItem.requiredFields
        .filterNot { required -> isMet(required, candidate) }
        .map { required -> "${describe(required)} found nothing" }

    private fun isMet(required: RequiredField, candidate: EstateItemCandidate) = when (required) {
        is EstateItemField<*> -> candidate.candidatesOf(required).isNotEmpty()
        is AnyOfFields -> required.alternatives.any { candidate.candidatesOf(it).isNotEmpty() }
    }

    private fun describe(required: RequiredField) = when (required) {
        is EstateItemField<*> -> required.path
        is AnyOfFields -> required.alternatives.joinToString(" or ") { it.path }
    }
}

/**
 * How the pipeline scores an estate item candidate. One formula for the whole pipeline, so scores compare across
 * estate items, and swappable per pipeline definition, so formulas can be compared on the same documents.
 */
internal fun interface EstateItemScoringRule {
    fun score(fields: List<RankedFieldCandidatesEntry>): Double
}

/** The current formula: each field's best candidate score, summed; a field that found nothing adds 0. */
internal object SumOfBestCandidateScores : EstateItemScoringRule {
    override fun score(fields: List<RankedFieldCandidatesEntry>) =
        fields.sumOf { it.candidates.firstOrNull()?.score ?: 0.0 }
}
