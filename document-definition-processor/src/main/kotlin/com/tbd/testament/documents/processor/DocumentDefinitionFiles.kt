package com.tbd.testament.documents.processor

import com.squareup.kotlinpoet.AnnotationSpec
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.DOUBLE
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.LIST
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.STAR
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeSpec

/** Writes the four generated files for one definition. */
class DocumentDefinitionFiles(private val definition: DocumentDefinition) {

    fun all(): List<FileSpec> = listOf(documentFile(), candidateFile(), finderFile(), finderModuleFile())

    // SavingsAccount(bankName: String, account: Account) with nested Account(number: String, ...)
    private fun documentFile(): FileSpec {
        val documentClass = dataClass(definition.documentClassName, definition.members) { it.valueTypeName }
            .addKdoc("Generated from [%T]; edit that definition instead.", definition.definitionClassName)
            .addSuperinterface(RecognitionNames.testamentDocument)
            .build()
        return fileOf(definition.documentClassName, documentClass)
    }

    // SavingsAccountCandidate(bankName: List<FieldCandidate<String>>, account: Account, score: Double)
    private fun candidateFile(): FileSpec {
        val fieldCandidatesType = LIST.parameterizedBy(LIST.parameterizedBy(RecognitionNames.fieldCandidate.parameterizedBy(STAR)))
        val scoreProperty = PropertySpec.builder("score", DOUBLE, KModifier.OVERRIDE).initializer("score").build()
        val candidateClass = dataClass(definition.candidateClassName, definition.members, listOf(scoreProperty)) {
            candidateListOf(it.valueTypeName)
        }
            .addKdoc("Every value each field of [%T] found. Generated from [%T].", definition.documentClassName, definition.definitionClassName)
            .addSuperinterface(RecognitionNames.testamentDocumentCandidate)
            .addProperty(
                PropertySpec.builder("fieldCandidates", fieldCandidatesType, KModifier.OVERRIDE)
                    .getter(FunSpec.getterBuilder().addStatement("return listOf(%L)", leafAccessList()).build())
                    .build()
            )
            .addFunction(
                FunSpec.builder("resolve")
                    .addModifiers(KModifier.OVERRIDE)
                    .returns(definition.documentClassName.copy(nullable = true))
                    .addStatement("if (fieldCandidates.any { it.size != 1 }) return null")
                    .addStatement("return %L", construction(definition.documentClassName, definition.members) { "${it.propertyPath.joinToString(".")}.single().value" })
                    .build()
            )
            .build()
        return fileOf(definition.candidateClassName, candidateClass)
    }

    private fun finderFile(): FileSpec {
        val find = FunSpec.builder("find")
            .addModifiers(KModifier.OVERRIDE, KModifier.SUSPEND)
            .addParameter("document", RecognitionNames.document)
            .returns(definition.candidateClassName.copy(nullable = true))
        definition.leafFields.forEach { leafField ->
            find.addStatement(
                "val %N = %T.%N.findCandidates(document, fieldRuleContext)",
                leafField.variableName, leafField.ownerClassName, leafField.propertyName,
            )
        }
        val leafVariables = definition.leafFields.joinToString { it.variableName }
        find.addStatement("val score = %T.score(listOf(%L)) ?: return null", definition.scorerClassName, leafVariables)
        find.addStatement(
            "return %L",
            construction(definition.candidateClassName, definition.members, extraArguments = "score = score") { it.variableName },
        )

        val finderClass = TypeSpec.classBuilder(definition.finderClassName)
            .addKdoc("Finds a [%T] candidate in a document. Generated from [%T].", definition.documentClassName, definition.definitionClassName)
            .addSuperinterface(RecognitionNames.testamentDocumentCandidateFinder)
            .primaryConstructor(
                FunSpec.constructorBuilder()
                    .addAnnotation(RecognitionNames.inject)
                    .addParameter("fieldRuleContext", RecognitionNames.fieldRuleContext)
                    .build()
            )
            .addProperty(
                PropertySpec.builder("fieldRuleContext", RecognitionNames.fieldRuleContext, KModifier.PRIVATE)
                    .initializer("fieldRuleContext")
                    .build()
            )
            .addFunction(find.build())
            .build()
        return fileOf(definition.finderClassName, finderClass)
    }

    // Registers the finder with TestamentDocumentRecognition
    private fun finderModuleFile(): FileSpec {
        val moduleClass = TypeSpec.classBuilder(definition.finderModuleClassName)
            .addModifiers(KModifier.ABSTRACT)
            .addAnnotation(RecognitionNames.module)
            .addAnnotation(
                AnnotationSpec.builder(RecognitionNames.installIn).addMember("%T::class", RecognitionNames.singletonComponent).build()
            )
            .addFunction(
                FunSpec.builder("bind${definition.finderClassName.simpleName}")
                    .addModifiers(KModifier.ABSTRACT)
                    .addAnnotation(RecognitionNames.binds)
                    .addAnnotation(RecognitionNames.intoSet)
                    .addParameter("finder", definition.finderClassName)
                    .returns(RecognitionNames.testamentDocumentCandidateFinder)
                    .build()
            )
            .build()
        return fileOf(definition.finderModuleClassName, moduleClass)
    }

    /**
     * A data class with one constructor property per member, then [extraProperties]; nested groups become
     * nested data classes.
     */
    private fun dataClass(
        className: ClassName,
        members: List<DefinitionMember>,
        extraProperties: List<PropertySpec> = emptyList(),
        leafType: (LeafField) -> TypeName,
    ): TypeSpec.Builder {
        val builder = TypeSpec.classBuilder(className).addModifiers(KModifier.DATA)
        val properties = members.map { member ->
            when (member) {
                is LeafField -> PropertySpec.builder(member.propertyName, leafType(member)).initializer(member.propertyName).build()
                is NestedGroup -> {
                    val nestedClassName = className.nestedClass(member.className)
                    builder.addType(dataClass(nestedClassName, member.members, leafType = leafType).build())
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
        extraArguments: String? = null,
        leafValue: (LeafField) -> String,
    ): CodeBlock {
        val code = CodeBlock.builder().add("%T(\n⇥", className)
        members.forEach { member ->
            when (member) {
                is LeafField -> code.add("%N = %L,\n", member.propertyName, leafValue(member))
                is NestedGroup -> code.add(
                    "%N = %L,\n",
                    member.propertyName,
                    construction(className.nestedClass(member.className), member.members, leafValue = leafValue),
                )
            }
        }
        extraArguments?.let { code.add("%L,\n", it) }
        return code.add("⇤)").build()
    }

    /** `bankName, account.number, account.currentBalance` */
    private fun leafAccessList() = definition.leafFields.joinToString { it.propertyPath.joinToString(".") }

    private fun candidateListOf(valueType: TypeName) = LIST.parameterizedBy(RecognitionNames.fieldCandidate.parameterizedBy(valueType))

    private fun fileOf(className: ClassName, type: TypeSpec) =
        FileSpec.builder(className).addType(type).build()
}
