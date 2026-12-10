// Main Activity: Initializes core application services, real-time WebSockets, push notifications, and navigation host
package com.kadalisantosh.quickbite

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.runtime.collectAsState
import androidx.navigation.compose.rememberNavController
import com.kadalisantosh.quickbite.data.firebase.FirebaseConfig
import com.kadalisantosh.quickbite.data.session.SessionManager
import com.kadalisantosh.quickbite.ui.navigation.MessQDestinations
import com.kadalisantosh.quickbite.ui.navigation.MessQNavHost
import com.kadalisantosh.quickbite.ui.screens.MainScreen
import com.kadalisantosh.quickbite.ui.screens.NoInternetScreen
import com.kadalisantosh.quickbite.ui.state.rememberCanteenAppState
import com.kadalisantosh.quickbite.ui.theme.MyApplicationTheme
import com.kadalisantosh.quickbite.ui.viewmodel.AuthViewModel
import com.razorpay.Checkout
import com.razorpay.PaymentData
import com.razorpay.PaymentResultWithDataListener
import com.kadalisantosh.quickbite.util.RazorpayPaymentBridge
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), PaymentResultWithDataListener {
  private val TAG = "MainActivity"
  private var pendingDeepLinkRoute by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    Checkout.preload(applicationContext)
    SessionManager.initialize(applicationContext)
    FirebaseConfig.initialize(applicationContext)
    com.kadalisantosh.quickbite.util.NetworkMonitor.initialize(applicationContext)
    com.kadalisantosh.quickbite.data.api.ApiClient.initialize(applicationContext)

    processPasswordResetDeepLink(intent)

    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
      if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
      }
    }

    // Connect to Quick Bite real-time WebSockets
    com.kadalisantosh.quickbite.data.api.WebSocketManager.connect()

    // Resume background order tracking if an active order exists
    val activeOrderId = SessionManager.getActiveOrderId()
    if (!activeOrderId.isNullOrBlank()) {
      val token = SessionManager.getActiveOrderToken()
      val canteenId = SessionManager.getActiveOrderCanteenId()
      val studentId = SessionManager.getStudentSession()?.registrationNumber ?: ""
      com.kadalisantosh.quickbite.data.service.OrderStatusNotificationService.start(
        context = applicationContext,
        orderId = activeOrderId,
        tokenNumber = token,
        canteenId = canteenId,
        studentId = studentId
      )
    }

    // Sync FCM Token to Backend if available
    FirebaseConfig.messaging?.token?.addOnCompleteListener { task ->
      if (task.isSuccessful && !task.result.isNullOrBlank()) {
        val fcmToken: String = task.result ?: return@addOnCompleteListener
        Log.i(TAG, "Current FCM Token retrieved: $fcmToken")
        val currentUid = SessionManager.getUserSession()?.uid
        if (!currentUid.isNullOrBlank()) {
          kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
              com.kadalisantosh.quickbite.data.api.ApiClient.apiService.updateUserFcmToken(
                currentUid,
                com.kadalisantosh.quickbite.data.api.FcmTokenDto(fcmToken = fcmToken)
              )
            } catch (e: Exception) {
              Log.w(TAG, "FCM token sync skipped: ${e.message}")
            }
          }
        }
      }
    }

    // Pre-warm backend connection asynchronously to eliminate cold-start lag
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
      try {
        com.kadalisantosh.quickbite.data.api.ApiClient.apiService.getHealth()
      } catch (_: Exception) {}
    }

    enableEdgeToEdge()
    setContent {
      MyApplicationTheme {
        AppEntry(
          deepLinkDestination = pendingDeepLinkRoute,
          onDeepLinkHandled = { pendingDeepLinkRoute = null },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    processPasswordResetDeepLink(intent)
  }

  override fun onPaymentSuccess(razorpayPaymentId: String?, paymentData: PaymentData?) {
    Log.i(TAG, "Razorpay payment success: $razorpayPaymentId, orderId: ${paymentData?.orderId}")
    RazorpayPaymentBridge.notifySuccess(razorpayPaymentId, paymentData)
  }

  override fun onPaymentError(code: Int, response: String?, paymentData: PaymentData?) {
    Log.w(TAG, "Razorpay payment failed or cancelled: code=$code, response=$response")
    RazorpayPaymentBridge.notifyError(code, response, paymentData)
  }

  private fun processPasswordResetDeepLink(intent: Intent?) {
    if (intent == null) return
    val data = intent.data ?: return
    Log.i(TAG, "Incoming intent deep link: $data")

    val uriStr = data.toString().lowercase()
    val isRecovery = uriStr.contains("reset-password") ||
        uriStr.contains("auth-callback") ||
        uriStr.contains("type=recovery") ||
        uriStr.contains("recovery")

    if (isRecovery) {
      val token = data.getQueryParameter("token") ?: ""
      var email = data.getQueryParameter("email") ?: ""
      if (email.isBlank()) {
        email = SessionManager.getPendingResetEmail().orEmpty()
      }
      if (token.isNotBlank()) {
        AuthViewModel.setDeepLinkInfo(token, email)
      }
      pendingDeepLinkRoute = MessQDestinations.RESET_PASSWORD
    }
  }
}

/**
 * Top-level composable that hosts Navigation Compose:
 * Splash -> Role Selection (MESSQ) -> Student Login / Owner Login -> Respective Dashboards
 */
@Composable
fun AppEntry(
  deepLinkDestination: String? = null,
  onDeepLinkHandled: () -> Unit = {},
) {
  val appState = rememberCanteenAppState()
  val navController = rememberNavController()

  LaunchedEffect(deepLinkDestination) {
    if (!deepLinkDestination.isNullOrBlank()) {
      try {
        navController.navigate(deepLinkDestination) {
          popUpTo(MessQDestinations.SPLASH) { inclusive = true }
          launchSingleTop = true
        }
        onDeepLinkHandled()
      } catch (e: Exception) {
        Log.e("AppEntry", "Deep link navigation error: ${e.message}")
      }
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    MessQNavHost(
      navController = navController,
      appState = appState,
      deepLinkDestination = deepLinkDestination,
    )
  }
}

@Preview(showBackground = true)
@Composable
fun AppEntryPreview() {
  MyApplicationTheme {
    MainScreen()
  }
}
