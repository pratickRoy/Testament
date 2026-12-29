package com.tbd.testament.recognition.assets

import com.tbd.testament.pipeline.Step
import com.tbd.testament.pipeline.StepContext

/** Puts an asset's ranked fields together as its candidate and scores it. Named e.g. FindSavingsAccountCandidate. */
internal class AssetCandidateFinder(private val asset: AssetDefinition) : Step<List<RankedFieldCandidates>, AssetCandidate> {
    override val name = "Find${asset.name}Candidate"

    override suspend fun run(input: List<RankedFieldCandidates>, context: StepContext) =
        AssetCandidate(asset, input, score = input.sumOf { field -> field.candidates.firstOrNull()?.score ?: 0.0 })
}

/** Keeps the candidate only if it passes its asset's validity rule; a rejected one stays in the run's history. */
internal class InvalidAssetCandidateFilter(private val asset: AssetDefinition) : Step<AssetCandidate, AssetCandidate?> {
    override val name = "FilterInvalid${asset.name}Candidate"

    override suspend fun run(input: AssetCandidate, context: StepContext): AssetCandidate? {
        if (asset.isValid(input)) return input
        context.log("rejected: ${asset.fields.filter { input.candidatesOf(it).isEmpty() }.joinToString { it.path }} found nothing")
        return null
    }
}

/** Joins every asset branch: the valid candidates, highest score first. */
internal class AssetCandidateRanker : Step<List<AssetCandidate?>, List<AssetCandidate>> {
    override val name = "RankAssetCandidates"

    override suspend fun run(input: List<AssetCandidate?>, context: StepContext) = input.filterNotNull().sortedByDescending { it.score }
}

/** The candidates the app acts on: those tied at the top score. None, one, or several on a tie. */
internal class TopScoringAssetCandidateSelector : Step<List<AssetCandidate>, List<AssetCandidate>> {
    override val name = "SelectTopScoringAssetCandidates"

    override suspend fun run(input: List<AssetCandidate>, context: StepContext): List<AssetCandidate> {
        val topScore = input.firstOrNull()?.score ?: return emptyList()
        return input.takeWhile { it.score == topScore }
    }
}
