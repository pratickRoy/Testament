package com.tbd.testament

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.tbd.testament.auth.AuthRoute
import com.tbd.testament.home.HomeRoute

private object Routes {
    const val AUTH = "auth"
    const val HOME = "home"
}

@Composable
fun TestamentNavHost(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = Routes.AUTH) {

        // Already signed-in users pass straight through: AuthViewModel starts at Authenticated
        composable(Routes.AUTH) {
            AuthRoute(
                onAuthSuccess = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.AUTH) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.HOME) {
            HomeRoute(
                onSignedOut = {
                    navController.navigate(Routes.AUTH) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                }
            )
        }
    }
}
