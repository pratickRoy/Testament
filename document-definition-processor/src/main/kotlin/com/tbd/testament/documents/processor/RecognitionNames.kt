package com.tbd.testament.documents.processor

import com.squareup.kotlinpoet.ClassName

/** The app's hand-written types the generated code refers to. The processor can't depend on the app, so it names them. */
object RecognitionNames {
    private const val RECOGNITION_PACKAGE = "com.tbd.testament.documents.recognition"

    val definitionAnnotation = ClassName(RECOGNITION_PACKAGE, "TestamentDocumentDefinition")
    val field = ClassName(RECOGNITION_PACKAGE, "Field")
    val fieldCandidate = ClassName(RECOGNITION_PACKAGE, "FieldCandidate")
    val foundCandidates = ClassName(RECOGNITION_PACKAGE, "FoundCandidates")
    val documentScorer = ClassName(RECOGNITION_PACKAGE, "DocumentScorer")
    val fullMatchScorer = ClassName(RECOGNITION_PACKAGE, "FullMatchScorer")
    val schemaField = ClassName(RECOGNITION_PACKAGE, "SchemaField")
    val testamentDocumentSchema = ClassName(RECOGNITION_PACKAGE, "TestamentDocumentSchema")
    val testamentDocument = ClassName(RECOGNITION_PACKAGE, "TestamentDocument")
    val testamentDocumentCandidate = ClassName(RECOGNITION_PACKAGE, "TestamentDocumentCandidate")

    val module = ClassName("dagger", "Module")
    val provides = ClassName("dagger", "Provides")
    val intoMap = ClassName("dagger.multibindings", "IntoMap")
    val classKey = ClassName("dagger.multibindings", "ClassKey")
    val installIn = ClassName("dagger.hilt", "InstallIn")
    val singletonComponent = ClassName("dagger.hilt.components", "SingletonComponent")
}
