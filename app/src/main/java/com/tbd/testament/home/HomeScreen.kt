package com.tbd.testament.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tbd.testament.R
import com.tbd.testament.authentication.AuthenticationStep
import com.tbd.testament.authentication.AuthenticationViewModel

/** Connects the home destination to session state and the sign-out action. */
@Composable
fun HomeRoute(
    authenticationViewModel: AuthenticationViewModel,
    onSignedOut: () -> Unit,
) {
    val authenticationState by authenticationViewModel.state.collectAsStateWithLifecycle()
    val signedIn = authenticationState.step as? AuthenticationStep.Authenticated
    val currentOnSignedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(signedIn) {
        if (signedIn == null) currentOnSignedOut()
    }

    if (signedIn == null) return

    HomeScreen(
        userEmail = signedIn.email,
        isSigningOut = authenticationState.isLoading,
        errorMessage = authenticationState.exception?.let { stringResource(it.errorCode.messageResource) },
        onSignOut = authenticationViewModel::signOut,
    )
}

@Composable
fun HomeScreen(userEmail: String?, isSigningOut: Boolean, errorMessage: String?, onSignOut: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (userEmail == null) {
                stringResource(R.string.home_signed_in)
            } else {
                stringResource(R.string.home_signed_in_as, userEmail)
            },
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onSignOut, enabled = !isSigningOut) {
            Text(stringResource(R.string.home_sign_out))
        }
        if (errorMessage != null) {
            Text(errorMessage, color = MaterialTheme.colorScheme.error)
        }
    }
}
