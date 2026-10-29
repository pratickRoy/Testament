package com.tbd.testament.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbd.testament.MainActivity

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit = {},
    authViewModel: AuthViewModel = viewModel()
) {

    val authState by authViewModel.authState.collectAsState()

    val activity = LocalContext.current as MainActivity

    var id by remember { mutableStateOf("") }
    var phoneOtp by remember { mutableStateOf("") }

    LaunchedEffect(authState) {
        if (authState is AuthState.Success) {
            onAuthSuccess();
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        IdTextField(
            value = id,
            onValueChange = { newVal -> id = newVal },
            enabled = authState is AuthState.AuthIdInputRequest || authState is AuthState.Error,
            errorMessage = (authState as? AuthState.Error)?.message,
            onDone = { authViewModel.submitId(id, activity) }
        )
    }
}

@Composable
fun IdTextField(
    value : String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    errorMessage: String? = null,
    onDone: () -> Unit
) {

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text("Enter Email/Phone")},
        placeholder = { Text("name@email.com or +91993421....")},
        shape = RoundedCornerShape(12.dp),
        singleLine = true,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(
            onDone = { onDone() }
        ),
        isError = errorMessage != null,
        supportingText = {
            if (errorMessage != null) {
                Text(text = errorMessage, color = MaterialTheme.colorScheme.error)
            }
        }
    )
}