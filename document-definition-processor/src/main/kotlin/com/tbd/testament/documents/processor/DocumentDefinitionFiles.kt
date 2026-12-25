package com.tbd.testament.documents.processor

import com.squareup.kotlinpoet.AnnotationSpec
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.DOUBLE
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LIST
import com.squareup.kotlinpoet.MAP
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.STAR
import com.squareup.kotlinpoet.STRING
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.WildcardTypeName

/** Writes the four generated files for one definition. */
class DocumentDefinitionFiles(private val definition: DocumentDefinition) {

    fun all(): List<FileSpec> = listOf(documentFile(), candidateFile(), schemaFile(), schemaModuleFile())

    // SavingsAccount(bankName: String, account: Account) with nested Account(number: String, ...)
    private fun documentFile(): FileSpec {
        val documentClass = dataClass(definition.documentClassName, definition.members, NestedClassNaming.Document) { it.valueTypeName }
            .addKdoc("Generated from [%T]; edit that definition instead.", definition.definitionClassName)
            .addSuperinterface(RecognitionNames.testamentDocument)
            .build()
        return fileOf(definition.documentClassName, documentClass)
    }

    // SavingsAccountCandidate(bankName: List<FieldCandidate<String>>, account: AccountCandidate, score: Double?)
    private fun candidateFile(): FileSpec {
        val fieldCandidatesByPathType = MAP.parameterizedBy(STRING, LIST.parameterizedBy(RecognitionNames.fieldCandidate.parameterizedBy(STAR)))
        val documentTypeType = ClassName("java.lang", "Class").parameterizedBy(WildcardTypeName.producerOf(RecognitionNames.testamentDocument))
        val fieldCandidatesByPath = CodeBlock.builder().add("mapOf(\n⇥")
        definition.leafFields.forEach { leafField -> fieldCandidatesByPath.add("%S to %L,\n", leafField.path, leafField.path) }
        fieldCandidatesByPath.add("⇤)")
        val scoreProperty = PropertySpec.builder("score", DOUBLE.copy(nullable = true), KModifier.OVERRIDE).initializer("score").build()
        val candidateClass = dataClass(definition.candidateClassName, definition.members, NestedClassNaming.Candidate, listOf(scoreProperty)) {
            candidateListOf(it.valueTypeName)
        }
            .addKdoc("Every value each field of [%T] found. Generated from [%T].", definition.documentClassName, definition.definitionClassName)
            .addSuperinterface(RecognitionNames.testamentDocumentCandidate)
            .addProperty(
                PropertySpec.builder("documentType", documentTypeType, KModifier.OVERRIDE)
                    .getter(FunSpec.getterBuilder().addStatement("return %T::class.java", definition.documentClassName).build())
                    .build()
            )
            .addProperty(
                PropertySpec.builder("fieldCandidatesByPath", fieldCandidatesByPathType, KModifier.OVERRIDE)
                    .getter(FunSpec.getterBuilder().addStatement("return %L", fieldCandidatesByPath.build()).build())
                    .build()
            )
            .addFunction(
                FunSpec.builder("resolve")
                    .addModifiers(KModifier.OVERRIDE)
                    .returns(definition.documentClassName.copy(nullable = true))
                    .addStatement("if (fieldCandidatesByPath.values.any { it.size != 1 }) return null")
                    .addStatement(
                        "return %L",
                        construction(definition.documentClassName, definition.members, NestedClassNaming.Document) {
                            CodeBlock.of("%L.single().value", it.path)
                        },
                    )
                    .build()
            )
            .build()
        return fileOf(definition.candidateClassName, candidateClass)
    }

    // SavingsAccountSchema: the fields with their paths, the scorer, and how to build the candidate
    private fun schemaFile(): FileSpec {
        val schemaFields = CodeBlock.builder().add("listOf(\n⇥")
        definition.leafFields.forEach { leafField ->
            schemaFields.add("%T(%S, %L),\n", RecognitionNames.schemaField, leafField.path, definitionFieldReference(leafField))
        }
        schemaFields.add("⇤)")

        val schemaObject = TypeSpec.objectBuilder(definition.schemaClassName)
            .addKdoc("What finders need to know about [%T]. Generated from [%T].", definition.documentClassName, definition.definitionClassName)
            .addSuperinterface(RecognitionNames.testamentDocumentSchema.parameterizedBy(definition.candidateClassName))
            .addProperty(
                PropertySpec.builder("fields", LIST.parameterizedBy(RecognitionNames.schemaField), KModifier.OVERRIDE)
                    .initializer(schemaFields.build())
                    .build()
            )
            .addProperty(
                PropertySpec.builder("scorer", RecognitionNames.documentScorer, KModifier.OVERRIDE)
                    .initializer("%T", definition.scorerClassName)
                    .build()
            )
            .addFunction(
                FunSpec.builder("candidateOf")
                    .addModifiers(KModifier.OVERRIDE)
                    .addParameter("foundCandidates", RecognitionNames.foundCandidates)
                    .addParameter("score", DOUBLE.copy(nullable = true))
                    .returns(definition.candidateClassName)
                    .addStatement(
                        "return %L",
                        construction(definition.candidateClassName, definition.members, NestedClassNaming.Candidate, extraArguments = "score = score") { leafField ->
                            CodeBlock.of("foundCandidates[%L]", definitionFieldReference(leafField))
                        },
                    )
                    .build()
            )
            .build()
        return fileOf(definition.schemaClassName, schemaObject)
    }

    // Registers the schema under its document type, so finders get every type without being edited
    private fun schemaModuleFile(): FileSpec {
        val moduleObject = TypeSpec.objectBuilder(definition.schemaModuleClassName)
            .addAnnotation(RecognitionNames.module)
            .addAnnotation(
                AnnotationSpec.builder(RecognitionNames.installIn).addMember("%T::class", RecognitionNames.singletonComponent).build()
            )
            .addFunction(
                FunSpec.builder("provide${definition.schemaClassName.simpleName}")
                    .addAnnotation(RecognitionNames.provides)
                    .addAnnotation(RecognitionNames.intoMap)
                    .addAnnotation(AnnotationSpec.builder(RecognitionNames.classKey).addMember("%T::class", definition.documentClassName).build())
                    .returns(RecognitionNames.testamentDocumentSchema.parameterizedBy(STAR))
                    .addStatement("return %T", definition.schemaClassName)
                    .build()
            )
            .build()
        return fileOf(definition.schemaModuleClassName, moduleObject)
    }

    /**
     * A data class with one constructor property per member, then [extraProperties]; nested groups become
     * nested data classes.
     */
    private fun dataClass(
        className: ClassName,
        members: List<DefinitionMember>,
        nestedClassNaming: NestedClassNaming,
        extraProperties: List<PropertySpec> = emptyList(),
        leafType: (LeafField) -> TypeName,
    ): TypeSpec.Builder {
        val builder = TypeSpec.classBuilder(className).addModifiers(KModifier.DATA)
        val properties = members.map { member ->
            when (member) {
                is LeafField -> PropertySpec.builder(member.propertyName, leafType(member)).initializer(member.propertyName).build()
                is NestedGroup -> {
                    val nestedClassName = className.nestedClass(nestedClassNaming.nameOf(member))
                    builder.addType(dataClass(nestedClassName, member.members, nestedClassNaming, leafType = leafType).build())
                    PropertySpec.builder(member.propertyName, nestedClassName).initializer(member.propertyName).build()
                }
            }
        } + extraProperties
        val constructor = FunSpec.constructorBuilder()
        properties.forEach { constructor.addParameter(it.name, it.type) }
        return builder.primaryConstructor(constructor.build()).addProperties(properties)
    }

    /** `SavingsAccount(bankName = ..., account = SavingsAccount.Account(number = ...))`, with each leaf's value from [leafValue]. */
    private fun construction(
        className: ClassName,
        members: List<DefinitionMember>,
        nestedClassNaming: NestedClassNaming,
        extraArguments: String? = null,
        leafValue: (LeafField) -> CodeBlock,
    ): CodeBlock {
        val code = CodeBlock.builder().add("%T(\n⇥", className)
        members.forEach { member ->
            when (member) {
                is LeafField -> code.add("%N = %L,\n", member.propertyName, leafValue(member))
                is NestedGroup -> code.add(
                    "%N = %L,\n",
                    member.propertyName,
                    construction(className.nestedClass(nestedClassNaming.nameOf(member)), member.members, nestedClassNaming, leafValue = leafValue),
                )
            }
        }
        extraArguments?.let { code.add("%L,\n", it) }
        return code.add("⇤)").build()
    }

    /** `SavingsAccountDocument.Account.number` */
    private fun definitionFieldReference(leafField: LeafField) = CodeBlock.of("%T.%N", leafField.ownerClassName, leafField.propertyName)

    private fun candidateListOf(valueType: TypeName) = LIST.parameterizedBy(RecognitionNames.fieldCandidate.parameterizedBy(valueType))

    private fun fileOf(className: ClassName, type: TypeSpec) =
        FileSpec.builder(className).addType(type).build()
}

/** How a nested group's class is named: `Account` in the document, `AccountCandidate` in the candidate. */
private enum class NestedClassNaming(private val suffix: String) {
    Document(""),
    Candidate("Candidate");

    fun nameOf(group: NestedGroup) = group.className + suffix
}
