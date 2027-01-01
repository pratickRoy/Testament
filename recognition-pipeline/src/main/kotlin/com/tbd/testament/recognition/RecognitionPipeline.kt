package com.tbd.testament.recognition

import com.tbd.testament.pipeline.PipelineNode
import com.tbd.testament.pipeline.parallel
import com.tbd.testament.pipeline.sequence
import com.tbd.testament.pipeline.task
import com.tbd.testament.pipeline.then
import com.tbd.testament.recognition.estateitems.EstateItemCandidate
import com.tbd.testament.recognition.estateitems.EstateItemCandidateFinder
import com.tbd.testament.recognition.estateitems.EstateItemCandidateRanker
import com.tbd.testament.recognition.estateitems.EstateItemDefinition
import com.tbd.testament.recognition.estateitems.EstateItemScoringRule
import com.tbd.testament.recognition.estateitems.EstateItemValidityRule
import com.tbd.testament.recognition.estateitems.EveryRequirementHasACandidate
import com.tbd.testament.recognition.estateitems.SumOfBestCandidateScores
import com.tbd.testament.recognition.estateitems.EstateItemField
import com.tbd.testament.recognition.estateitems.CandidateValueFinder
import com.tbd.testament.recognition.estateitems.CandidateValueRanker
import com.tbd.testament.recognition.estateitems.DuplicateCandidateValueMerger
import com.tbd.testament.recognition.estateitems.InvalidEstateItemCandidateFilter
import com.tbd.testament.recognition.estateitems.InvalidCandidateValueFilter
import com.tbd.testament.recognition.estateitems.RankedFieldCandidatesEntry
import com.tbd.testament.recognition.estateitems.TopScoringEstateItemCandidateSelector

/**
 * The document recognition pipeline: read the file, identify generic building blocks, check every estate item in
 * parallel, then rank and select. The app acts on the selected candidates.
 *
 * [validityRule] and [scoringRule] apply to every estate item; pipelines that differ only in them can be run on the same
 * documents to compare rules.
 */
internal fun recognitionPipeline(
    recognizer: PositionedTextLineRecognizer,
    estateItems: List<EstateItemDefinition>,
    validityRule: EstateItemValidityRule = EveryRequirementHasACandidate,
    scoringRule: EstateItemScoringRule = SumOfBestCandidateScores,
): PipelineNode<RawFile, List<EstateItemCandidate>> =
    sequence(
        "RecognizeDocument",
        task(RawFileToPositionedTextLinesConverter(recognizer)) then
            task(GenericBuildingBlockIdentifier()) then
            parallel(
                "CheckEachEstateItemType",
                estateItems.map { estateItemBranch(it, validityRule, scoringRule) },
            ) then
            task(EstateItemCandidateRanker()) then
            task(TopScoringEstateItemCandidateSelector()),
    )

/** One estate item's branch: every field in parallel, then the estate item's candidate, kept only if valid. */
private fun estateItemBranch(
    estateItem: EstateItemDefinition,
    validityRule: EstateItemValidityRule,
    scoringRule: EstateItemScoringRule,
): PipelineNode<GenericBuildingBlocks, EstateItemCandidate?> =
    sequence(
        estateItem.name,
        parallel("ProcessEachField", estateItem.fields.map { fieldBranch(it) }) then
            task(EstateItemCandidateFinder(estateItem, scoringRule)) then
            task(InvalidEstateItemCandidateFilter(estateItem, validityRule)),
    )

/** One field's branch: find, filter invalid, merge duplicates, rank. */
private fun <T : Any> fieldBranch(
    field: EstateItemField<T>,
): PipelineNode<GenericBuildingBlocks, RankedFieldCandidatesEntry> =
    sequence(
        field.path,
        task(CandidateValueFinder(field)) then
            task(InvalidCandidateValueFilter(field)) then
            task(DuplicateCandidateValueMerger(field)) then
            task(CandidateValueRanker(field)),
    )
