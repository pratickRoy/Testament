package com.tbd.testament.documents.golden

import org.junit.Assert.assertEquals
import org.junit.Test

/** On a device, since org.json is only stubbed in JVM unit tests. */
class GoldenDocumentAnswersTest {

    @Test
    fun readsBackWhatItWrites() {
        val answers = GoldenDocumentAnswers(
            documentTypeName = "SavingsAccount",
            fieldValuesByPath = mapOf("bankName" to "Axis Bank", "account.number" to "912010012345678", "account.currentBalance" to null),
        )

        assertEquals(answers, GoldenDocumentAnswers.fromJson(answers.toJson()))
    }

    @Test
    fun readsBackNoDocumentType() {
        val answers = GoldenDocumentAnswers(documentTypeName = null, fieldValuesByPath = emptyMap())

        assertEquals(answers, GoldenDocumentAnswers.fromJson(answers.toJson()))
    }
}
