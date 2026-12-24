package com.tbd.testament.documents.golden

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class GoldenTestCaseScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val initialForm = GoldenTestCaseForm(
        documentTypeNames = listOf("SavingsAccount"),
        documentTypeName = "SavingsAccount",
        fields = listOf(
            GoldenFieldForm("bankName", listOf("Axis Bank", "Canara Bank"), GoldenFieldChoice.FoundValue("Axis Bank")),
            GoldenFieldForm("account.currentBalance", emptyList(), GoldenFieldChoice.TypedValue("")),
        ),
    )

    /** Shows the form wired to a local copy of its state, like the view model would, and returns what Save saved. */
    private fun showForm(): () -> GoldenDocumentAnswers? {
        var form by mutableStateOf(initialForm)
        var savedAnswers: GoldenDocumentAnswers? = null
        composeRule.setContent {
            GoldenTestCaseScreen(
                state = GoldenTestCaseState(GoldenTestCaseStep.Editing(form)),
                onChooseDocumentType = { form = form.copy(documentTypeName = it, fields = emptyList()) },
                onChooseFieldAnswer = { path, choice -> form = form.copy(fields = form.fields.map { if (it.path == path) it.copy(choice = choice) else it }) },
                onSave = { savedAnswers = form.toAnswers() },
                onClose = {},
            )
        }
        return { savedAnswers }
    }

    @Test
    fun startsOnWhatTheAppFound() {
        showForm()

        composeRule.onNodeWithText("SavingsAccount").assertIsSelected()
        composeRule.onNodeWithText("Axis Bank").assertIsSelected()
    }

    @Test
    fun savesOnlyOnceEveryTypedValueIsFilledIn() {
        val savedAnswers = showForm()

        composeRule.onNodeWithText("Save test case").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("Right value").performScrollTo().performTextInput("1250.50")
        composeRule.onNodeWithText("Save test case").performScrollTo().assertIsEnabled().performClick()

        assertEquals(GoldenFieldAnswer("1250.50", wrongValues = emptyList()), savedAnswers()?.fieldAnswersByPath?.get("account.currentBalance"))
    }

    @Test
    fun choosingAnotherFoundValueSavesTheFirstAsWrong() {
        val savedAnswers = showForm()

        composeRule.onNodeWithText("Canara Bank").performClick()
        composeRule.onNodeWithText("Right value").performScrollTo().performTextInput("1250.50")
        composeRule.onNodeWithText("Save test case").performScrollTo().performClick()

        assertEquals(GoldenFieldAnswer("Canara Bank", wrongValues = listOf("Axis Bank")), savedAnswers()?.fieldAnswersByPath?.get("bankName"))
    }

    @Test
    fun noneOfTheseSavesNoDocumentType() {
        val savedAnswers = showForm()

        composeRule.onNodeWithText("None of these").performClick()
        composeRule.onNodeWithText("Save test case").performScrollTo().performClick()

        assertEquals(GoldenDocumentAnswers(null, emptyMap()), savedAnswers())
    }
}
