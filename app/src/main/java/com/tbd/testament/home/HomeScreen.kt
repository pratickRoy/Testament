package com.tbd.testament.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tbd.testament.R
import com.tbd.testament.authentication.AuthenticationStep
import com.tbd.testament.authentication.AuthenticationViewModel
import com.tbd.testament.documents.DocumentStep
import com.tbd.testament.documents.DocumentText
import com.tbd.testament.documents.DocumentViewModel

private val DOCUMENT_MIME_TYPES = arrayOf("application/pdf", "image/*")

/** Connects the home destination to session state, the sign-out action, and document reading. */
@Composable
fun HomeRoute(
    authenticationViewModel: AuthenticationViewModel,
    onSignedOut: () -> Unit,
    documentViewModel: DocumentViewModel = hiltViewModel(),
) {
    val authenticationState by authenticationViewModel.state.collectAsStateWithLifecycle()
    val signedIn = authenticationState.step as? AuthenticationStep.Authenticated
    val currentOnSignedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(signedIn) {
        if (signedIn == null) currentOnSignedOut()
    }

    val documentState by documentViewModel.state.collectAsStateWithLifecycle()
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pickedUri ->
        if (pickedUri != null) documentViewModel.readDocument(pickedUri)
    }

    if (signedIn == null) return

    HomeScreen(
        userEmail = signedIn.email,
        documentStep = documentState.step,
        isReadingDocument = documentState.isLoading,
        documentErrorMessage = documentState.exception?.let { stringResource(it.errorCode.messageResource) },
        isSigningOut = authenticationState.isLoading,
        signOutErrorMessage = authenticationState.exception?.let { stringResource(it.errorCode.messageResource) },
        onUploadDocument = { documentPicker.launch(DOCUMENT_MIME_TYPES) },
        onSignOut = authenticationViewModel::signOut,
    )
}

@Composable
fun HomeScreen(
    userEmail: String?,
    documentStep: DocumentStep,
    isReadingDocument: Boolean,
    documentErrorMessage: String?,
    isSigningOut: Boolean,
    signOutErrorMessage: String?,
    onUploadDocument: () -> Unit,
    onSignOut: () -> Unit,
) {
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
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onUploadDocument, enabled = !isReadingDocument) {
            Text(stringResource(R.string.home_upload_document))
        }
        Spacer(modifier = Modifier.height(16.dp))
        when {
            isReadingDocument -> {
                CircularProgressIndicator()
                Text(stringResource(R.string.home_reading_document))
            }
            documentErrorMessage != null ->
                Text(documentErrorMessage, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            documentStep is DocumentStep.DocumentRead -> DocumentTextPreview(documentStep.documentText)
        }
        Spacer(modifier = Modifier.height(24.dp))
        OutlinedButton(onClick = onSignOut, enabled = !isSigningOut) {
            Text(stringResource(R.string.home_sign_out))
        }
        if (signOutErrorMessage != null) {
            Text(signOutErrorMessage, color = MaterialTheme.colorScheme.error)
        }
    }
}

/** Shows the raw text read from a document, so we can see what recognition rules will have to work with. */
@Composable
private fun DocumentTextPreview(documentText: DocumentText) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(documentText.documentName, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = documentText.text,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())
            )
        }
    }
}
