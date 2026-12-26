package com.tbd.testament.home

import android.content.Intent
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tbd.testament.R
import com.tbd.testament.authentication.AuthenticationStep
import com.tbd.testament.authentication.AuthenticationViewModel
import com.tbd.testament.documents.DocumentPhotosScreen
import com.tbd.testament.documents.DocumentStep
import com.tbd.testament.documents.DocumentViewModel
import com.tbd.testament.documents.SavingsAccount
import com.tbd.testament.documents.golden.GoldenTestCaseScreen
import com.tbd.testament.documents.golden.GoldenTestCaseStep
import com.tbd.testament.documents.golden.GoldenTestCaseViewModel
import com.tbd.testament.documents.golden.goldenTestCaseShareIntent
import java.text.NumberFormat
import java.util.Locale

private val DOCUMENT_MIME_TYPES = arrayOf("application/pdf", "image/*")

/**
 * Connects the home destination to session state, the sign-out action, document recognition, and saving a read
 * document as a golden test case.
 */
@Composable
fun HomeRoute(
    authenticationViewModel: AuthenticationViewModel,
    onSignedOut: () -> Unit,
    documentViewModel: DocumentViewModel = hiltViewModel(),
    goldenTestCaseViewModel: GoldenTestCaseViewModel = hiltViewModel(),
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
    val photoTaker = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), documentViewModel::photoTaken)

    val goldenTestCaseState by goldenTestCaseViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val canTakePhotos = remember { Intent(MediaStore.ACTION_IMAGE_CAPTURE).resolveActivity(context.packageManager) != null }
    val shareTitle = stringResource(R.string.golden_test_case_share_title)
    LaunchedEffect(goldenTestCaseState.step) {
        val sharing = goldenTestCaseState.step as? GoldenTestCaseStep.Sharing ?: return@LaunchedEffect
        context.startActivity(goldenTestCaseShareIntent(sharing.caseFiles, shareTitle))
        goldenTestCaseViewModel.close()
    }

    if (signedIn == null) return

    val takingPhotos = documentState.step as? DocumentStep.TakingPhotos
    if (takingPhotos != null) {
        DocumentPhotosScreen(
            photoUris = takingPhotos.photoUris,
            onAddPage = { photoTaker.launch(documentViewModel.newPhotoUri()) },
            onRemovePage = documentViewModel::removePhoto,
            onDone = documentViewModel::finishPhotos,
            onCancel = documentViewModel::cancelPhotos,
        )
        return
    }

    if (goldenTestCaseState.step is GoldenTestCaseStep.Editing) {
        GoldenTestCaseScreen(
            state = goldenTestCaseState,
            onChooseDocumentType = goldenTestCaseViewModel::chooseDocumentType,
            onChooseField = goldenTestCaseViewModel::chooseField,
            onShare = goldenTestCaseViewModel::share,
            onClose = goldenTestCaseViewModel::close,
        )
        return
    }

    val lastReadDocument = documentState.lastReadDocument
    HomeScreen(
        userEmail = signedIn.email,
        documentStep = documentState.step,
        isReadingDocument = documentState.isLoading,
        documentErrorMessage = documentState.exception?.let { stringResource(it.errorCode.messageResource) },
        isSigningOut = authenticationState.isLoading,
        signOutErrorMessage = authenticationState.exception?.let { stringResource(it.errorCode.messageResource) },
        onUploadDocument = { documentPicker.launch(DOCUMENT_MIME_TYPES) },
        onTakePhoto = if (canTakePhotos) { { photoTaker.launch(documentViewModel.newPhotoUri()) } } else null,
        onSaveTestCase = lastReadDocument?.let { { goldenTestCaseViewModel.open(it) } },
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
    onTakePhoto: (() -> Unit)?,
    onSaveTestCase: (() -> Unit)?,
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
        // Only when a camera app can take the photo
        if (onTakePhoto != null) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = onTakePhoto, enabled = !isReadingDocument) {
                Text(stringResource(R.string.home_take_photo))
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        when {
            isReadingDocument -> {
                CircularProgressIndicator()
                Text(stringResource(R.string.home_reading_document))
            }
            documentErrorMessage != null ->
                Text(documentErrorMessage, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            else -> {
                DocumentResult(documentStep)
                // Once a document has been read
                if (onSaveTestCase != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = onSaveTestCase) {
                        Text(stringResource(R.string.home_save_test_case))
                    }
                }
            }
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

@Composable
private fun DocumentResult(documentStep: DocumentStep) {
    when (documentStep) {
        // The photos have their own screen
        DocumentStep.ChooseDocument, is DocumentStep.TakingPhotos -> Unit
        is DocumentStep.DocumentUnrecognized ->
            Text(stringResource(R.string.home_document_unrecognized, documentStep.documentName), textAlign = TextAlign.Center)
        // Choosing between candidates comes later
        is DocumentStep.DocumentNeedsChoice ->
            Text(stringResource(R.string.home_document_needs_choice, documentStep.documentName), textAlign = TextAlign.Center)
        is DocumentStep.DocumentRecognized -> when (val document = documentStep.document) {
            is SavingsAccount -> SavingsAccountDetails(documentStep.documentName, document)
            // Every generated document type gets its own details card here
            else -> Text(stringResource(R.string.home_document_unrecognized, documentStep.documentName), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SavingsAccountDetails(documentName: String, savingsAccount: SavingsAccount) {
    val balanceFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(stringResource(R.string.savings_account_title), style = MaterialTheme.typography.titleMedium)
            Text(documentName, style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(12.dp))
            DocumentField(stringResource(R.string.savings_account_bank_name), savingsAccount.bankName)
            DocumentField(stringResource(R.string.savings_account_account_number), savingsAccount.account.number)
            DocumentField(
                stringResource(R.string.savings_account_current_balance),
                balanceFormat.format(savingsAccount.account.currentBalance)
            )
        }
    }
}

@Composable
private fun DocumentField(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
