package com.tbd.testament.documents.processor

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.TypeName

/** What a @TestamentDocumentDefinition object declares, read from its source. */
class DocumentDefinition(
    val definitionClassName: ClassName,
    val scorerClassName: ClassName,
    val members: List<DefinitionMember>,
) {
    /** `SavingsAccountDocument` → `SavingsAccount`. */
    val documentName = definitionClassName.simpleName.removeSuffix(DEFINITION_SUFFIX)
    val packageName: String = definitionClassName.packageName
    val documentClassName = ClassName(packageName, documentName)
    val candidateClassName = ClassName(packageName, "${documentName}Candidate")
    val finderClassName = ClassName(packageName, "${documentName}CandidateFinder")
    val finderModuleClassName = ClassName(packageName, "${documentName}CandidateFinderModule")

    /** Every field, nested ones included, in declaration order. */
    val leafFields: List<LeafField> = members.flatMap { it.leafFields() }

    companion object {
        const val DEFINITION_SUFFIX = "Document"
    }
}

sealed interface DefinitionMember {

    /** The property name in the generated classes. */
    val propertyName: String

    fun leafFields(): List<LeafField>
}

/**
 * A `Field<T>` property.
 *
 * @property ownerClassName the definition object (or nested object) that declares it
 * @property propertyPath property names from the generated root class down to this field, e.g. [account, number]
 */
class LeafField(
    override val propertyName: String,
    val valueTypeName: TypeName,
    val ownerClassName: ClassName,
    val propertyPath: List<String>,
) : DefinitionMember {

    /** A local variable name unique within the document, e.g. `accountNumber`. */
    val variableName = propertyPath.first() + propertyPath.drop(1).joinToString("") { it.replaceFirstChar(Char::uppercase) }

    override fun leafFields() = listOf(this)
}

/** A nested object, which becomes a nested class of the same name. */
class NestedGroup(
    val className: String,
    val members: List<DefinitionMember>,
) : DefinitionMember {

    override val propertyName = propertyNameOf(className)

    override fun leafFields() = members.flatMap { it.leafFields() }

    companion object {
        /** `Account` → `account`. */
        fun propertyNameOf(className: String) = className.replaceFirstChar(Char::lowercase)
    }
}
