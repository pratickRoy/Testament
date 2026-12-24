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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tbd.testament.R

/** The debug build's "Save as test case" form, then where the case was saved. */
@Composable
fun GoldenTestCaseScreen(
    state: GoldenTestCaseState,
    onChooseDocumentType: (String?) -> Unit,
    onChooseFieldAnswer: (path: String, choice: GoldenFieldChoice) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    when (val step = state.step) {
        GoldenTestCaseStep.Closed -> Unit
        is GoldenTestCaseStep.Editing -> GoldenTestCaseFormContent(
            form = step.form,
            isSaving = state.isLoading,
            errorMessage = state.exception?.let { stringResource(it.errorCode.messageResource) },
            onChooseDocumentType = onChooseDocumentType,
            onChooseFieldAnswer = onChooseFieldAnswer,
            onSave = onSave,
            onCancel = onClose,
        )
        is GoldenTestCaseStep.Saved -> Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.golden_test_case_saved, step.caseName, step.folderPath), textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onClose) { Text(stringResource(R.string.golden_test_case_done)) }
        }
    }
}

@Composable
private fun GoldenTestCaseFormContent(
    form: GoldenTestCaseForm,
    isSaving: Boolean,
    errorMessage: String?,
    onChooseDocumentType: (String?) -> Unit,
    onChooseFieldAnswer: (path: String, choice: GoldenFieldChoice) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text(stringResource(R.string.golden_test_case_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.golden_test_case_explanation), style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(16.dp))

        Text(stringResource(R.string.golden_test_case_document_type), style = MaterialTheme.typography.titleMedium)
        form.documentTypeNames.forEach { documentTypeName ->
            ChoiceRow(documentTypeName, selected = form.documentTypeName == documentTypeName) { onChooseDocumentType(documentTypeName) }
        }
        ChoiceRow(stringResource(R.string.golden_test_case_no_document_type), selected = form.documentTypeName == null) {
            onChooseDocumentType(null)
        }

        form.fields.forEach { field ->
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            FieldAnswer(field) { choice -> onChooseFieldAnswer(field.path, choice) }
        }

        Spacer(modifier = Modifier.height(24.dp))
        if (errorMessage != null) {
            Text(errorMessage, color = MaterialTheme.colorScheme.error)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onCancel, enabled = !isSaving) { Text(stringResource(R.string.golden_test_case_cancel)) }
            Button(onClick = onSave, enabled = form.isComplete && !isSaving) { Text(stringResource(R.string.golden_test_case_save)) }
        }
    }
}

/** A field's found values, then "something else" with a text box, then "not on this document". */
@Composable
private fun FieldAnswer(field: GoldenFieldForm, onChoose: (GoldenFieldChoice) -> Unit) {
    Text(field.path, style = MaterialTheme.typography.titleMedium)
    field.foundValues.forEach { foundValue ->
        ChoiceRow(foundValue, selected = field.choice == GoldenFieldChoice.FoundValue(foundValue)) {
            onChoose(GoldenFieldChoice.FoundValue(foundValue))
        }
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
private fun ChoiceRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, onClick = onSelect, role = Role.RadioButton).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(label)
    }
}
