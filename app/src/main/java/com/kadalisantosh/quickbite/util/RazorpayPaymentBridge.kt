package com.kadalisantosh.quickbite.util

import android.app.Activity
import android.util.Log
import com.razorpay.Checkout
import com.razorpay.PaymentData
import org.json.JSONObject

data class PaymentSuccessResult(
  val paymentId: String,
  val orderId: String,
  val signature: String,
)

data class PaymentFailureResult(
  val code: Int,
  val message: String,
)

object RazorpayPaymentBridge {
  private const val TAG = "RazorpayBridge"
  private var onSuccessCallback: ((PaymentSuccessResult) -> Unit)? = null
  private var onErrorCallback: ((PaymentFailureResult) -> Unit)? = null

  fun startPayment(
    activity: Activity,
    keyId: String,
    razorpayOrderId: String,
    amountInPaise: Int,
    canteenName: String,
    customerName: String,
    customerEmail: String,
    customerPhone: String,
    onSuccess: (PaymentSuccessResult) -> Unit,
    onError: (PaymentFailureResult) -> Unit,
  ) {
    this.onSuccessCallback = onSuccess
    this.onErrorCallback = onError

    try {
      Checkout.preload(activity.applicationContext)
      val checkout = Checkout()
      val validKey = keyId.trim().ifBlank { "rzp_test_U1WGhPfztyvRk4" }
      checkout.setKeyID(validKey)

      val options = JSONObject().apply {
        put("name", canteenName.ifBlank { "QuickBite Campus Canteen" })
        put("description", "QuickBite Food Order Checkout")
        put("currency", "INR")
        put("amount", amountInPaise.coerceAtLeast(100))

        // Authoritative Razorpay Server Order ID
        if (razorpayOrderId.isNotBlank() && !razorpayOrderId.startsWith("order_sim_")) {
          put("order_id", razorpayOrderId.trim())
        }
        put("theme.color", "#F59E0B") // Matches DrawerAmber brand color

        val prefill = JSONObject().apply {
          val cleanEmail = customerEmail.trim()
          if (cleanEmail.contains("@") && cleanEmail.contains(".")) {
            put("email", cleanEmail)
          }

          val digitsOnly = customerPhone.filter { it.isDigit() }
          if (digitsOnly.length >= 10) {
            put("contact", if (digitsOnly.length == 10) "+91$digitsOnly" else digitsOnly)
          }

          val cleanName = customerName.trim()
          if (cleanName.isNotBlank() && !cleanName.equals("guest", ignoreCase = true)) {
            put("name", cleanName)
          }
        }
        put("prefill", prefill)

        val retryObj = JSONObject().apply {
          put("enabled", true)
          put("max_count", 2)
        }
        put("retry", retryObj)
      }

      checkout.open(activity, options)
    } catch (e: Exception) {
      Log.e(TAG, "Error starting Razorpay checkout: ${e.message}", e)
      onError(
        PaymentFailureResult(
          code = -1,
          message = e.localizedMessage ?: "Failed to launch payment checkout",
        )
      )
    }
  }

  fun notifySuccess(paymentId: String?, paymentData: PaymentData?) {
    val pId = paymentId?.ifBlank { null } ?: paymentData?.paymentId ?: ""
    val oId = paymentData?.orderId ?: ""
    val sig = paymentData?.signature ?: ""
    Log.d(TAG, "Payment success callback: paymentId=$pId, orderId=$oId")
    onSuccessCallback?.invoke(
      PaymentSuccessResult(
        paymentId = pId,
        orderId = oId,
        signature = sig,
      )
    )
    clearCallbacks()
  }

  fun notifyError(code: Int, response: String?, paymentData: PaymentData?) {
    Log.e(TAG, "Payment error callback: code=$code, response=$response")
    val msg = try {
      val raw = if (!response.isNullOrBlank() && response.startsWith("{")) {
        val json = JSONObject(response)
        val err = json.optJSONObject("error")
        err?.optString("description")?.takeIf {
          it.isNotBlank() && !it.equals("undefined", ignoreCase = true) && !it.equals("null", ignoreCase = true)
        } ?: response
      } else {
        response
      }
      val cleaned = raw?.trim().orEmpty()
      when {
        cleaned.isBlank() ||
          cleaned.equals("undefined", ignoreCase = true) ||
          cleaned.equals("null", ignoreCase = true) ||
          cleaned.startsWith("{") -> {
          if (code == Checkout.PAYMENT_CANCELED || code == 0 || code == 2) {
            "Payment was cancelled before completion."
          } else {
            "Payment could not be completed due to a network or gateway issue."
          }
        }
        code == Checkout.PAYMENT_CANCELED || code == 0 || code == 2 -> {
          "Payment was cancelled before completion."
        }
        else -> cleaned
      }
    } catch (_: Exception) {
      if (code == Checkout.PAYMENT_CANCELED || code == 0 || code == 2) {
        "Payment was cancelled before completion."
      } else {
        "Payment could not be completed due to a network or gateway issue."
      }
    }
    onErrorCallback?.invoke(
      PaymentFailureResult(
        code = code,
        message = msg,
      )
    )
    clearCallbacks()
  }

  private fun clearCallbacks() {
    onSuccessCallback = null
    onErrorCallback = null
  }
}
