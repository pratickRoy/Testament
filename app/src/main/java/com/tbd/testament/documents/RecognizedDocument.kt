package com.tbd.testament.documents

import java.math.BigDecimal

/** A document whose type was recognized and whose fields were found. */
sealed interface RecognizedDocument

data class SavingsAccount(
    val bankName: String,
    val accountNumber: String,
    val currentBalance: BigDecimal,
) : RecognizedDocument
