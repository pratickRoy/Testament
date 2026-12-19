package com.tbd.testament.documents.processor

import com.squareup.kotlinpoet.ClassName

/** The app's hand-written types the generated code refers to. The processor can't depend on the app, so it names them. */
object RecognitionNames {
    private const val RECOGNITION_PACKAGE = "com.tbd.testament.documents.recognition"

    val document = ClassName("com.tbd.testament.documents", "Document")
    val definitionAnnotation = ClassName(RECOGNITION_PACKAGE, "TestamentDocumentDefinition")
    val field = ClassName(RECOGNITION_PACKAGE, "Field")
    val fieldCandidate = ClassName(RECOGNITION_PACKAGE, "FieldCandidate")
    val fieldRuleContext = ClassName(RECOGNITION_PACKAGE, "FieldRuleContext")
    val fullMatchScorer = ClassName(RECOGNITION_PACKAGE, "FullMatchScorer")
    val testamentDocument = ClassName(RECOGNITION_PACKAGE, "TestamentDocument")
    val testamentDocumentCandidate = ClassName(RECOGNITION_PACKAGE, "TestamentDocumentCandidate")
    val testamentDocumentCandidateFinder = ClassName(RECOGNITION_PACKAGE, "TestamentDocumentCandidateFinder")

    val inject = ClassName("javax.inject", "Inject")
    val module = ClassName("dagger", "Module")
    val binds = ClassName("dagger", "Binds")
    val intoSet = ClassName("dagger.multibindings", "IntoSet")
    val installIn = ClassName("dagger.hilt", "InstallIn")
    val singletonComponent = ClassName("dagger.hilt.components", "SingletonComponent")
}
