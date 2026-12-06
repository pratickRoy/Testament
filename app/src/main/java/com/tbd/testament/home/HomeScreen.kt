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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.tbd.testament.R
import com.tbd.testament.auth.data.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    val userEmail: String? = authRepository.currentUserEmail

    fun signOut() = authRepository.signOut()
}

/** Connects the home destination to session state and the sign-out action. */
@Composable
fun HomeRoute(
    onSignedOut: () -> Unit,
    homeViewModel: HomeViewModel = hiltViewModel()
) {
    HomeScreen(
        userEmail = homeViewModel.userEmail,
        onSignOut = {
            homeViewModel.signOut()
            onSignedOut()
        }
    )
}

@Composable
fun HomeScreen(userEmail: String?, onSignOut: () -> Unit) {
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
        Button(onClick = onSignOut) {
            Text(stringResource(R.string.home_sign_out))
        }
    }
}
