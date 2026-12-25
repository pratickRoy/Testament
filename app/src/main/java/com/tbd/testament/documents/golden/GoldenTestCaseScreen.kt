package com.tbd.testament.documents.golden

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.tbd.testament.R
import com.tbd.testament.documents.SavingsAccount
import com.tbd.testament.documents.recognition.TestamentDocument
import com.tbd.testament.ui.theme.TestamentTheme

/** The debug build's "Save as test case" form: QA confirms or corrects the type and each field, then shares the case. */
@Composable
fun GoldenTestCaseScreen(
    state: GoldenTestCaseState,
    onChooseDocumentType: (Class<out TestamentDocument>?) -> Unit,
    onChooseField: (path: String, choice: GoldenFieldChoice) -> Unit,
    onShare: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val editing = state.step as? GoldenTestCaseStep.Editing ?: return
    val form = editing.form
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text(stringResource(R.string.golden_test_case_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.golden_test_case_explanation), style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(16.dp))

        DocumentTypeChoice(form, onChooseDocumentType)
        form.fields.forEach { field ->
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            FieldChoice(field) { choice -> onChooseField(field.path, choice) }
        }

        Spacer(modifier = Modifier.height(24.dp))
        state.exception?.let { Text(stringResource(it.errorCode.messageResource), color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onClose, enabled = !state.isLoading) { Text(stringResource(R.string.golden_test_case_cancel)) }
            Button(onClick = onShare, enabled = form.isComplete && !state.isLoading) { Text(stringResource(R.string.golden_test_case_share)) }
        }
    }
}

/** Every type QA can choose, then "none of these". */
@Composable
private fun DocumentTypeChoice(form: GoldenTestCaseForm, onChoose: (Class<out TestamentDocument>?) -> Unit) {
    Text(stringResource(R.string.golden_test_case_document_type), style = MaterialTheme.typography.titleMedium)
    form.documentTypes.forEach { documentType ->
        ChoiceRow(documentType.simpleName, selected = form.documentType == documentType) { onChoose(documentType) }
    }
    ChoiceRow(stringResource(R.string.golden_test_case_no_document_type), selected = form.documentType == null) { onChoose(null) }
}

/** A field's options with their score and rules, then "something else" with a text box, then "not on this document". */
@Composable
private fun FieldChoice(field: GoldenFieldForm, onChoose: (GoldenFieldChoice) -> Unit) {
    Text(field.path, style = MaterialTheme.typography.titleMedium)
    field.options.forEach { option ->
        val choice = GoldenFieldChoice.FoundValue(option.value)
        val foundBy = stringResource(R.string.golden_test_case_option_found_by, option.score, option.ruleNames.joinToString())
        ChoiceRow(option.value, detail = foundBy, selected = field.choice == choice) { onChoose(choice) }
    }
    val typedValue = field.choice as? GoldenFieldChoice.TypedValue
    ChoiceRow(stringResource(R.string.golden_test_case_typed_value), selected = typedValue != null) {
        onChoose(GoldenFieldChoice.TypedValue(typedValue?.value.orEmpty()))
    }
    if (typedValue != null) {
        OutlinedTextField(
            value = typedValue.value,
            onValueChange = { onChoose(GoldenFieldChoice.TypedValue(it)) },
            label = { Text(stringResource(R.string.golden_test_case_typed_value_label)) },
            supportingText = { Text(stringResource(R.string.golden_test_case_typed_value_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    ChoiceRow(stringResource(R.string.golden_test_case_not_on_document), selected = field.choice == GoldenFieldChoice.NotOnDocument) {
        onChoose(GoldenFieldChoice.NotOnDocument)
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, detail: String? = null, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, onClick = onSelect, role = Role.RadioButton).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(label)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

// Interactive in Android Studio's preview: choices change the form as the view model would, with made-up values
@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun GoldenTestCasePreview() {
    var form by remember {
        mutableStateOf(
            GoldenTestCaseForm(
                documentTypes = listOf(SavingsAccount::class.java),
                documentType = SavingsAccount::class.java,
                fields = listOf(
                    GoldenFieldForm(
                        "bankName",
                        listOf(GoldenFieldOption("IDFC FIRST Bank", 0.9, listOf("bank name", "IFSC code")), GoldenFieldOption("Canara Bank", 0.8, listOf("IFSC code"))),
                        GoldenFieldChoice.FoundValue("IDFC FIRST Bank"),
                    ),
                    GoldenFieldForm(
                        "account.number",
                        listOf(GoldenFieldOption("912010012345678", 0.9, listOf("account number label"))),
                        GoldenFieldChoice.FoundValue("912010012345678"),
                    ),
                    GoldenFieldForm("account.currentBalance", emptyList(), GoldenFieldChoice.TypedValue("")),
                ),
            )
        )
    }
    TestamentTheme {
        Surface {
            GoldenTestCaseScreen(
                state = GoldenTestCaseState(GoldenTestCaseStep.Editing(form)),
                onChooseDocumentType = { form = form.copy(documentType = it, fields = if (it == null) emptyList() else form.fields) },
                onChooseField = { path, choice -> form = form.copy(fields = form.fields.map { if (it.path == path) it.copy(choice = choice) else it }) },
                onShare = {},
                onClose = {},
            )
        }
    }
}
