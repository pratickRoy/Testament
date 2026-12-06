package com.tbd.testament

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.tbd.testament.authentication.AuthenticationRoute
import com.tbd.testament.authentication.AuthenticationViewModel
import com.tbd.testament.home.HomeRoute

private object Routes {
    const val AUTHENTICATION = "auth"
    const val HOME = "home"
}

@Composable
fun TestamentNavigationHost(
    authenticationViewModel: AuthenticationViewModel,
    navigationController: NavHostController = rememberNavController(),
) {
    NavHost(navController = navigationController, startDestination = Routes.AUTHENTICATION) {

        // Already signed-in users pass straight through: AuthenticationViewModel starts at Authenticated
        composable(Routes.AUTHENTICATION) {
            AuthenticationRoute(
                authenticationViewModel = authenticationViewModel,
                onAuthenticated = {
                    navigationController.navigate(Routes.HOME) {
                        popUpTo(Routes.AUTHENTICATION) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.HOME) {
            HomeRoute(
                authenticationViewModel = authenticationViewModel,
                onSignedOut = {
                    navigationController.navigate(Routes.AUTHENTICATION) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                }
            )
        }
    }
}
