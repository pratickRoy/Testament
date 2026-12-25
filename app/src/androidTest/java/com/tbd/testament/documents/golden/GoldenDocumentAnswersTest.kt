package com.tbd.testament.documents.golden

import org.junit.Assert.assertEquals
import org.junit.Test

/** On a device, since org.json is only stubbed in JVM unit tests. */
class GoldenDocumentAnswersTest {

    @Test
    fun readsBackWhatItWrites() {
        val answers = GoldenDocumentAnswers(
            documentTypeName = "SavingsAccount",
            fieldAnswersByPath = mapOf(
                "bankName" to GoldenFieldAnswer("Axis Bank", wrongValues = listOf("Canara Bank", "HDFC Bank")),
                "account.number" to GoldenFieldAnswer("912010012345678", wrongValues = emptyList()),
                "account.currentBalance" to GoldenFieldAnswer(null, wrongValues = listOf("1250.50")),
            ),
        )

        assertEquals(answers, GoldenDocumentAnswers.fromJson(answers.toJson()))
    }

    @Test
    fun readsBackNoDocumentType() {
        val answers = GoldenDocumentAnswers(documentTypeName = null, fieldAnswersByPath = emptyMap())

        assertEquals(answers, GoldenDocumentAnswers.fromJson(answers.toJson()))
    }
}
