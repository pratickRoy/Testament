package com.tbd.testament

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.tbd.testament.auth.AuthRoute
import com.tbd.testament.home.HomeRoute

private object Routes {
    const val AUTHENTICATION = "auth"
    const val HOME = "home"
}

@Composable
fun TestamentNavigationHost(navigationController: NavHostController = rememberNavController()) {
    NavHost(navController = navigationController, startDestination = Routes.AUTHENTICATION) {

        // Already signed-in users pass straight through: AuthViewModel starts at Authenticated
        composable(Routes.AUTHENTICATION) {
            AuthRoute(
                onAuthSuccess = {
                    navigationController.navigate(Routes.HOME) {
                        popUpTo(Routes.AUTHENTICATION) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.HOME) {
            HomeRoute(
                onSignedOut = {
                    navigationController.navigate(Routes.AUTHENTICATION) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                }
            )
        }
    }
}
