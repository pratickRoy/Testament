package com.tbd.testament.home

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tbd.testament.R
import com.tbd.testament.authentication.AuthenticationStep
import com.tbd.testament.authentication.AuthenticationViewModel

private const val PDF_MIME_TYPE = "application/pdf"

/** Connects the home destination to session state, the sign-out action, and PDF selection. */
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

    // Kept for the upcoming ML Kit extraction step, which will read the document from this URI
    var selectedPdfUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pickedUri ->
        if (pickedUri != null) selectedPdfUri = pickedUri
    }
    val context = LocalContext.current
    val selectedPdfName = remember(selectedPdfUri) {
        selectedPdfUri?.let { displayName(context, it) }
    }

    if (signedIn == null) return

    HomeScreen(
        userEmail = signedIn.email,
        selectedPdfName = selectedPdfName,
        isSigningOut = authenticationState.isLoading,
        errorMessage = authenticationState.exception?.let { stringResource(it.errorCode.messageResource) },
        onUploadPdf = { pdfPicker.launch(arrayOf(PDF_MIME_TYPE)) },
        onSignOut = authenticationViewModel::signOut,
    )
}

@Composable
fun HomeScreen(
    userEmail: String?,
    selectedPdfName: String?,
    isSigningOut: Boolean,
    errorMessage: String?,
    onUploadPdf: () -> Unit,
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
        Button(onClick = onUploadPdf) {
            Text(stringResource(R.string.home_upload_pdf))
        }
        if (selectedPdfName != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(stringResource(R.string.home_selected_pdf, selectedPdfName))
        }
        Spacer(modifier = Modifier.height(24.dp))
        OutlinedButton(onClick = onSignOut, enabled = !isSigningOut) {
            Text(stringResource(R.string.home_sign_out))
        }
        if (errorMessage != null) {
            Text(errorMessage, color = MaterialTheme.colorScheme.error)
        }
    }
}

/** Falls back to the URI's last path segment when the provider doesn't report a display name. */
private fun displayName(context: Context, documentUri: Uri): String {
    val queriedName = runCatching {
        context.contentResolver.query(documentUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
    return queriedName ?: documentUri.lastPathSegment ?: documentUri.toString()
}
