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
import com.tbd.testament.documents.SavingsAccount
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class GoldenTestCaseScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val initialForm = GoldenTestCaseForm(
        documentTypes = listOf(SavingsAccount::class.java),
        documentType = SavingsAccount::class.java,
        fields = listOf(
            GoldenFieldForm(
                "bankName",
                listOf(GoldenFieldOption("Axis Bank", 0.9, listOf("bank name", "IFSC code")), GoldenFieldOption("Canara Bank", 0.8, listOf("IFSC code"))),
                GoldenFieldChoice.FoundValue("Axis Bank"),
            ),
            GoldenFieldForm("account.currentBalance", emptyList(), GoldenFieldChoice.TypedValue("")),
        ),
    )

    /** Shows the form wired to a local copy of its state, like the view model would, and returns what Share shared. */
    private fun showForm(): () -> GoldenDocumentAnswers? {
        var form by mutableStateOf(initialForm)
        var sharedAnswers: GoldenDocumentAnswers? = null
        composeRule.setContent {
            GoldenTestCaseScreen(
                state = GoldenTestCaseState(GoldenTestCaseStep.Editing(form)),
                onChooseDocumentType = { form = form.copy(documentType = it, fields = emptyList()) },
                onChooseField = { path, choice -> form = form.copy(fields = form.fields.map { if (it.path == path) it.copy(choice = choice) else it }) },
                onShare = { sharedAnswers = form.toAnswers() },
                onClose = {},
            )
        }
        return { sharedAnswers }
    }

    @Test
    fun startsOnWhatTheAppFound() {
        showForm()

        composeRule.onNodeWithText("SavingsAccount").assertIsSelected()
        composeRule.onNodeWithText("Axis Bank").assertIsSelected()
    }

    @Test
    fun showsEachOptionsScoreAndRules() {
        showForm()

        composeRule.onNodeWithText("Score 0.90 · bank name, IFSC code").assertExists()
        composeRule.onNodeWithText("Score 0.80 · IFSC code").assertExists()
    }

    @Test
    fun sharesOnlyOnceEveryTypedValueIsFilledIn() {
        val sharedAnswers = showForm()

        composeRule.onNodeWithText("Share test case").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("Right value").performScrollTo().performTextInput("1250.50")
        composeRule.onNodeWithText("Share test case").performScrollTo().assertIsEnabled().performClick()

        assertEquals(GoldenDocumentAnswers("SavingsAccount", mapOf("bankName" to "Axis Bank", "account.currentBalance" to "1250.50")), sharedAnswers())
    }

    @Test
    fun choosingAnotherOptionSharesIt() {
        val sharedAnswers = showForm()

        composeRule.onNodeWithText("Canara Bank").performClick()
        composeRule.onNodeWithText("Right value").performScrollTo().performTextInput("1250.50")
        composeRule.onNodeWithText("Share test case").performScrollTo().performClick()

        assertEquals("Canara Bank", sharedAnswers()?.fieldValuesByPath?.get("bankName"))
    }

    @Test
    fun noneOfTheseSharesNoDocumentType() {
        val sharedAnswers = showForm()

        composeRule.onNodeWithText("None of these").performClick()
        composeRule.onNodeWithText("Share test case").performScrollTo().performClick()

        assertEquals(GoldenDocumentAnswers(null, emptyMap()), sharedAnswers())
    }
}
