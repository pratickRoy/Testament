package com.tbd.testament.documents.processor

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.validate
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.ksp.toClassName
import com.squareup.kotlinpoet.ksp.toTypeName
import com.squareup.kotlinpoet.ksp.writeTo

/** Generates the document class, candidate class, schema and Hilt module for each @TestamentDocumentDefinition object. */
class TestamentDocumentDefinitionProcessor(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
) : SymbolProcessor {

    override fun process(resolver: Resolver): List<KSAnnotated> {
        val (readyDefinitions, deferredDefinitions) = resolver
            .getSymbolsWithAnnotation(RecognitionNames.definitionAnnotation.canonicalName)
            .partition { it.validate() }

        readyDefinitions.filterIsInstance<KSClassDeclaration>().forEach { declaration ->
            val definition = readDefinition(declaration) ?: return@forEach
            val sourceFiles = Dependencies(aggregating = false, *listOfNotNull(declaration.containingFile).toTypedArray())
            DocumentDefinitionFiles(definition).all().forEach { it.writeTo(codeGenerator, sourceFiles) }
        }
        return deferredDefinitions
    }

    private fun readDefinition(declaration: KSClassDeclaration): DocumentDefinition? {
        val definitionName = declaration.simpleName.asString()
        if (declaration.classKind != ClassKind.OBJECT) {
            logger.error("@TestamentDocumentDefinition must be on an object, but $definitionName isn't one", declaration)
            return null
        }
        if (!definitionName.endsWith(DocumentDefinition.DEFINITION_SUFFIX) || definitionName == DocumentDefinition.DEFINITION_SUFFIX) {
            logger.error("$definitionName must be named after its document with a \"Document\" suffix, e.g. SavingsAccountDocument", declaration)
            return null
        }
        val scorerClassName = readScorer(declaration) ?: return null
        val members = readMembers(declaration, propertyPathPrefix = emptyList())
        if (members.none { it.leafFields().isNotEmpty() }) {
            logger.error("$definitionName has no Field properties", declaration)
            return null
        }
        return DocumentDefinition(declaration.toClassName(), scorerClassName, members)
    }

    /** The annotation's `scorer`, which must be an object; FullMatchScorer when it isn't given. */
    private fun readScorer(declaration: KSClassDeclaration): ClassName? {
        val annotation = declaration.annotations.first {
            it.annotationType.resolve().declaration.qualifiedName?.asString() == RecognitionNames.definitionAnnotation.canonicalName
        }
        val scorerType = annotation.arguments.firstOrNull { it.name?.asString() == "scorer" }?.value as? KSType
            ?: return RecognitionNames.fullMatchScorer
        val scorerDeclaration = scorerType.declaration as KSClassDeclaration
        if (scorerDeclaration.classKind != ClassKind.OBJECT) {
            logger.error("The scorer ${scorerDeclaration.simpleName.asString()} must be an object", declaration)
            return null
        }
        return scorerDeclaration.toClassName()
    }

    private fun readMembers(owner: KSClassDeclaration, propertyPathPrefix: List<String>): List<DefinitionMember> =
        owner.declarations.mapNotNull { member ->
            when {
                member is KSPropertyDeclaration -> readField(owner, member, propertyPathPrefix)
                member is KSClassDeclaration && member.classKind == ClassKind.OBJECT && !member.isCompanionObject -> {
                    val className = member.simpleName.asString()
                    NestedGroup(className, readMembers(member, propertyPathPrefix + NestedGroup.propertyNameOf(className)))
                }
                else -> null
            }
        }.toList()

    private fun readField(owner: KSClassDeclaration, property: KSPropertyDeclaration, propertyPathPrefix: List<String>): LeafField? {
        val propertyType = property.type.resolve()
        if (propertyType.declaration.qualifiedName?.asString() != RecognitionNames.field.canonicalName) return null
        val propertyName = property.simpleName.asString()
        val valueType = propertyType.arguments.single().type?.resolve() ?: return null
        return LeafField(propertyName, valueType.toTypeName(), owner.toClassName(), propertyPathPrefix + propertyName)
    }
}
