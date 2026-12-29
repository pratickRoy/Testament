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
import com.tbd.testament.recognition.estateitems.EstateItemField
import com.tbd.testament.recognition.estateitems.CandidateValueFinder
import com.tbd.testament.recognition.estateitems.CandidateValueRanker
import com.tbd.testament.recognition.estateitems.DuplicateCandidateValueMerger
import com.tbd.testament.recognition.estateitems.InvalidEstateItemCandidateFilter
import com.tbd.testament.recognition.estateitems.InvalidCandidateValueFilter
import com.tbd.testament.recognition.estateitems.RankedFieldCandidates
import com.tbd.testament.recognition.estateitems.TopScoringEstateItemCandidateSelector

/**
 * The document recognition pipeline: read the file, identify generic building blocks, check every estate item in
 * parallel, then rank and select. The app acts on the selected candidates.
 */
internal fun recognitionPipeline(recognizer: PositionedTextLineRecognizer, estateItems: List<EstateItemDefinition>): PipelineNode<RawFile, List<EstateItemCandidate>> =
    sequence(
        "RecognizeDocument",
        task(RawFileToPositionedTextLinesConverter(recognizer)) then
            task(GenericBuildingBlockIdentifier()) then
            parallel("CheckEachEstateItemType", estateItems.map(::estateItemBranch)) then
            task(EstateItemCandidateRanker()) then
            task(TopScoringEstateItemCandidateSelector()),
    )

/** One estate item's branch: every field in parallel, then the estate item's candidate, kept only if valid. */
private fun estateItemBranch(estateItem: EstateItemDefinition): PipelineNode<GenericBuildingBlocks, EstateItemCandidate?> =
    sequence(
        estateItem.name,
        parallel("ProcessEachField", estateItem.fields.map { fieldBranch(it) }) then
            task(EstateItemCandidateFinder(estateItem)) then
            task(InvalidEstateItemCandidateFilter(estateItem)),
    )

/** One field's branch: find, filter invalid, merge duplicates, rank. */
private fun <T : Any> fieldBranch(field: EstateItemField<T>): PipelineNode<GenericBuildingBlocks, RankedFieldCandidates> =
    sequence(
        field.path,
        task(CandidateValueFinder(field)) then
            task(InvalidCandidateValueFilter(field)) then
            task(DuplicateCandidateValueMerger(field)) then
            task(CandidateValueRanker(field)),
    )
