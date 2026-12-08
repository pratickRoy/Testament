package com.tbd.testament.authentication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tbd.testament.R
import com.tbd.testament.ui.theme.TestamentTheme

/** Connects the sign-in destination to its ViewModel and reports successful sign-in to navigation. */
@Composable
fun AuthenticationRoute(
    authenticationViewModel: AuthenticationViewModel,
    onAuthenticated: () -> Unit,
) {
    val authenticationState by authenticationViewModel.state.collectAsStateWithLifecycle()

    // Always call the latest callback, even if the caller passes a new lambda
    val currentOnAuthenticated by rememberUpdatedState(onAuthenticated)

    // Runs only when the step changes, not on every loading or error update
    LaunchedEffect(authenticationState.step) {
        if (authenticationState.step is AuthenticationStep.Authenticated) {
            currentOnAuthenticated()
        }
    }

    AuthenticationScreen(
        authenticationState = authenticationState,
        onSubmitEmail = authenticationViewModel::submitEmail,
        onConfirmEmail = authenticationViewModel::confirmEmail,
        onStartOver = authenticationViewModel::startOver
    )
}

/** The sign-in UI. Takes plain state and callbacks, so it works in previews and tests. */
@Composable
fun AuthenticationScreen(
    authenticationState: AuthenticationState,
    onSubmitEmail: (String) -> Unit,
    onConfirmEmail: (String) -> Unit,
    onStartOver: () -> Unit
) {
    // Survive rotation
    var email by rememberSaveable { mutableStateOf("") }
    var confirmEmail by rememberSaveable { mutableStateOf("") }

    val errorMessage = authenticationState.exception?.let { stringResource(it.errorCode.messageResource) }
    val enabled = !authenticationState.isLoading

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        when (val step = authenticationState.step) {
            AuthenticationStep.EnterEmail -> EnterEmailStep(
                email = email,
                onEmailChange = { email = it },
                enabled = enabled,
                errorMessage = errorMessage,
                onSubmit = { onSubmitEmail(email) }
            )

            is AuthenticationStep.VerifyEmail -> VerifyEmailStep(
                email = step.email,
                errorMessage = errorMessage,
                enabled = enabled,
                onChangeEmail = onStartOver
            )

            is AuthenticationStep.ConfirmEmail -> ConfirmEmailStep(
                email = confirmEmail,
                onEmailChange = { confirmEmail = it },
                enabled = enabled,
                errorMessage = errorMessage,
                onSubmit = { onConfirmEmail(confirmEmail) },
                onStartOver = onStartOver
            )

            // AuthenticationRoute moves on to the next screen
            is AuthenticationStep.Authenticated -> Unit
        }

        if (authenticationState.isLoading) {
            Spacer(modifier = Modifier.height(16.dp))
            CircularProgressIndicator()
        }
    }
}

@Composable
private fun ColumnScope.EnterEmailStep(
    email: String,
    onEmailChange: (String) -> Unit,
    enabled: Boolean,
    errorMessage: String?,
    onSubmit: () -> Unit
) {
    EmailTextField(
        value = email,
        onValueChange = onEmailChange,
        placeholder = stringResource(R.string.authentication_email_placeholder),
        enabled = enabled,
        errorMessage = errorMessage,
        onDone = onSubmit
    )

    Button(
        onClick = onSubmit,
        enabled = enabled && email.isNotBlank(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(stringResource(R.string.authentication_continue))
    }
}

@Composable
private fun ColumnScope.VerifyEmailStep(
    email: String,
    errorMessage: String?,
    enabled: Boolean,
    onChangeEmail: () -> Unit
) {
    Text(
        text = stringResource(R.string.authentication_email_sent_title),
        style = MaterialTheme.typography.headlineSmall
    )

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = stringResource(R.string.authentication_email_sent_body, email),
        textAlign = TextAlign.Center
    )

    // Shown if opening the link fails, e.g. it expired
    if (errorMessage != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = errorMessage, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
    }

    Spacer(modifier = Modifier.height(16.dp))

    TextButton(onClick = onChangeEmail, enabled = enabled) {
        Text(stringResource(R.string.authentication_change_email))
    }
}

@Composable
private fun ColumnScope.ConfirmEmailStep(
    email: String,
    onEmailChange: (String) -> Unit,
    enabled: Boolean,
    errorMessage: String?,
    onSubmit: () -> Unit,
    onStartOver: () -> Unit
) {
    Text(
        text = stringResource(R.string.authentication_confirm_email_title),
        style = MaterialTheme.typography.headlineSmall
    )

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = stringResource(R.string.authentication_confirm_email_body),
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(16.dp))

    EmailTextField(
        value = email,
        onValueChange = onEmailChange,
        enabled = enabled,
        errorMessage = errorMessage,
        onDone = onSubmit
    )

    Button(
        onClick = onSubmit,
        enabled = enabled && email.isNotBlank(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(stringResource(R.string.authentication_continue))
    }

    TextButton(onClick = onStartOver, enabled = enabled) {
        Text(stringResource(R.string.authentication_change_email))
    }
}

@Composable
private fun EmailTextField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    errorMessage: String?,
    onDone: () -> Unit,
    placeholder: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.authentication_email_label)) },
        placeholder = placeholder?.let { { Text(it) } },
        shape = RoundedCornerShape(12.dp),
        singleLine = true,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        isError = errorMessage != null,
        supportingText = {
            if (errorMessage != null) {
                Text(text = errorMessage, color = MaterialTheme.colorScheme.error)
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun EnterEmailPreview() {
    TestamentTheme {
        Surface {
            AuthenticationScreen(AuthenticationState(), {}, {}, {})
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun VerifyEmailPreview() {
    TestamentTheme {
        Surface {
            AuthenticationScreen(AuthenticationState(step = AuthenticationStep.VerifyEmail("name@email.com")), {}, {}, {})
        }
    }
}
