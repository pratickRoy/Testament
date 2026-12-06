package com.tbd.testament

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.tbd.testament.auth.data.AuthRepository
import com.tbd.testament.auth.data.EmailLinkInbox
import com.tbd.testament.ui.theme.TestamentTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var emailLinkInbox: EmailLinkInbox
    @Inject lateinit var authRepository: AuthRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Only on a fresh start, so rotating doesn't handle the same link twice
        if (savedInstanceState == null) handleLink(intent)

        setContent {
            TestamentTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    TestamentNavigationHost()
                }
            }
        }
    }

    // The app was already open (launchMode singleTask) when a sign-in link was tapped
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    private fun handleLink(intent: Intent?) {
        val uri = intent?.data?.toString() ?: return
        if (!authRepository.isSignedIn) emailLinkInbox.deliver(uri)
    }
}
