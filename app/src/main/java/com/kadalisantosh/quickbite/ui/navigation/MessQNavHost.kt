// MessQNavHost: Navigation component defining application routes and screen transitions
package com.kadalisantosh.quickbite.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navDeepLink
import androidx.compose.ui.platform.LocalContext
import com.kadalisantosh.quickbite.data.session.SessionManager
import com.kadalisantosh.quickbite.ui.screens.CampusCanteenSplashScreen
import com.kadalisantosh.quickbite.ui.screens.ForgotPasswordScreen
import com.kadalisantosh.quickbite.ui.screens.MainScreen
import com.kadalisantosh.quickbite.ui.screens.ModernSignInScreen
import com.kadalisantosh.quickbite.ui.screens.NoInternetScreen
import com.kadalisantosh.quickbite.ui.screens.OwnerDashboardScreen
import com.kadalisantosh.quickbite.ui.screens.OwnerLoginScreen
import com.kadalisantosh.quickbite.ui.screens.ResetPasswordScreen
import com.kadalisantosh.quickbite.ui.screens.WelcomeOnboardingScreen
import com.kadalisantosh.quickbite.ui.state.CanteenAppState
import com.kadalisantosh.quickbite.ui.state.rememberCanteenAppState
import com.kadalisantosh.quickbite.ui.viewmodel.OwnerViewModel
import com.kadalisantosh.quickbite.util.NetworkUtils

@Composable
fun MessQNavHost(
  navController: NavHostController = rememberNavController(),
  appState: CanteenAppState = rememberCanteenAppState(),
  ownerViewModel: OwnerViewModel = viewModel(),
  ownerDashboardViewModel: com.kadalisantosh.quickbite.ui.viewmodel.OwnerDashboardViewModel = viewModel(),
  deepLinkDestination: String? = null,
  modifier: Modifier = Modifier,
) {
  val currentOwner by ownerViewModel.currentOwner.collectAsState()

  NavHost(
    navController = navController,
    startDestination = MessQDestinations.SPLASH,
    modifier = modifier,
  ) {
    composable(MessQDestinations.SPLASH) {
      val context = LocalContext.current
      CampusCanteenSplashScreen(
        onLoadingFinished = {
          val isOnline = NetworkUtils.isOnline(context) && com.kadalisantosh.quickbite.util.NetworkMonitor.isCurrentlyOnline()
          if (!isOnline) {
            try {
              navController.navigate(MessQDestinations.NO_INTERNET) {
                popUpTo(MessQDestinations.SPLASH) { inclusive = true }
                launchSingleTop = true
              }
            } catch (e: Exception) {
              android.util.Log.e("MessQNavHost", "No internet navigation error: ${e.message}", e)
            }
            return@CampusCanteenSplashScreen
          }

          val nextDestination = if (!deepLinkDestination.isNullOrBlank()) {
            deepLinkDestination
          } else if (com.kadalisantosh.quickbite.ui.viewmodel.AuthViewModel.deepLinkToken.isNotBlank()) {
            MessQDestinations.RESET_PASSWORD
          } else {
            when {
              SessionManager.isStudentLoggedIn() -> MessQDestinations.STUDENT_MAIN
              SessionManager.isOwnerLoggedIn() -> MessQDestinations.OWNER_MAIN
              else -> MessQDestinations.WELCOME
            }
          }
          try {
            navController.navigate(nextDestination) {
              popUpTo(MessQDestinations.SPLASH) { inclusive = true }
              launchSingleTop = true
            }
          } catch (e: Exception) {
            android.util.Log.e("MessQNavHost", "Splash navigation error: ${e.message}", e)
          }
        }
      )
    }

    composable(MessQDestinations.NO_INTERNET) {
      NoInternetScreen(
        onRetrySuccess = {
          val nextDestination = when {
            SessionManager.isStudentLoggedIn() -> MessQDestinations.STUDENT_MAIN
            SessionManager.isOwnerLoggedIn() -> MessQDestinations.OWNER_MAIN
            else -> MessQDestinations.WELCOME
          }
          try {
            navController.navigate(nextDestination) {
              popUpTo(MessQDestinations.NO_INTERNET) { inclusive = true }
              launchSingleTop = true
            }
          } catch (e: Exception) {
            android.util.Log.e("MessQNavHost", "Retry navigation error: ${e.message}", e)
          }
        }
      )
    }

    composable(MessQDestinations.WELCOME) {
      WelcomeOnboardingScreen(
        onNavigateToSignIn = {
          navController.navigate("${MessQDestinations.SIGN_IN}?register=false")
        },
        onNavigateToSignUp = {
          navController.navigate("${MessQDestinations.SIGN_IN}?register=true")
        },
        onExploreAsGuest = {
          appState.logoutUser()
          navController.navigate(MessQDestinations.STUDENT_MAIN) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
          }
        },
      )
    }

    composable("${MessQDestinations.SIGN_IN}?register={register}") { backStackEntry ->
      val isRegister = backStackEntry.arguments?.getString("register")?.toBoolean() ?: false
      ModernSignInScreen(
        onBack = {
          navController.popBackStack()
        },
        onLoginSuccess = { profile ->
          appState.loginUser(profile)
          navController.navigate(MessQDestinations.STUDENT_MAIN) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
          }
        },
        onNavigateToOwnerLogin = {
          navController.navigate(MessQDestinations.OWNER_LOGIN)
        },
        onNavigateToForgotPassword = {
          navController.navigate(MessQDestinations.FORGOT_PASSWORD)
        },
        isRegisterDefault = isRegister,
      )
    }

    composable(MessQDestinations.OWNER_LOGIN) {
      OwnerLoginScreen(
        viewModel = ownerViewModel,
        onBack = {
          navController.popBackStack()
        },
        onLoginSuccess = { ownerDoc ->
          SessionManager.saveOwnerSession(ownerDoc)
          ownerDashboardViewModel.setOwner(ownerDoc)
          navController.navigate(MessQDestinations.OWNER_MAIN) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
          }
        },
        onNavigateToForgotPassword = {
          navController.navigate(MessQDestinations.FORGOT_PASSWORD)
        },
        onNavigateToOtp = { emailArg ->
          try {
            val encoded = java.net.URLEncoder.encode(emailArg, "UTF-8")
            navController.navigate("${MessQDestinations.OWNER_OTP}?email=$encoded")
          } catch (e: Exception) {
            navController.navigate("${MessQDestinations.OWNER_OTP}?email=$emailArg")
          }
        },
      )
    }

    composable(
      route = "${MessQDestinations.OWNER_OTP}?email={email}",
      arguments = listOf(
        androidx.navigation.navArgument("email") {
          type = androidx.navigation.NavType.StringType
          defaultValue = ""
        }
      )
    ) { backStackEntry ->
      val rawEmail = backStackEntry.arguments?.getString("email").orEmpty()
      val decodedEmail = try {
        java.net.URLDecoder.decode(rawEmail, "UTF-8")
      } catch (e: Exception) {
        rawEmail
      }

      androidx.compose.runtime.LaunchedEffect(decodedEmail) {
        ownerViewModel.goToEmailOtp(decodedEmail)
      }

      OwnerLoginScreen(
        viewModel = ownerViewModel,
        initialEmail = decodedEmail,
        onBack = {
          ownerViewModel.backToCredentials()
          navController.popBackStack()
        },
        onLoginSuccess = { ownerDoc ->
          SessionManager.saveOwnerSession(ownerDoc)
          ownerDashboardViewModel.setOwner(ownerDoc)
          navController.navigate(MessQDestinations.OWNER_MAIN) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
          }
        },
        onNavigateToForgotPassword = {
          navController.navigate(MessQDestinations.FORGOT_PASSWORD)
        },
      )
    }

    composable(MessQDestinations.OWNER_OTP) {
      OwnerLoginScreen(
        viewModel = ownerViewModel,
        onBack = {
          ownerViewModel.backToCredentials()
          navController.popBackStack()
        },
        onLoginSuccess = { ownerDoc ->
          SessionManager.saveOwnerSession(ownerDoc)
          ownerDashboardViewModel.setOwner(ownerDoc)
          navController.navigate(MessQDestinations.OWNER_MAIN) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
          }
        },
        onNavigateToForgotPassword = {
          navController.navigate(MessQDestinations.FORGOT_PASSWORD)
        },
      )
    }

    composable(MessQDestinations.FORGOT_PASSWORD) {
      ForgotPasswordScreen(
        onBackToLogin = {
          navController.popBackStack()
        },
      )
    }

    composable(
      route = MessQDestinations.RESET_PASSWORD,
      deepLinks = listOf(
        navDeepLink { uriPattern = "quickbite://reset-password.*" },
        navDeepLink { uriPattern = "messq://reset-password.*" },
        navDeepLink { uriPattern = "quickbite://auth-callback.*" },
        navDeepLink { uriPattern = "messq://auth-callback.*" },
        navDeepLink { uriPattern = "http://.*/api/auth/reset-password.*" },
        navDeepLink { uriPattern = "https://.*/api/auth/reset-password.*" },
      ),
    ) {
      ResetPasswordScreen(
        onNavigateToLogin = {
          navController.navigate("${MessQDestinations.SIGN_IN}?register=false") {
            popUpTo(MessQDestinations.WELCOME) { inclusive = false }
            launchSingleTop = true
          }
        },
        onNavigateToForgotPassword = {
          navController.navigate(MessQDestinations.FORGOT_PASSWORD) {
            popUpTo(MessQDestinations.RESET_PASSWORD) { inclusive = true }
          }
        },
      )
    }

    composable(MessQDestinations.STUDENT_MAIN) {
      MainScreen(
        appState = appState,
        onLogout = {
          appState.logoutUser()
          navController.navigate(MessQDestinations.WELCOME) {
            popUpTo(MessQDestinations.STUDENT_MAIN) { inclusive = true }
          }
        },
      )
    }

    composable(MessQDestinations.OWNER_MAIN) {
      val effectiveOwner = currentOwner
        ?: ownerDashboardViewModel.currentOwner.value
        ?: SessionManager.getOwnerSession()
      OwnerDashboardScreen(
        owner = effectiveOwner,
        appState = appState,
        dashboardViewModel = ownerDashboardViewModel,
        onLogout = {
          ownerViewModel.logout()
          navController.navigate(MessQDestinations.WELCOME) {
            popUpTo(MessQDestinations.OWNER_MAIN) { inclusive = true }
          }
        },
        onNavigateToManageItems = {
          navController.navigate(MessQDestinations.OWNER_ITEMS)
        },
        onNavigateToInventory = {
          navController.navigate(MessQDestinations.OWNER_INVENTORY)
        },
        onNavigateToOrders = {
          navController.navigate(MessQDestinations.OWNER_ORDERS)
        },
      )
    }

    composable(MessQDestinations.OWNER_ITEMS) {
      val effectiveOwner = currentOwner
        ?: ownerDashboardViewModel.currentOwner.value
        ?: SessionManager.getOwnerSession()
      val canteenId = effectiveOwner?.canteenId?.ifBlank { null } ?: "canteen_33"
      com.kadalisantosh.quickbite.ui.screens.ManageItemsScreen(
        canteenId = canteenId,
        onBack = { navController.popBackStack() },
      )
    }

    composable(MessQDestinations.OWNER_INVENTORY) {
      val effectiveOwner = currentOwner
        ?: ownerDashboardViewModel.currentOwner.value
        ?: SessionManager.getOwnerSession()
      val canteenId = effectiveOwner?.canteenId?.ifBlank { null } ?: "canteen_33"
      com.kadalisantosh.quickbite.ui.screens.InventoryScreen(
        canteenId = canteenId,
        onBack = { navController.popBackStack() },
      )
    }

    composable(MessQDestinations.OWNER_ORDERS) {
      val effectiveOwner = currentOwner
        ?: ownerDashboardViewModel.currentOwner.value
        ?: SessionManager.getOwnerSession()
      val canteenId = effectiveOwner?.canteenId?.ifBlank { null } ?: "canteen_33"
      com.kadalisantosh.quickbite.ui.screens.OwnerOrdersScreen(
        canteenId = canteenId,
        onBack = { navController.popBackStack() },
        onNavigateToOrderDetails = { orderId ->
          navController.navigate("${MessQDestinations.OWNER_ORDER_DETAILS}/$orderId")
        },
        dashboardViewModel = ownerDashboardViewModel,
      )
    }

    composable("${MessQDestinations.OWNER_ORDER_DETAILS}/{orderId}") { backStackEntry ->
      val orderId = backStackEntry.arguments?.getString("orderId") ?: ""
      com.kadalisantosh.quickbite.ui.screens.OwnerOrderDetailsScreen(
        orderId = orderId,
        onBack = { navController.popBackStack() },
        dashboardViewModel = ownerDashboardViewModel,
      )
    }
  }
}
