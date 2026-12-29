package com.tbd.testament.recognition

import com.tbd.testament.pipeline.PipelineNode
import com.tbd.testament.pipeline.parallel
import com.tbd.testament.pipeline.sequence
import com.tbd.testament.pipeline.task
import com.tbd.testament.pipeline.then
import com.tbd.testament.recognition.assets.AssetCandidate
import com.tbd.testament.recognition.assets.AssetCandidateFinder
import com.tbd.testament.recognition.assets.AssetCandidateRanker
import com.tbd.testament.recognition.assets.AssetDefinition
import com.tbd.testament.recognition.assets.AssetField
import com.tbd.testament.recognition.assets.CandidateValueFinder
import com.tbd.testament.recognition.assets.CandidateValueRanker
import com.tbd.testament.recognition.assets.DuplicateCandidateValueMerger
import com.tbd.testament.recognition.assets.InvalidAssetCandidateFilter
import com.tbd.testament.recognition.assets.InvalidCandidateValueFilter
import com.tbd.testament.recognition.assets.RankedFieldCandidates
import com.tbd.testament.recognition.assets.TopScoringAssetCandidateSelector

/**
 * The document recognition pipeline: read the file, identify generic building blocks, check every asset in
 * parallel, then rank and select. The app acts on the selected candidates.
 */
internal fun recognitionPipeline(recognizer: PositionedTextLineRecognizer, assets: List<AssetDefinition>): PipelineNode<RawFile, List<AssetCandidate>> =
    sequence(
        "RecognizeDocument",
        task(RawFileToPositionedTextLinesConverter(recognizer)) then
            task(GenericBuildingBlockIdentifier()) then
            parallel("CheckEachAssetType", assets.map(::assetBranch)) then
            task(AssetCandidateRanker()) then
            task(TopScoringAssetCandidateSelector()),
    )

/** One asset's branch: every field in parallel, then the asset's candidate, kept only if valid. */
private fun assetBranch(asset: AssetDefinition): PipelineNode<GenericBuildingBlocks, AssetCandidate?> =
    sequence(
        asset.name,
        parallel("ProcessEachField", asset.fields.map { fieldBranch(it) }) then
            task(AssetCandidateFinder(asset)) then
            task(InvalidAssetCandidateFilter(asset)),
    )

/** One field's branch: find, filter invalid, merge duplicates, rank. */
private fun <T : Any> fieldBranch(field: AssetField<T>): PipelineNode<GenericBuildingBlocks, RankedFieldCandidates> =
    sequence(
        field.path,
        task(CandidateValueFinder(field)) then
            task(InvalidCandidateValueFilter(field)) then
            task(DuplicateCandidateValueMerger(field)) then
            task(CandidateValueRanker(field)),
    )
