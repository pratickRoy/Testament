package com.tbd.testament.documents

import java.math.BigDecimal

/** A document whose type was recognized and whose fields were all found. */
sealed interface RecognizedDocument

data class SavingsAccount(
    val bankName: String,
    val accountNumber: String,
    val currentBalance: BigDecimal,
) : RecognizedDocument

/** Finds one document type in a document's text and layout. Returns null unless every field is found. */
fun interface DocumentRecognizer {
    fun recognize(document: Document): RecognizedDocument?
}

object DocumentRecognition {

    private val recognizers: List<DocumentRecognizer> = listOf(SavingsAccountRecognizer)

    /** The first document type that fully matches, or null when none does. */
    fun recognize(document: Document): RecognizedDocument? =
        recognizers.firstNotNullOfOrNull { it.recognize(document) }
}
