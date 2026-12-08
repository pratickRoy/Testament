package com.tbd.testament

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.tbd.testament.authentication.AuthenticationViewModel
import com.tbd.testament.ui.theme.TestamentTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val authenticationViewModel: AuthenticationViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The activity-scoped view model already received the link before a configuration change.
        if (savedInstanceState == null) handleEmailLink(intent)

        setContent {
            TestamentTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    TestamentNavigationHost(authenticationViewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleEmailLink(intent)
    }

    private fun handleEmailLink(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) {
            intent.dataString?.let(authenticationViewModel::openEmailLink)
        }
    }
}
