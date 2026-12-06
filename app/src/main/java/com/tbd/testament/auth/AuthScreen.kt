package com.tbd.testament.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tbd.testament.R
import com.tbd.testament.ui.theme.TestamentTheme

private const val OTP_LENGTH = 6

/** Connects the sign-in screen to its ViewModel. */
@Composable
fun AuthRoute(
    onAuthSuccess: () -> Unit,
    authViewModel: AuthViewModel = hiltViewModel()
) {
    val authState by authViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Always call the latest callback, even if the caller passes a new lambda
    val currentOnAuthSuccess by rememberUpdatedState(onAuthSuccess)

    // Runs only when the step changes, not on every loading or error update
    LaunchedEffect(authState.step) {
        if (authState.step is AuthStep.Authenticated) {
            currentOnAuthSuccess()
        }
    }

    AuthScreen(
        authState = authState,
        onSubmitId = { id -> authViewModel.submitId(id, context.findActivity()) },
        onVerifyOtp = authViewModel::verifyOtp,
        onResendOtp = { authViewModel.resendOtp(context.findActivity()) },
        onConfirmEmail = authViewModel::confirmEmail,
        onStartOver = authViewModel::reset
    )
}

/** The sign-in UI. Takes plain state and callbacks, so it works in previews and tests. */
@Composable
fun AuthScreen(
    authState: AuthState,
    onSubmitId: (String) -> Unit,
    onVerifyOtp: (String) -> Unit,
    onResendOtp: () -> Unit,
    onConfirmEmail: (String) -> Unit,
    onStartOver: () -> Unit
) {
    // Survive rotation
    var id by rememberSaveable { mutableStateOf("") }
    var otp by rememberSaveable { mutableStateOf("") }
    var confirmEmail by rememberSaveable { mutableStateOf("") }

    val errorMessage = authState.exception?.let { stringResource(it.errorCode.messageRes) }
    val enabled = !authState.isLoading

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        when (val step = authState.step) {
            AuthStep.EnterId -> EnterIdStep(
                id = id,
                onIdChange = { id = it },
                enabled = enabled,
                errorMessage = errorMessage,
                onSubmit = { onSubmitId(id) }
            )

            is AuthStep.EnterOtp -> EnterOtpStep(
                phoneNumber = step.phoneNumber,
                otp = otp,
                onOtpChange = { otp = it },
                enabled = enabled,
                errorMessage = errorMessage,
                onVerify = { onVerifyOtp(otp) },
                onResend = {
                    otp = ""
                    onResendOtp()
                },
                onChangeNumber = {
                    otp = ""
                    onStartOver()
                }
            )

            is AuthStep.VerifyEmail -> VerifyEmailStep(
                email = step.email,
                errorMessage = errorMessage,
                enabled = enabled,
                onChangeEmail = onStartOver
            )

            is AuthStep.ConfirmEmail -> ConfirmEmailStep(
                email = confirmEmail,
                onEmailChange = { confirmEmail = it },
                enabled = enabled,
                errorMessage = errorMessage,
                onSubmit = { onConfirmEmail(confirmEmail) },
                onStartOver = onStartOver
            )

            // AuthRoute moves on to the next screen
            AuthStep.Authenticated -> Unit
        }

        if (authState.isLoading) {
            Spacer(modifier = Modifier.height(16.dp))
            CircularProgressIndicator()
        }
    }
}

@Composable
private fun ColumnScope.EnterIdStep(
    id: String,
    onIdChange: (String) -> Unit,
    enabled: Boolean,
    errorMessage: String?,
    onSubmit: () -> Unit
) {
    AuthTextField(
        value = id,
        onValueChange = onIdChange,
        label = stringResource(R.string.auth_id_label),
        placeholder = stringResource(R.string.auth_id_placeholder),
        keyboardType = KeyboardType.Email,
        enabled = enabled,
        errorMessage = errorMessage,
        onDone = onSubmit
    )

    Button(
        onClick = onSubmit,
        enabled = enabled && id.isNotBlank(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(stringResource(R.string.auth_continue))
    }
}

@Composable
private fun ColumnScope.EnterOtpStep(
    phoneNumber: String,
    otp: String,
    onOtpChange: (String) -> Unit,
    enabled: Boolean,
    errorMessage: String?,
    onVerify: () -> Unit,
    onResend: () -> Unit,
    onChangeNumber: () -> Unit
) {
    Text(
        text = stringResource(R.string.auth_otp_sent, phoneNumber),
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(16.dp))

    AuthTextField(
        value = otp,
        onValueChange = { onOtpChange(it.filter(Char::isDigit).take(OTP_LENGTH)) },
        label = stringResource(R.string.auth_otp_label),
        keyboardType = KeyboardType.NumberPassword,
        enabled = enabled,
        errorMessage = errorMessage,
        onDone = { if (otp.length == OTP_LENGTH) onVerify() }
    )

    Button(
        onClick = onVerify,
        enabled = enabled && otp.length == OTP_LENGTH,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(stringResource(R.string.auth_verify))
    }

    TextButton(onClick = onResend, enabled = enabled) {
        Text(stringResource(R.string.auth_resend_code))
    }

    TextButton(onClick = onChangeNumber) {
        Text(stringResource(R.string.auth_change_number))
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
        text = stringResource(R.string.auth_email_sent_title),
        style = MaterialTheme.typography.headlineSmall
    )

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = stringResource(R.string.auth_email_sent_body, email),
        textAlign = TextAlign.Center
    )

    // Shown if opening the link fails, e.g. it expired
    if (errorMessage != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = errorMessage, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
    }

    Spacer(modifier = Modifier.height(16.dp))

    TextButton(onClick = onChangeEmail, enabled = enabled) {
        Text(stringResource(R.string.auth_change_email))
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
        text = stringResource(R.string.auth_confirm_email_title),
        style = MaterialTheme.typography.headlineSmall
    )

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = stringResource(R.string.auth_confirm_email_body),
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(16.dp))

    AuthTextField(
        value = email,
        onValueChange = onEmailChange,
        label = stringResource(R.string.auth_email_label),
        keyboardType = KeyboardType.Email,
        enabled = enabled,
        errorMessage = errorMessage,
        onDone = onSubmit
    )

    Button(
        onClick = onSubmit,
        enabled = enabled && email.isNotBlank(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(stringResource(R.string.auth_continue))
    }

    TextButton(onClick = onStartOver, enabled = enabled) {
        Text(stringResource(R.string.auth_change_email))
    }
}

@Composable
private fun AuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType,
    enabled: Boolean,
    errorMessage: String?,
    onDone: () -> Unit,
    placeholder: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        shape = RoundedCornerShape(12.dp),
        singleLine = true,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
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

/** Phone sign-in needs an Activity for its reCAPTCHA check. */
private tailrec fun Context.findActivity(): Activity = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> error("Sign-in must be shown inside an Activity")
}

@Preview(showBackground = true)
@Composable
private fun EnterIdPreview() {
    TestamentTheme {
        Surface {
            AuthScreen(AuthState(), {}, {}, {}, {}, {})
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun EnterOtpPreview() {
    TestamentTheme {
        Surface {
            AuthScreen(AuthState(step = AuthStep.EnterOtp("+91 99999 00000", "id")), {}, {}, {}, {}, {})
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun VerifyEmailPreview() {
    TestamentTheme {
        Surface {
            AuthScreen(AuthState(step = AuthStep.VerifyEmail("name@email.com")), {}, {}, {}, {}, {})
        }
    }
}
