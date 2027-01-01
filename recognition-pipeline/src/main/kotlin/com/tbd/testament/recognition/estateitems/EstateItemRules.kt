package com.tbd.testament.recognition.estateitems

/**
 * How the pipeline decides an estate item candidate is valid. One rule for the whole pipeline, swappable per pipeline
 * definition, so rules can be compared on the same documents.
 */
internal fun interface EstateItemValidityRule {

    /** Why the candidate is invalid, one reason per problem; empty when it's valid. */
    fun reasonsInvalid(candidate: EstateItemCandidate): List<String>
}

/** The current rule: every required field must have at least one candidate; optional fields may be empty. */
internal object EveryRequiredFieldHasACandidate : EstateItemValidityRule {
    override fun reasonsInvalid(candidate: EstateItemCandidate) = candidate.estateItem.fields
        .filter { it.required && candidate.candidatesOf(it).isEmpty() }
        .map { "${it.path} found nothing" }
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
    override fun score(fields: List<RankedFieldCandidatesEntry>) = fields.sumOf { it.candidates.firstOrNull()?.score ?: 0.0 }
}
