// MongoRepository: Repository managing data synchronization between remote API and local storage
package com.kadalisantosh.quickbite.data.api

import android.util.Log
import com.kadalisantosh.quickbite.data.firebase.CanteenDocument
import com.kadalisantosh.quickbite.data.firebase.InventoryItem
import com.kadalisantosh.quickbite.data.firebase.ItemDocument
import com.kadalisantosh.quickbite.data.firebase.NotificationDocument
import com.kadalisantosh.quickbite.data.firebase.OrderDocument
import com.kadalisantosh.quickbite.data.firebase.OrderItemDocument
import com.kadalisantosh.quickbite.data.firebase.OwnerDocument
import com.kadalisantosh.quickbite.data.firebase.UserDocument
import com.kadalisantosh.quickbite.data.session.SessionManager
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

class MongoRepository(
  private val apiService: QuickbiteApiService = ApiClient.apiService,
) {
  private val TAG = "MongoRepository"

  companion object {
    private val defaultInstance by lazy { MongoRepository() }

    val cachedCanteens = java.util.concurrent.atomic.AtomicReference<List<CanteenDocument>?>(null)
    val cachedCanteenDetails = java.util.concurrent.ConcurrentHashMap<String, CanteenDocument>()
    val cachedCanteenItems = java.util.concurrent.ConcurrentHashMap<String, List<ItemDocument>>()
    val cachedCanteenOrders = java.util.concurrent.ConcurrentHashMap<String, List<OrderDocument>>()
    val cachedStudentOrders = java.util.concurrent.ConcurrentHashMap<String, List<OrderDocument>>()
    val cachedOrderDetails = java.util.concurrent.ConcurrentHashMap<String, OrderDocument>()

    fun getCachedOrder(orderId: String): OrderDocument? = cachedOrderDetails[orderId]

    suspend fun getCanteenQueue(canteenId: String): Result<CanteenQueueDto> =
      defaultInstance.getCanteenQueue(canteenId)

    suspend fun getCartQueue(canteenId: String, items: List<CartQueueItemRequestDto>): Result<CartQueueResponseDto> =
      defaultInstance.getCartQueue(canteenId, items)

    suspend fun updateOrderStatus(orderId: String, status: String): Result<Unit> =
      defaultInstance.updateOrderStatus(orderId, status)

    suspend fun acceptOrder(orderId: String): Result<MongoOrderDto> =
      defaultInstance.acceptOrder(orderId)

    suspend fun rejectOrder(orderId: String, reason: String): Result<MongoOrderDto> =
      defaultInstance.rejectOrder(orderId, reason)

    suspend fun confirmPayment(orderId: String): Result<MongoOrderDto> =
      defaultInstance.confirmPayment(orderId)

    suspend fun getOrderQueuePosition(orderId: String): Result<OrderQueuePositionDto> =
      defaultInstance.getOrderQueuePosition(orderId)

    suspend fun getOrder(orderId: String): Result<MongoOrderDto> =
      defaultInstance.getOrder(orderId)

    suspend fun getOrderReview(orderId: String): Result<OrderReviewResponseDto> =
      defaultInstance.getOrderReview(orderId)

    suspend fun submitOrderReview(
      orderId: String,
      studentId: String,
      userName: String,
      rating: Double,
      comment: String,
      canteenId: String = "",
    ): Result<OrderReviewResponseDto> =
      defaultInstance.submitOrderReview(orderId, studentId, userName, rating, comment, canteenId)

    suspend fun getCanteenReviews(canteenId: String): Result<CanteenReviewsResponseDto> =
      defaultInstance.getCanteenReviews(canteenId)

    suspend fun checkRepeatOrder(orderId: String): Result<RepeatOrderCheckResponseDto> =
      defaultInstance.checkRepeatOrder(orderId)

    suspend fun getOrderQr(orderId: String): Result<OrderQrResponseDto> =
      defaultInstance.getOrderQr(orderId)

    suspend fun getOrderBarcode(orderId: String): Result<OrderBarcodeResponseDto> =
      defaultInstance.getOrderBarcode(orderId)

    suspend fun verifyQrCode(token: String, ownerToken: String? = null): Result<VerifyQrResponseDto> =
      defaultInstance.verifyQrCode(token, ownerToken)

    suspend fun verifyBarcode(token: String, ownerToken: String? = null): Result<VerifyBarcodeResponseDto> =
      defaultInstance.verifyBarcode(token, ownerToken)

    suspend fun confirmPickup(tokenOrOrderId: String, ownerToken: String? = null): Result<ConfirmPickupResponseDto> =
      defaultInstance.confirmPickup(tokenOrOrderId, ownerToken)

    suspend fun getUserFavorites(uid: String): Result<List<String>> =
      defaultInstance.getUserFavorites(uid)

    suspend fun addFavorite(uid: String, itemId: String): Result<List<String>> =
      defaultInstance.addFavorite(uid, itemId)

    suspend fun removeFavorite(uid: String, itemId: String): Result<List<String>> =
      defaultInstance.removeFavorite(uid, itemId)
  }

  private fun parseErrorMessage(errorBody: String?, fallback: String): String {
    if (errorBody.isNullOrBlank()) return fallback
    return try {
      val json = org.json.JSONObject(errorBody)
      json.optString("error", json.optString("message", fallback))
    } catch (e: Exception) {
      fallback
    }
  }

  suspend fun loginUser(email: String, pass: String): Result<LoginResponseDto> {
    return runCatching {
      val res = apiService.loginUser(LoginRequestDto(email = email.trim(), password = pass))
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        val err = parseErrorMessage(res.errorBody()?.string(), "Login failed (${res.code()})")
        throw Exception(err)
      }
    }.onFailure { Log.e(TAG, "loginUser error: ${it.message}") }
  }

  suspend fun registerUser(request: RegisterRequestDto): Result<LoginResponseDto> {
    return runCatching {
      val res = apiService.registerUser(request)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        val err = parseErrorMessage(res.errorBody()?.string(), "Registration failed (${res.code()})")
        throw Exception(err)
      }
    }.onFailure { Log.e(TAG, "registerUser error: ${it.message}") }
  }

  suspend fun forgotPassword(email: String): Result<String> {
    return runCatching {
      val res = apiService.forgotPassword(ForgotPasswordRequestDto(email = email.trim()))
      if (res.isSuccessful && res.body() != null) {
        res.body()!!.message ?: "Password reset link sent to your email."
      } else {
        val err = parseErrorMessage(res.errorBody()?.string(), "Failed to send reset link (${res.code()})")
        throw Exception(err)
      }
    }.onFailure { Log.e(TAG, "forgotPassword error: ${it.message}") }
  }

  suspend fun resetPassword(token: String, email: String, newPassword: String): Result<String> {
    return runCatching {
      val res = apiService.resetPassword(ResetPasswordRequestDto(token = token.trim(), email = email.trim(), newPassword = newPassword))
      if (res.isSuccessful && res.body() != null) {
        res.body()!!.message ?: "Password reset successfully."
      } else {
        val err = parseErrorMessage(res.errorBody()?.string(), "Password reset failed (${res.code()})")
        throw Exception(err)
      }
    }.onFailure { Log.e(TAG, "resetPassword error: ${it.message}") }
  }

  suspend fun ownerLogin(email: String, pass: String): Result<OwnerLoginResponseDto> {
    return runCatching {
      val res = apiService.ownerLogin(OwnerLoginRequestDto(email = email.trim(), password = pass))
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        val err = parseErrorMessage(res.errorBody()?.string(), "Owner login failed (${res.code()})")
        throw Exception(err)
      }
    }.onFailure { Log.e(TAG, "ownerLogin error: ${it.message}") }
  }

  suspend fun ownerVerifyOtp(email: String, otp: String): Result<OwnerAuthSuccessResponseDto> {
    return runCatching {
      val res = apiService.ownerVerifyOtp(OwnerVerifyOtpRequestDto(email = email.trim(), otp = otp.trim()))
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        val err = parseErrorMessage(res.errorBody()?.string(), "OTP verification failed (${res.code()})")
        throw Exception(err)
      }
    }.onFailure { Log.e(TAG, "ownerVerifyOtp error: ${it.message}") }
  }

  suspend fun ownerResendOtp(email: String): Result<String> {
    return runCatching {
      val res = apiService.ownerResendOtp(OwnerResendOtpRequestDto(email = email.trim()))
      if (res.isSuccessful && res.body() != null) {
        res.body()!!.message ?: "OTP sent successfully."
      } else {
        val err = parseErrorMessage(res.errorBody()?.string(), "Failed to resend OTP (${res.code()})")
        throw Exception(err)
      }
    }.onFailure { Log.e(TAG, "ownerResendOtp error: ${it.message}") }
  }

  suspend fun getCanteens(): Result<List<MongoCanteenDto>> {
    return runCatching {
      val res = apiService.getCanteens()
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to fetch canteens: ${res.code()} ${res.message()}")
      }
    }.onFailure {
      Log.e(TAG, "getCanteens error: ${it.message}")
    }
  }

  suspend fun getCanteen(id: String): Result<MongoCanteenDto> {
    return runCatching {
      val res = apiService.getCanteen(id)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to fetch canteen $id: ${res.code()}")
      }
    }.onFailure {
      Log.e(TAG, "getCanteen error: ${it.message}")
    }
  }

  fun invalidateAllCaches() {
    cachedCanteens.set(null)
    cachedCanteenDetails.clear()
    cachedCanteenItems.clear()
    cachedCanteenOrders.clear()
    cachedStudentOrders.clear()
    cachedOrderDetails.clear()
  }

  fun invalidateCanteen(canteenId: String) {
    cachedCanteens.set(null)
    cachedCanteenDetails.remove(canteenId)
    cachedCanteenItems.remove(canteenId)
    cachedCanteenOrders.remove(canteenId)
  }

  suspend fun fetchFreshCanteens(): Result<List<CanteenDocument>> {
    return runCatching {
      val res = apiService.getCanteens()
      if (res.isSuccessful && res.body() != null) {
        val list = res.body()!!.map { it.toDocument() }
        cachedCanteens.set(list)
        list
      } else {
        throw Exception("Failed to fetch canteens: ${res.code()}")
      }
    }.onFailure {
      Log.e(TAG, "fetchFreshCanteens error: ${it.message}")
    }
  }

  suspend fun fetchFreshItems(canteenId: String): Result<List<ItemDocument>> {
    val effectiveId = canteenId.ifBlank { "canteen_33" }
    return runCatching {
      val res = apiService.getCanteenItems(effectiveId)
      if (res.isSuccessful && res.body() != null) {
        val items = res.body()!!.map { it.toDocument() }
        cachedCanteenItems[effectiveId] = items
        items
      } else {
        throw Exception("Failed to fetch items: ${res.code()}")
      }
    }.onFailure {
      Log.e(TAG, "fetchFreshItems error: ${it.message}")
    }
  }

  suspend fun fetchFreshStudentOrders(studentId: String): Result<List<OrderDocument>> {
    return runCatching {
      val res = apiService.getStudentOrders(studentId)
      if (res.isSuccessful && res.body() != null) {
        val orders = res.body()!!.map { it.toDocument() }
        cachedStudentOrders[studentId] = orders
        orders.forEach { cachedOrderDetails[it.orderId] = it }
        orders
      } else {
        throw Exception("Failed to fetch student orders: ${res.code()}")
      }
    }.onFailure {
      Log.e(TAG, "fetchFreshStudentOrders error: ${it.message}")
    }
  }

  suspend fun saveCanteen(canteen: MongoCanteenDto): Result<MongoCanteenDto> {
    return runCatching {
      val res = apiService.saveCanteen(canteen)
      if (res.isSuccessful && res.body() != null) {
        invalidateCanteen(canteen.id)
        res.body()!!
      } else {
        throw Exception("Failed to save canteen: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "saveCanteen error: ${it.message}") }
  }

  suspend fun updateCanteenStatus(canteenId: String, isOpen: Boolean, closeReason: String): Result<Unit> {
    return runCatching {
      val res = apiService.updateCanteenStatus(canteenId, StatusUpdateDto(isOpen = isOpen, closeReason = closeReason))
      if (!res.isSuccessful) throw Exception("Update canteen status failed: ${res.code()}")
      invalidateCanteen(canteenId)
    }.onFailure { Log.e(TAG, "updateCanteenStatus error: ${it.message}") }
  }

  suspend fun updateCanteenProfile(
    canteenId: String,
    imageUrl: String? = null,
    timings: String? = null,
    isOpen: Boolean? = null,
    closeReason: String? = null,
  ): Result<Unit> {
    return runCatching {
      val res = apiService.updateCanteenProfile(
        canteenId,
        ProfileUpdateDto(imageUrl = imageUrl, timings = timings, isOpen = isOpen, closeReason = closeReason)
      )
      if (!res.isSuccessful) throw Exception("Update canteen profile failed: ${res.code()}")
      invalidateCanteen(canteenId)
    }.onFailure { Log.e(TAG, "updateCanteenProfile error: ${it.message}") }
  }

  suspend fun getCanteenItems(canteenId: String): Result<List<MongoItemDto>> {
    val effectiveId = canteenId.ifBlank { "canteen_33" }
    return runCatching {
      val res = apiService.getCanteenItems(effectiveId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to fetch items: ${res.code()}")
      }
    }.onFailure {
      Log.e(TAG, "getCanteenItems error: ${it.message}")
    }
  }

  suspend fun saveItem(item: MongoItemDto): Result<MongoItemDto> {
    return runCatching {
      val res = apiService.saveItem(item)
      if (res.isSuccessful && res.body() != null) {
        item.canteenId?.let { cachedCanteenItems.remove(it) }
        res.body()!!
      } else {
        throw Exception("Failed to save item: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "saveItem error: ${it.message}") }
  }

  suspend fun updateItemStock(itemId: String, available: Boolean, stock: Int): Result<Unit> {
    return runCatching {
      val res = apiService.updateItemStock(itemId, StockUpdateDto(available = available, stock = stock))
      if (!res.isSuccessful) throw Exception("Update stock failed: ${res.code()}")
      cachedCanteenItems.clear()
    }.onFailure { Log.e(TAG, "updateItemStock error: ${it.message}") }
  }

  suspend fun updateItemAvailability(itemId: String, canteenId: String, available: Boolean): Result<Unit> {
    return runCatching {
      val res = apiService.updateItemAvailability(
        itemId,
        AvailabilityUpdateDto(available = available, canteenId = canteenId.ifBlank { null })
      )
      if (!res.isSuccessful) throw Exception("Update availability failed: ${res.code()}")
      // Update in-memory cached items for this canteen in-place so no full reload is needed
      val currentList = cachedCanteenItems[canteenId]
      if (currentList != null) {
        cachedCanteenItems[canteenId] = currentList.map {
          if (it.id == itemId) it.copy(available = available) else it
        }
      }
    }.onFailure { Log.e(TAG, "updateItemAvailability error: ${it.message}") }
  }

  suspend fun deleteItem(itemId: String): Result<Unit> {
    return runCatching {
      val res = apiService.deleteItem(itemId)
      if (!res.isSuccessful) throw Exception("Delete item failed: ${res.code()}")
      cachedCanteenItems.clear()
    }.onFailure { Log.e(TAG, "deleteItem error: ${it.message}") }
  }

  suspend fun uploadItemImage(imageBytes: ByteArray, filename: String = "item.jpg"): Result<ImageUploadResponseDto> {
    return runCatching {
      val reqBody = imageBytes.toRequestBody("image/*".toMediaTypeOrNull())
      val part = MultipartBody.Part.createFormData("image", filename, reqBody)
      val res = apiService.uploadItemImage(part)
      if (res.isSuccessful && res.body() != null) {
        val body = res.body()!!
        if (body.success && body.imageUrl.isNotBlank()) {
          body
        } else {
          throw Exception(body.error ?: "Upload failed with empty URL")
        }
      } else {
        val err = parseErrorMessage(res.errorBody()?.string(), "Image upload failed (${res.code()})")
        throw Exception(err)
      }
    }.onFailure { Log.e(TAG, "uploadItemImage error: ${it.message}") }
  }

  suspend fun generateItemDescription(name: String, category: String, ingredients: List<String>): Result<String> {
    return runCatching {
      val res = apiService.generateItemDescription(
        GenerateDescriptionRequestDto(name = name, category = category, ingredients = ingredients)
      )
      if (res.isSuccessful && res.body() != null) {
        res.body()!!.description
      } else {
        throw Exception("Failed to generate description: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "generateItemDescription error: ${it.message}") }
  }

  suspend fun getItemReviews(itemId: String): Result<ItemReviewsResponseDto> {
    return runCatching {
      val res = apiService.getItemReviews(itemId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to fetch reviews: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "getItemReviews error: ${it.message}") }
  }

  suspend fun submitItemReview(
    itemId: String,
    rating: Double,
    comment: String,
    userName: String,
    userId: String = "",
    canteenId: String = "",
  ): Result<CreateReviewResponseDto> {
    return runCatching {
      val res = apiService.submitItemReview(
        itemId,
        CreateReviewRequestDto(
          rating = rating,
          comment = comment,
          userName = userName,
          userId = userId,
          canteenId = canteenId,
        )
      )
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to submit review: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "submitItemReview error: ${it.message}") }
  }

  suspend fun addReview(
    itemId: String,
    rating: Double,
    comment: String,
    userName: String = "Student",
    userId: String = "",
    canteenId: String = "",
  ): Result<CreateReviewResponseDto> {
    return submitItemReview(
      itemId = itemId,
      rating = rating,
      comment = comment,
      userName = userName,
      userId = userId,
      canteenId = canteenId,
    )
  }

  suspend fun createPaymentOrder(amount: Double, canteenId: String, orderId: String? = null, fulfillmentType: String? = null): Result<CreatePaymentOrderResponseDto> {
    return runCatching {
      val res = apiService.createPaymentOrder(
        CreatePaymentOrderRequestDto(amount = amount, canteenId = canteenId, orderId = orderId, fulfillmentType = fulfillmentType)
      )
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to create payment order: ${res.code()} ${res.message()}")
      }
    }.onFailure { Log.e(TAG, "createPaymentOrder error: ${it.message}") }
  }

  suspend fun verifyPayment(
    razorpayOrderId: String,
    razorpayPaymentId: String,
    razorpaySignature: String,
    orderId: String? = null
  ): Result<VerifyPaymentResponseDto> {
    return runCatching {
      val res = apiService.verifyPayment(
        VerifyPaymentRequestDto(
          razorpayOrderId = razorpayOrderId,
          razorpayPaymentId = razorpayPaymentId,
          razorpaySignature = razorpaySignature,
          orderId = orderId
        )
      )
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Payment verification failed: ${res.code()} ${res.message()}")
      }
    }.onFailure { Log.e(TAG, "verifyPayment error: ${it.message}") }
  }

  suspend fun getPaymentConfig(): Result<PaymentConfigResponseDto> {
    return runCatching {
      val res = apiService.getPaymentConfig()
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to get payment config: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "getPaymentConfig error: ${it.message}") }
  }

  suspend fun createOrder(order: MongoOrderDto, idempotencyKey: String? = null): Result<MongoOrderDto> {
    return runCatching {
      val key = idempotencyKey?.ifBlank { null } ?: order.orderId
      val res = apiService.createOrder(order, idempotencyKey = key)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to place order: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "createOrder error: ${it.message}") }
  }

  suspend fun getStudentOrders(
    studentId: String,
    canteenId: String? = null,
    dateOption: String? = null,
    startDate: String? = null,
    endDate: String? = null,
  ): Result<List<MongoOrderDto>> {
    return runCatching {
      val res = apiService.getStudentOrders(
        studentId = studentId,
        canteenId = canteenId,
        dateOption = dateOption,
        startDate = startDate,
        endDate = endDate,
      )
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to fetch student orders: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "getStudentOrders error: ${it.message}") }
  }

  suspend fun getCanteenOrders(canteenId: String): Result<List<MongoOrderDto>> {
    return runCatching {
      val res = apiService.getCanteenOrders(canteenId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to fetch canteen orders: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "getCanteenOrders error: ${it.message}") }
  }

  suspend fun getOrder(orderId: String): Result<MongoOrderDto> {
    return runCatching {
      val res = apiService.getOrder(orderId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to fetch order: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "getOrder error: ${it.message}") }
  }

  suspend fun getOrderReview(orderId: String): Result<OrderReviewResponseDto> {
    return runCatching {
      val res = apiService.getOrderReview(orderId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception(parseErrorMessage(res.errorBody()?.string(), "Failed to get review: ${res.code()}"))
      }
    }.onFailure { Log.e(TAG, "getOrderReview error: ${it.message}") }
  }

  suspend fun submitOrderReview(
    orderId: String,
    studentId: String,
    userName: String,
    rating: Double,
    comment: String,
    canteenId: String = "",
  ): Result<OrderReviewResponseDto> {
    return runCatching {
      val res = apiService.submitOrderReview(
        orderId,
        SubmitOrderReviewRequestDto(
          orderId = orderId,
          canteenId = canteenId,
          studentId = studentId,
          userName = userName,
          rating = rating,
          comment = comment,
          reviewText = comment,
        )
      )
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception(parseErrorMessage(res.errorBody()?.string(), "Failed to submit review: ${res.code()}"))
      }
    }.onFailure { Log.e(TAG, "submitOrderReview error: ${it.message}") }
  }

  suspend fun getCanteenReviews(canteenId: String): Result<CanteenReviewsResponseDto> {
    return runCatching {
      val res = apiService.getCanteenReviews(canteenId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception(parseErrorMessage(res.errorBody()?.string(), "Failed to fetch canteen reviews: ${res.code()}"))
      }
    }.onFailure { Log.e(TAG, "getCanteenReviews error: ${it.message}") }
  }

  suspend fun checkRepeatOrder(orderId: String): Result<RepeatOrderCheckResponseDto> {
    return runCatching {
      val res = apiService.checkRepeatOrder(orderId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception(parseErrorMessage(res.errorBody()?.string(), "Failed to check repeat order: ${res.code()}"))
      }
    }.onFailure { Log.e(TAG, "checkRepeatOrder error: ${it.message}") }
  }

  suspend fun updateOrderStatus(orderId: String, status: String): Result<Unit> {
    return runCatching {
      val normalized = if (status.equals("PICKED_UP", ignoreCase = true) || status.equals("PICKED UP", ignoreCase = true)) "COMPLETED" else status.uppercase()
      val res = apiService.updateOrderStatus(orderId, StatusUpdateDto(status = normalized))
      if (!res.isSuccessful) {
        val errBody = res.errorBody()?.string()
        Log.e(TAG, "updateOrderStatus failed: code=${res.code()} body=$errBody")
        throw Exception("Update status failed: ${res.code()} $errBody")
      }
      Log.i(TAG, "updateOrderStatus success: $orderId -> $normalized")

      // Update in-memory caches immediately so any screen re-opening has the new status and milestone timestamps
      val serverDoc = res.body()?.toDocument()
      val now = System.currentTimeMillis()
      val updated = serverDoc ?: cachedOrderDetails[orderId]?.let { old ->
        old.copy(
          status = normalized,
          updatedAt = now,
          preparingAt = if (normalized == "PREPARING") now else old.preparingAt,
          readyAt = if (normalized == "READY") now else old.readyAt,
          completedAt = if (normalized == "COMPLETED") now else old.completedAt,
        )
      }
      if (updated != null) {
        cachedOrderDetails[orderId] = updated
        cachedCanteenOrders.forEach { (canteen, list) ->
          cachedCanteenOrders[canteen] = list.map {
            if (it.orderId == orderId) updated else it
          }
        }
      }
    }.onFailure { Log.e(TAG, "updateOrderStatus error: ${it.message}") }
  }

  suspend fun acceptOrder(orderId: String): Result<MongoOrderDto> {
    return runCatching {
      val res = apiService.acceptOrder(orderId)
      if (!res.isSuccessful || res.body() == null) {
        val errBody = res.errorBody()?.string() ?: ""
        throw Exception("Failed to accept order: ${res.code()} $errBody")
      }
      val body = res.body()!!
      val doc = body.toDocument()
      cachedOrderDetails[orderId] = doc
      cachedCanteenOrders.forEach { (canteen, list) ->
        cachedCanteenOrders[canteen] = list.map {
          if (it.orderId == orderId) doc else it
        }
      }
      body
    }.onFailure { Log.e(TAG, "acceptOrder error: ${it.message}") }
  }

  suspend fun rejectOrder(orderId: String, reason: String): Result<MongoOrderDto> {
    return runCatching {
      val res = apiService.rejectOrder(orderId, mapOf("reason" to reason))
      if (!res.isSuccessful || res.body() == null) {
        val errBody = res.errorBody()?.string() ?: ""
        throw Exception("Failed to reject order: ${res.code()} $errBody")
      }
      val body = res.body()!!
      val doc = body.toDocument()
      cachedOrderDetails[orderId] = doc
      cachedCanteenOrders.forEach { (canteen, list) ->
        cachedCanteenOrders[canteen] = list.map {
          if (it.orderId == orderId) doc else it
        }
      }
      body
    }.onFailure { Log.e(TAG, "rejectOrder error: ${it.message}") }
  }

  suspend fun confirmPayment(orderId: String): Result<MongoOrderDto> {
    return runCatching {
      val res = apiService.confirmPayment(orderId)
      if (!res.isSuccessful || res.body() == null) {
        val errBody = res.errorBody()?.string() ?: ""
        throw Exception("Failed to confirm payment: ${res.code()} $errBody")
      }
      val body = res.body()!!
      val doc = body.toDocument()
      cachedOrderDetails[orderId] = doc
      cachedCanteenOrders.forEach { (canteen, list) ->
        cachedCanteenOrders[canteen] = list.map {
          if (it.orderId == orderId) doc else it
        }
      }
      body
    }.onFailure { Log.e(TAG, "confirmPayment error: ${it.message}") }
  }

  suspend fun getOrderQr(orderId: String): Result<OrderQrResponseDto> {
    return runCatching {
      val res = apiService.getOrderQr(orderId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        val errBody = res.errorBody()?.string() ?: ""
        val errMsg = try {
          val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
          val adapter = moshi.adapter(OrderQrResponseDto::class.java)
          adapter.fromJson(errBody)?.error ?: "Failed to retrieve order QR: ${res.code()}"
        } catch (_: Exception) {
          "Failed to retrieve order QR: ${res.code()}"
        }
        throw Exception(errMsg)
      }
    }.onFailure { Log.e(TAG, "getOrderQr error: ${it.message}") }
  }

  suspend fun verifyQrCode(token: String, ownerToken: String? = null): Result<VerifyQrResponseDto> {
    return runCatching {
      val ownerPrefToken: String? = SessionManager.getOwnerToken().ifBlank { null }
      val effectiveToken: String? = ownerToken?.ifBlank { null } ?: ownerPrefToken
      val authHeader: String? = if (!effectiveToken.isNullOrBlank()) {
        if (effectiveToken.startsWith("Bearer ")) effectiveToken else "Bearer $effectiveToken"
      } else null
      val res = apiService.verifyQr(VerifyQrRequestDto(token = token.trim()), authHeader = authHeader)
      if (res.isSuccessful && res.body() != null) {
        val body = res.body()!!
        val updatedOrder = body.order
        if (updatedOrder != null) {
          val doc = updatedOrder.toDocument()
          cachedOrderDetails[doc.orderId] = doc
          cachedCanteenOrders.forEach { (canteen, list) ->
            cachedCanteenOrders[canteen] = list.map { if (it.orderId == doc.orderId) doc else it }
          }
        }
        body
      } else {
        val errBody = res.errorBody()?.string() ?: ""
        var parsedError: VerifyQrResponseDto? = null
        try {
          val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
          val adapter = moshi.adapter(VerifyQrResponseDto::class.java)
          parsedError = adapter.fromJson(errBody)
        } catch (_: Exception) {}
        val errMsg = parsedError?.error ?: parsedError?.message ?: "Verification failed: ${res.code()}"
        throw Exception(errMsg)
      }
    }.onFailure { Log.e(TAG, "verifyQrCode error: ${it.message}") }
  }

  suspend fun getOrderBarcode(orderId: String): Result<OrderBarcodeResponseDto> {
    return runCatching {
      val res = apiService.getOrderBarcode(orderId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        val errBody = res.errorBody()?.string() ?: ""
        val errMsg = try {
          val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
          val adapter = moshi.adapter(OrderBarcodeResponseDto::class.java)
          adapter.fromJson(errBody)?.error ?: "Failed to retrieve order barcode: ${res.code()}"
        } catch (_: Exception) {
          "Failed to retrieve order barcode: ${res.code()}"
        }
        throw Exception(errMsg)
      }
    }.onFailure { Log.e(TAG, "getOrderBarcode error: ${it.message}") }
  }

  suspend fun verifyBarcode(token: String, ownerToken: String? = null): Result<VerifyBarcodeResponseDto> {
    return runCatching {
      val ownerPrefToken: String? = SessionManager.getOwnerToken().ifBlank { null }
      val effectiveToken: String? = ownerToken?.ifBlank { null } ?: ownerPrefToken
      val authHeader: String? = if (!effectiveToken.isNullOrBlank()) {
        if (effectiveToken.startsWith("Bearer ")) effectiveToken else "Bearer $effectiveToken"
      } else null
      val res = apiService.verifyBarcode(VerifyBarcodeRequestDto(token = token.trim()), authHeader = authHeader)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        val errBody = res.errorBody()?.string() ?: ""
        var parsedError: VerifyBarcodeResponseDto? = null
        try {
          val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
          val adapter = moshi.adapter(VerifyBarcodeResponseDto::class.java)
          parsedError = adapter.fromJson(errBody)
        } catch (_: Exception) {}
        val errMsg = parsedError?.error ?: parsedError?.message ?: "Verification failed: ${res.code()}"
        throw Exception(errMsg)
      }
    }.onFailure { Log.e(TAG, "verifyBarcode error: ${it.message}") }
  }

  suspend fun confirmPickup(tokenOrOrderId: String, ownerToken: String? = null): Result<ConfirmPickupResponseDto> {
    return runCatching {
      val ownerPrefToken: String? = SessionManager.getOwnerToken().ifBlank { null }
      val effectiveToken: String? = ownerToken?.ifBlank { null } ?: ownerPrefToken
      val authHeader: String? = if (!effectiveToken.isNullOrBlank()) {
        if (effectiveToken.startsWith("Bearer ")) effectiveToken else "Bearer $effectiveToken"
      } else null
      val clean = tokenOrOrderId.trim()
      val res = apiService.confirmPickup(ConfirmPickupRequestDto(token = clean, orderId = clean), authHeader = authHeader)
      if (res.isSuccessful && res.body() != null) {
        val body = res.body()!!
        val updatedOrder = body.order
        if (updatedOrder != null) {
          val doc = updatedOrder.toDocument()
          cachedOrderDetails[doc.orderId] = doc
          cachedCanteenOrders.forEach { (canteen, list) ->
            cachedCanteenOrders[canteen] = list.map { if (it.orderId == doc.orderId) doc else it }
          }
        }
        body
      } else {
        val errBody = res.errorBody()?.string() ?: ""
        var parsedError: ConfirmPickupResponseDto? = null
        try {
          val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
          val adapter = moshi.adapter(ConfirmPickupResponseDto::class.java)
          parsedError = adapter.fromJson(errBody)
        } catch (_: Exception) {}
        val errMsg = parsedError?.error ?: parsedError?.message ?: "Pickup confirmation failed: ${res.code()}"
        throw Exception(errMsg)
      }
    }.onFailure { Log.e(TAG, "confirmPickup error: ${it.message}") }
  }

  suspend fun getCanteenQueue(canteenId: String): Result<CanteenQueueDto> {
    return runCatching {
      val res = apiService.getCanteenQueue(canteenId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to fetch canteen queue: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "getCanteenQueue error: ${it.message}") }
  }

  suspend fun getCartQueue(canteenId: String, items: List<CartQueueItemRequestDto>): Result<CartQueueResponseDto> {
    return runCatching {
      val res = apiService.getCartQueue(CartQueueRequestDto(canteenId = canteenId, items = items))
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to fetch cart queue: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "getCartQueue error: ${it.message}") }
  }

  suspend fun getOrderQueuePosition(orderId: String): Result<OrderQueuePositionDto> {
    return runCatching {
      val res = apiService.getOrderQueuePosition(orderId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to fetch order queue: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "getOrderQueuePosition error: ${it.message}") }
  }

  suspend fun getUser(uid: String): Result<MongoUserDto> {
    return runCatching {
      val res = apiService.getUser(uid)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("User not found: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "getUser error: ${it.message}") }
  }

  suspend fun saveUser(user: MongoUserDto): Result<MongoUserDto> {
    return runCatching {
      val res = apiService.saveUser(user)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to save user: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "saveUser error: ${it.message}") }
  }

  suspend fun updateUserFcmToken(uid: String, token: String): Result<Unit> {
    return runCatching {
      val res = apiService.updateUserFcmToken(uid, FcmTokenDto(fcmToken = token))
      if (!res.isSuccessful) throw Exception("Failed to update FCM token: ${res.code()}")
    }.onFailure { Log.e(TAG, "updateUserFcmToken error: ${it.message}") }
  }

  suspend fun getOwner(uid: String): Result<MongoOwnerDto> {
    return runCatching {
      val res = apiService.getOwner(uid)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Owner not found: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "getOwner error: ${it.message}") }
  }

  suspend fun saveOwner(owner: MongoOwnerDto): Result<MongoOwnerDto> {
    return runCatching {
      val res = apiService.saveOwner(owner)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to save owner: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "saveOwner error: ${it.message}") }
  }

  suspend fun assignCanteen(uid: String, canteenAssigned: Boolean, canteenId: String, block: String): Result<MongoOwnerDto> {
    return runCatching {
      val body = mapOf(
        "canteenAssigned" to canteenAssigned,
        "canteenId" to canteenId,
        "block" to block,
      )
      val res = apiService.assignCanteen(uid, body)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to assign canteen in MongoDB: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "assignCanteen error: ${it.message}") }
  }

  suspend fun getCanteenInventory(canteenId: String): Result<List<MongoInventoryDto>> {
    return runCatching {
      val res = apiService.getCanteenInventory(canteenId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to fetch inventory: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "getCanteenInventory error: ${it.message}") }
  }

  suspend fun updateInventoryQuantity(id: String, quantity: Double): Result<Unit> {
    return runCatching {
      val res = apiService.updateInventoryQuantity(id, InventoryQuantityDto(quantity = quantity))
      if (!res.isSuccessful) throw Exception("Failed to update inventory: ${res.code()}")
    }.onFailure { Log.e(TAG, "updateInventoryQuantity error: ${it.message}") }
  }

  suspend fun addInventoryItem(item: MongoInventoryDto): Result<MongoInventoryDto> {
    return runCatching {
      val res = apiService.addInventoryItem(item)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to add inventory: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "addInventoryItem error: ${it.message}") }
  }

  suspend fun getUserNotifications(userId: String): Result<List<MongoNotificationDto>> {
    return runCatching {
      val res = apiService.getUserNotifications(userId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to fetch notifications: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "getUserNotifications error: ${it.message}") }
  }

  suspend fun createNotification(notification: MongoNotificationDto): Result<MongoNotificationDto> {
    return runCatching {
      val res = apiService.createNotification(notification)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!
      } else {
        throw Exception("Failed to create notification: ${res.code()}")
      }
    }.onFailure { Log.e(TAG, "createNotification error: ${it.message}") }
  }

  suspend fun markNotificationRead(notificationId: String): Result<Unit> {
    return runCatching {
      val res = apiService.markNotificationRead(notificationId)
      if (!res.isSuccessful) throw Exception("Failed to mark notification read: ${res.code()}")
    }.onFailure { Log.e(TAG, "markNotificationRead error: ${it.message}") }
  }

  suspend fun getUserFavorites(uid: String): Result<List<String>> {
    return runCatching {
      val res = apiService.getUserFavorites(uid)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!.favorites
      } else {
        emptyList()
      }
    }.onFailure { Log.e(TAG, "getUserFavorites error: ${it.message}") }
  }

  suspend fun addFavorite(uid: String, itemId: String): Result<List<String>> {
    return runCatching {
      val res = apiService.addFavorite(uid, itemId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!.favorites
      } else {
        emptyList()
      }
    }.onFailure { Log.e(TAG, "addFavorite error: ${it.message}") }
  }

  suspend fun removeFavorite(uid: String, itemId: String): Result<List<String>> {
    return runCatching {
      val res = apiService.removeFavorite(uid, itemId)
      if (res.isSuccessful && res.body() != null) {
        res.body()!!.favorites
      } else {
        emptyList()
      }
    }.onFailure { Log.e(TAG, "removeFavorite error: ${it.message}") }
  }

  fun observeCanteens(): Flow<List<CanteenDocument>> = flow {
    var delayMs = 15000L
    while (currentCoroutineContext().isActive) {
      val res = getCanteens()
      if (res.isSuccess) {
        val list = res.getOrThrow().map { it.toDocument() }
        cachedCanteens.set(list)
        emit(list)
        delayMs = 15000L
      } else {
        // When backend is not reachable or fails, do not emit stale cache pretending all is well
        emit(emptyList())
        delayMs = (delayMs * 1.5).toLong().coerceAtMost(45000L)
      }
      delay(delayMs)
    }
  }

  fun observeCanteen(canteenId: String): Flow<CanteenDocument?> = flow {
    var delayMs = 15000L
    while (currentCoroutineContext().isActive) {
      val res = getCanteen(canteenId)
      if (res.isSuccess) {
        val doc = res.getOrThrow().toDocument()
        cachedCanteenDetails[canteenId] = doc
        emit(doc)
        delayMs = 15000L
      } else {
        // Backend not reachable - do not emit fake placeholder canteen
        emit(null)
        delayMs = (delayMs * 1.5).toLong().coerceAtMost(45000L)
      }
      delay(delayMs)
    }
  }

  fun observeItems(canteenId: String): Flow<List<ItemDocument>> = flow {
    val effectiveId = canteenId.ifBlank { "canteen_33" }
    WebSocketManager.subscribe("canteen:$effectiveId")
    var delayMs = 15000L
    while (currentCoroutineContext().isActive) {
      val res = getCanteenItems(effectiveId)
      if (res.isSuccess) {
        val items = res.getOrThrow().map { it.toDocument() }
        cachedCanteenItems[effectiveId] = items
        emit(items)
        delayMs = 15000L
      } else {
        // Backend failure: emit emptyList so screen accurately reflects error/empty state
        emit(emptyList())
        delayMs = (delayMs * 1.5).toLong().coerceAtMost(45000L)
      }
      kotlinx.coroutines.withTimeoutOrNull(delayMs) {
        WebSocketManager.itemUpdates.filter { it == effectiveId }.first()
      }
    }
  }

  fun observeStudentOrders(studentId: String): Flow<List<OrderDocument>> = channelFlow {
    WebSocketManager.connect()
    val currentOrders = mutableListOf<OrderDocument>()

    val wsJob = launch {
      WebSocketManager.orderUpdates.collect { dto ->
        val doc = dto.toDocument()
        cachedOrderDetails[doc.orderId] = doc
        val existingIdx = currentOrders.indexOfFirst { it.orderId == doc.orderId }
        if (existingIdx >= 0) {
          currentOrders[existingIdx] = doc
          val snapshot = currentOrders.toList()
          cachedStudentOrders[studentId] = snapshot
          trySend(snapshot)
        }
      }
    }

    val pollJob = launch {
      var delayMs = 15000L
      while (isActive) {
        if (com.kadalisantosh.quickbite.util.NetworkMonitor.isCurrentlyOnline()) {
          val res = getStudentOrders(studentId)
          if (res.isSuccess) {
            val fetched = res.getOrThrow().map { it.toDocument() }
            currentOrders.clear()
            currentOrders.addAll(fetched)
            fetched.forEach { cachedOrderDetails[it.orderId] = it }
            val snapshot = currentOrders.toList()
            cachedStudentOrders[studentId] = snapshot
            trySend(snapshot)
            delayMs = 15000L
          } else {
            delayMs = (delayMs * 1.5).toLong().coerceAtMost(45000L)
          }
        }
        delay(delayMs)
      }
    }

    awaitClose {
      wsJob.cancel()
      pollJob.cancel()
    }
  }

  fun observeCanteenOrders(canteenId: String): Flow<List<OrderDocument>> = channelFlow {
    WebSocketManager.connect()
    val currentOrders = mutableListOf<OrderDocument>()

    val wsJob = launch {
      WebSocketManager.observeCanteenOrders(canteenId).collect { dto ->
        val doc = dto.toDocument()
        cachedOrderDetails[doc.orderId] = doc
        val existingIdx = currentOrders.indexOfFirst { it.orderId == doc.orderId }
        if (existingIdx >= 0) {
          currentOrders[existingIdx] = doc
        } else {
          currentOrders.add(0, doc)
        }
        val snapshot = currentOrders.toList()
        cachedCanteenOrders[canteenId] = snapshot
        trySend(snapshot)
      }
    }

    val pollJob = launch {
      var delayMs = 15000L
      while (isActive) {
        val res = getCanteenOrders(canteenId)
        if (res.isSuccess) {
          val fetched = res.getOrThrow().map { it.toDocument() }
          currentOrders.clear()
          currentOrders.addAll(fetched)
          fetched.forEach { cachedOrderDetails[it.orderId] = it }
          val snapshot = currentOrders.toList()
          cachedCanteenOrders[canteenId] = snapshot
          trySend(snapshot)
          delayMs = 15000L
        } else {
          delayMs = (delayMs * 1.5).toLong().coerceAtMost(45000L)
        }
        delay(delayMs)
      }
    }

    awaitClose {
      wsJob.cancel()
      pollJob.cancel()
      WebSocketManager.unsubscribe("canteen:$canteenId")
    }
  }

  fun observeOrder(orderId: String): Flow<OrderDocument?> = channelFlow {
    WebSocketManager.connect()

    val wsJob = launch {
      WebSocketManager.observeOrder(orderId).collect { dto ->
        val doc = dto.toDocument()
        cachedOrderDetails[orderId] = doc
        trySend(doc)
      }
    }

    val pollJob = launch {
      var delayMs = 12000L
      while (isActive) {
        if (com.kadalisantosh.quickbite.util.NetworkMonitor.isCurrentlyOnline()) {
          val res = getOrder(orderId)
          if (res.isSuccess) {
            val doc = res.getOrThrow().toDocument()
            cachedOrderDetails[orderId] = doc
            trySend(doc)
            delayMs = 12000L
          } else {
            delayMs = (delayMs * 1.5).toLong().coerceAtMost(45000L)
          }
        }
        delay(delayMs)
      }
    }

    awaitClose {
      wsJob.cancel()
      pollJob.cancel()
      WebSocketManager.unsubscribe("order:$orderId")
    }
  }

  fun observeInventory(canteenId: String): Flow<List<InventoryItem>> = flow {
    while (currentCoroutineContext().isActive) {
      val res = getCanteenInventory(canteenId)
      if (res.isSuccess) {
        emit(res.getOrThrow().map { it.toInventoryItem() })
      }
      delay(2000)
    }
  }

  fun observeUserNotifications(userId: String): Flow<List<NotificationDocument>> = flow {
    while (currentCoroutineContext().isActive) {
      val res = getUserNotifications(userId)
      if (res.isSuccess) {
        emit(res.getOrThrow().map { it.toDocument() })
      }
      delay(3000)
    }
  }
}

fun MongoCanteenDto.toDocument(): CanteenDocument {
  return CanteenDocument(
    id = id,
    name = name,
    block = block,
    location = location,
    isOpen = isOpen,
    closeReason = closeReason,
    floorInfo = floorInfo,
    specialty = specialty,
    avgWaitMinutes = avgWaitMinutes,
    icon = icon,
    imageUrl = imageUrl,
    timings = timings,
  )
}

fun CanteenDocument.toMongoDto(): MongoCanteenDto {
  return MongoCanteenDto(
    id = id,
    name = name,
    block = block,
    location = location,
    isOpen = isOpen,
    closeReason = closeReason,
    floorInfo = floorInfo,
    specialty = specialty,
    avgWaitMinutes = avgWaitMinutes,
    icon = icon,
    imageUrl = imageUrl,
    timings = timings,
  )
}

fun MongoItemDto.toDocument(): ItemDocument {
  return ItemDocument(
    id = id,
    canteenId = canteenId,
    name = name,
    description = description,
    price = price,
    category = category,
    imageUrl = imageUrl,
    cloudinaryPublicId = cloudinaryPublicId,
    isCustom = isCustom,
    available = available,
    stock = stock,
    preparationTime = preparationTime,
    prepMinutes = prepMinutes,
    rating = rating,
    ingredients = ingredients,
    customizationTitle = customizationTitle,
    customizationOptions = customizationOptions,
    addons = addons.map { com.kadalisantosh.quickbite.data.firebase.AddonDocument(it.name, it.price) },
  )
}

fun ItemDocument.toMongoDto(): MongoItemDto {
  return MongoItemDto(
    id = id,
    canteenId = canteenId,
    name = name,
    description = description,
    price = price,
    category = category,
    imageUrl = imageUrl,
    cloudinaryPublicId = cloudinaryPublicId,
    isCustom = isCustom,
    available = available,
    stock = stock,
    preparationTime = preparationTime,
    prepMinutes = prepMinutes,
    rating = rating,
    ingredients = ingredients,
    customizationTitle = customizationTitle,
    customizationOptions = customizationOptions,
    addons = addons.map { MongoAddonDto(it.name, it.price) },
  )
}

fun MongoOrderDto.toDocument(): OrderDocument {
  val fallbackOrderIdEpoch = extractEpochFromOrderId(orderId)
  val createdMillis = parseIsoOrMillisToEpoch(createdAt).let {
    if (it > 0) it else parseIsoOrMillisToEpoch(orderPlacedAt).let { p ->
      if (p > 0) p else fallbackOrderIdEpoch
    }
  }
  val placedMillis = parseIsoOrMillisToEpoch(orderPlacedAt).let {
    if (it > 0) it else if (createdMillis > 0) createdMillis else fallbackOrderIdEpoch
  }
  val confirmedMillis = parseIsoOrMillisToEpoch(confirmedAt).let { if (it > 0) it else placedMillis }
  val preparingMillis = parseIsoOrMillisToEpoch(preparingAt).let {
    if (it > 0) it else {
      statusHistory.find { sh -> sh.status.equals("PREPARING", ignoreCase = true) }
        ?.timestamp?.let { ts -> parseIsoOrMillisToEpoch(ts) } ?: 0L
    }
  }
  val readyMillis = parseIsoOrMillisToEpoch(readyAt).let {
    if (it > 0) it else {
      statusHistory.find { sh -> sh.status.equals("READY", ignoreCase = true) }
        ?.timestamp?.let { ts -> parseIsoOrMillisToEpoch(ts) } ?: 0L
    }
  }
  val completedMillis = parseIsoOrMillisToEpoch(completedAt).let {
    if (it > 0) it else {
      statusHistory.find { sh -> sh.status.equals("COMPLETED", ignoreCase = true) }
        ?.timestamp?.let { ts -> parseIsoOrMillisToEpoch(ts) } ?: 0L
    }
  }

  val finalCreated = if (createdMillis > 0) createdMillis else if (placedMillis > 0) placedMillis else fallbackOrderIdEpoch

  return OrderDocument(
    orderId = orderId,
    studentId = studentId,
    studentName = studentName,
    studentPhone = studentPhone,
    studentCourse = studentCourse,
    canteenId = canteenId,
    items = items.map {
      OrderItemDocument(
        itemId = it.itemId,
        name = it.name,
        price = it.price,
        quantity = it.quantity,
        prepMinutes = if (it.prepMinutes > 0) it.prepMinutes else 7,
        imageUrl = it.imageUrl.orEmpty(),
        selectedOption = it.selectedOption,
        selectedAddons = it.selectedAddons,
      )
    },
    totalAmount = totalAmount,
    status = status,
    paymentStatus = paymentStatus,
    paymentMethod = paymentMethod ?: "RAZORPAY",
    razorpayOrderId = razorpayOrderId.orEmpty(),
    razorpayPaymentId = razorpayPaymentId.orEmpty(),
    razorpaySignature = razorpaySignature.orEmpty(),
    tokenNumber = tokenNumber,
    pickupPreference = pickupPreference,
    pickupCanteenName = pickupCanteenName,
    pickupLocation = pickupLocation,
    pickupCounter = pickupCounter,
    estimatedReadyTime = estimatedReadyTime,
    fulfillmentType = fulfillmentType ?: "TAKEAWAY",
    packagingCharge = packagingCharge,
    taxAmount = taxAmount,
    itemsSubtotal = itemsSubtotal,
    isScheduled = isScheduled,
    scheduledPickupTime = scheduledPickupTime.orEmpty(),
    createdAt = finalCreated,
    updatedAt = finalCreated,
    orderPlacedAt = placedMillis,
    confirmedAt = confirmedMillis,
    preparingAt = preparingMillis,
    readyAt = readyMillis,
    completedAt = completedMillis,
    reviewRating = review?.rating ?: 0.0,
    reviewComment = review?.comment.orEmpty(),
    reviewUserName = review?.userName.orEmpty(),
  )
}

fun OrderDocument.toMongoDto(): MongoOrderDto {
  val isoFormat = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
    timeZone = java.util.TimeZone.getTimeZone("UTC")
  }
  return MongoOrderDto(
    orderId = orderId,
    studentId = studentId,
    studentName = studentName,
    studentPhone = studentPhone,
    studentCourse = studentCourse,
    canteenId = canteenId,
    items = items.map {
      MongoOrderItemDto(
        itemId = it.itemId,
        name = it.name,
        price = it.price,
        quantity = it.quantity,
        prepMinutes = if (it.prepMinutes > 0) it.prepMinutes else 7,
        imageUrl = it.imageUrl.ifBlank { null },
        selectedOption = it.selectedOption,
        selectedAddons = it.selectedAddons,
      )
    },
    totalAmount = totalAmount,
    status = status,
    paymentStatus = paymentStatus,
    paymentMethod = paymentMethod ?: "RAZORPAY",
    razorpayOrderId = razorpayOrderId.orEmpty(),
    razorpayPaymentId = razorpayPaymentId.orEmpty(),
    razorpaySignature = razorpaySignature.orEmpty(),
    tokenNumber = tokenNumber,
    pickupPreference = pickupPreference,
    customerPickupTime = customerPickupTime.ifBlank {
      if (pickupPreference.contains("at ", ignoreCase = true)) pickupPreference.substringAfter("at ").trim() else "ASAP"
    },
    estimatedCompletionTime = estimatedCompletionTime.ifBlank { estimatedReadyTime },
    pickupCanteenName = pickupCanteenName,
    pickupLocation = pickupLocation,
    pickupCounter = pickupCounter,
    estimatedReadyTime = estimatedReadyTime,
    fulfillmentType = fulfillmentType,
    itemsSubtotal = itemsSubtotal,
    packagingCharge = packagingCharge,
    taxAmount = taxAmount,
    isScheduled = isScheduled,
    scheduledPickupTime = scheduledPickupTime,
    orderPlacedAt = if (orderPlacedAt > 0) isoFormat.format(java.util.Date(orderPlacedAt)) else null,
    confirmedAt = if (confirmedAt > 0) isoFormat.format(java.util.Date(confirmedAt)) else null,
    preparingAt = if (preparingAt > 0) isoFormat.format(java.util.Date(preparingAt)) else null,
    readyAt = if (readyAt > 0) isoFormat.format(java.util.Date(readyAt)) else null,
    completedAt = if (completedAt > 0) isoFormat.format(java.util.Date(completedAt)) else null,
  )
}

fun MongoNotificationDto.toDocument(): NotificationDocument {
  return NotificationDocument(
    notificationId = notificationId,
    userId = userId,
    title = title,
    message = message,
    type = type,
    orderId = orderId,
    canteenId = canteenId,
    read = read,
  )
}

fun NotificationDocument.toMongoDto(): MongoNotificationDto {
  return MongoNotificationDto(
    notificationId = notificationId,
    userId = userId,
    title = title,
    message = message,
    type = type,
    orderId = orderId,
    canteenId = canteenId,
    read = read,
  )
}

fun MongoOwnerDto.toDocument(): OwnerDocument {
  return OwnerDocument(
    uid = uid,
    name = name,
    email = email,
    role = role,
    canteenAssigned = canteenAssigned,
    canteenId = canteenId,
    block = block,
    phone = phone,
    fcmToken = fcmToken,
  )
}

fun OwnerDocument.toMongoDto(): MongoOwnerDto {
  return MongoOwnerDto(
    uid = uid,
    name = name,
    email = email,
    role = role,
    canteenAssigned = canteenAssigned,
    canteenId = canteenId,
    block = block,
    phone = phone,
    fcmToken = fcmToken,
  )
}

fun MongoUserDto.toDocument(): UserDocument {
  return UserDocument(
    uid = uid,
    name = name,
    email = email,
    role = role,
    registrationNumber = registrationNumber,
    department = department,
    avatarId = avatarId,
    fcmToken = fcmToken,
    phone = phone,
    course = course,
  )
}

fun UserDocument.toMongoDto(): MongoUserDto {
  return MongoUserDto(
    uid = uid,
    name = name,
    email = email,
    role = role,
    registrationNumber = registrationNumber,
    department = department,
    avatarId = avatarId,
    fcmToken = fcmToken,
    phone = phone,
    course = course,
  )
}
