package com.tbd.testament.recognition.estateitems

import com.tbd.testament.pipeline.Step
import com.tbd.testament.pipeline.StepContext

/**
 * Puts an estate item's ranked fields together as its candidate and scores it with the pipeline's scoring rule. Named
 * e.g. FindSavingsAccountCandidate.
 */
internal class EstateItemCandidateFinder(
    private val estateItem: EstateItemDefinition,
    private val scoringRule: EstateItemScoringRule,
) : Step<List<RankedFieldCandidatesEntry>, EstateItemCandidate> {
    override val name = "Find${estateItem.name}Candidate"

    override suspend fun run(input: List<RankedFieldCandidatesEntry>, context: StepContext): EstateItemCandidate {
        val score = scoringRule.score(input)
        context.log("scored $score with ${scoringRule::class.simpleName}")
        return EstateItemCandidate(estateItem, input, score)
    }
}

/** Keeps the candidate only if it passes the pipeline's validity rule; a rejected one stays in the run's history. */
internal class InvalidEstateItemCandidateFilter(
    estateItem: EstateItemDefinition,
    private val validityRule: EstateItemValidityRule,
) : Step<EstateItemCandidate, EstateItemCandidate?> {
    override val name = "FilterInvalid${estateItem.name}Candidate"

    override suspend fun run(input: EstateItemCandidate, context: StepContext): EstateItemCandidate? {
        val reasons = validityRule.reasonsInvalid(input)
        if (reasons.isEmpty()) return input
        context.log("rejected by ${validityRule::class.simpleName}: ${reasons.joinToString()}")
        return null
    }
}

/** Joins every estate item branch: the valid candidates, highest score first. */
internal class EstateItemCandidateRanker : Step<List<EstateItemCandidate?>, List<EstateItemCandidate>> {
    override val name = "RankEstateItemCandidates"

    override suspend fun run(input: List<EstateItemCandidate?>, context: StepContext) = input.filterNotNull().sortedByDescending { it.score }
}

/** The candidates the app acts on: those tied at the top score. None, one, or several on a tie. */
internal class TopScoringEstateItemCandidateSelector : Step<List<EstateItemCandidate>, List<EstateItemCandidate>> {
    override val name = "SelectTopScoringEstateItemCandidates"

    override suspend fun run(input: List<EstateItemCandidate>, context: StepContext): List<EstateItemCandidate> {
        val topScore = input.firstOrNull()?.score ?: return emptyList()
        return input.takeWhile { it.score == topScore }
    }
}
