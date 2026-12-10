// AiAssistantRepository: Repository managing data synchronization between remote API and local storage
package com.kadalisantosh.quickbite.data.api

import android.util.Log
import com.kadalisantosh.quickbite.data.session.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.UUID

enum class MessageRole {
  USER,
  ASSISTANT,
}

data class ChatMessage(
  val id: String = UUID.randomUUID().toString(),
  val role: MessageRole,
  val content: String,
  val timestamp: Long = System.currentTimeMillis(),
  val recommendedItems: List<AiRecommendedItemDto> = emptyList(),
  val trackedOrder: AiTrackedOrderDto? = null,
  val selectableOrders: List<AiTrackedOrderDto> = emptyList(),
  val cartState: AiCartStateDto? = null,
  val checkoutSummary: AiCheckoutSummaryDto? = null,
  val quantityOptions: List<String> = emptyList(),
  val confirmedOrder: AiTrackedOrderDto? = null,
  val paymentFailedMessage: String? = null,
  val isError: Boolean = false,
  val userFeedback: String? = null, // "positive", "negative", or null
  val feedbackReason: String? = null,
  val messageId: String? = null, // Unique ID from backend for feedback linkage
)

sealed class AiStreamEvent {
  data class Meta(
    val messageId: String?,
    val trackedOrder: AiTrackedOrderDto?,
    val activeOrders: List<AiTrackedOrderDto>,
    val recommendedItems: List<AiRecommendedItemDto>,
    val cartState: AiCartStateDto? = null,
    val checkoutSummary: AiCheckoutSummaryDto? = null,
    val quantityOptions: List<String> = emptyList(),
  ) : AiStreamEvent()

  data class Chunk(val text: String) : AiStreamEvent()

  data class Done(
    val messageId: String?,
    val fullReply: String,
    val suggestions: List<String>,
    val cartState: AiCartStateDto? = null,
    val checkoutSummary: AiCheckoutSummaryDto? = null,
    val quantityOptions: List<String> = emptyList(),
  ) : AiStreamEvent()

  data class Error(val message: String, val statusCode: Int? = null) : AiStreamEvent()
}

class AiAssistantRepository(
  private val apiService: QuickbiteApiService = ApiClient.apiService,
) {
  private val TAG = "AiAssistantRepo"

  /**
   * Ensures a valid student JWT is available if the student is logged in locally
   * (handles legacy sessions or Google Sign-In sessions without a stored JWT).
   */
  private suspend fun ensureStudentAuthHeader(): String? {
    val existingToken = SessionManager.getStudentToken()
    if (existingToken.isNotBlank()) return "Bearer $existingToken"

    val studentProfile = SessionManager.getStudentSession()
    val userDoc = SessionManager.getUserSession()
    val email = studentProfile?.email?.ifBlank { null } ?: userDoc?.email?.ifBlank { null }
    val reg = studentProfile?.registrationNumber?.ifBlank { null } ?: userDoc?.registrationNumber?.ifBlank { null }
    val name = studentProfile?.name?.ifBlank { null } ?: userDoc?.name?.ifBlank { null }
    val uid = userDoc?.uid?.ifBlank { null } ?: reg ?: email

    if (email.isNullOrBlank() && reg.isNullOrBlank() && uid.isNullOrBlank()) {
      return null
    }

    return try {
      val res = apiService.googleAuth(
        GoogleAuthRequestDto(
          email = email ?: "",
          name = name ?: "",
          uid = uid ?: "",
          registrationNumber = reg ?: "",
        )
      )
      val token = res.body()?.token
      if (res.isSuccessful && !token.isNullOrBlank()) {
        SessionManager.saveStudentToken(token)
        "Bearer $token"
      } else {
        null
      }
    } catch (e: Exception) {
      Log.w(TAG, "ensureStudentAuthHeader exchange failed: ${e.message}")
      null
    }
  }

  /**
   * Streams chat response over Server-Sent Events (SSE).
   * Yields Meta (cards), Chunks (tokens in real-time), and Done events.
   */
  fun streamChatMessage(
    message: String,
    canteenId: String? = null,
    conversationHistory: List<ChatMessage> = emptyList(),
    cartItems: List<AiCartItemInputDto>? = null,
    cartCanteenId: String? = null,
  ): Flow<AiStreamEvent> = flow {
    val cleanPrompt = message.trim()
    val authHeader = ensureStudentAuthHeader()
    val studentProfile = SessionManager.getStudentSession()
    val userDoc = SessionManager.getUserSession()
    val reg = studentProfile?.registrationNumber?.ifBlank { null } ?: userDoc?.registrationNumber?.ifBlank { null }
    val email = studentProfile?.email?.ifBlank { null } ?: userDoc?.email?.ifBlank { null }
    val name = studentProfile?.name?.ifBlank { null } ?: userDoc?.name?.ifBlank { null }
    val effectiveStudentId = reg ?: email ?: userDoc?.uid ?: "student_guest"

    val historyDtos = conversationHistory.takeLast(12).map {
      AiChatMessageDto(
        role = if (it.role == MessageRole.USER) "user" else "model",
        content = it.content,
      )
    }

    val request = AiChatRequestDto(
      message = cleanPrompt,
      canteenId = canteenId,
      conversationHistory = historyDtos,
      studentId = effectiveStudentId,
      cartItems = cartItems,
      cartCanteenId = cartCanteenId,
    )

    val response = apiService.streamAiMessage(
      body = request,
      authHeader = authHeader,
      studentIdHeader = effectiveStudentId,
      studentRegHeader = reg,
      studentEmailHeader = email,
      studentNameHeader = name,
    )
    if (!response.isSuccessful || response.body() == null) {
      val errBody = response.errorBody()?.string() ?: ""
      emit(AiStreamEvent.Error(errBody.ifBlank { "HTTP ${response.code()}" }, response.code()))
      return@flow
    }

    val body = response.body()!!
    val reader = BufferedReader(InputStreamReader(body.byteStream(), StandardCharsets.UTF_8))

    val moshi = ApiClient.moshi
    val itemAdapter = moshi.adapter(AiRecommendedItemDto::class.java)
    val orderAdapter = moshi.adapter(AiTrackedOrderDto::class.java)
    val cartAdapter = moshi.adapter(AiCartStateDto::class.java)
    val checkoutAdapter = moshi.adapter(AiCheckoutSummaryDto::class.java)

    try {
      var line = reader.readLine()
      while (line != null) {
        val trimmed = line.trim()
        if (trimmed.startsWith("data:")) {
          val jsonStr = trimmed.substring(5).trim()
          if (jsonStr.isNotBlank() && jsonStr != "[DONE]") {
            try {
              val json = JSONObject(jsonStr)
              when (json.optString("type")) {
                "meta" -> {
                  val messageId = if (json.has("messageId") && !json.isNull("messageId")) json.getString("messageId") else null

                  val trackedOrderDto = if (json.has("trackedOrder") && !json.isNull("trackedOrder")) {
                    orderAdapter.fromJson(json.getJSONObject("trackedOrder").toString())
                  } else null

                  val itemsList = mutableListOf<AiRecommendedItemDto>()
                  if (json.has("recommendedItems") && !json.isNull("recommendedItems")) {
                    val arr = json.getJSONArray("recommendedItems")
                    for (i in 0 until arr.length()) {
                      arr.optJSONObject(i)?.let {
                        itemAdapter.fromJson(it.toString())?.let { item -> itemsList.add(item) }
                      }
                    }
                  }

                  val ordersList = mutableListOf<AiTrackedOrderDto>()
                  if (json.has("activeOrders") && !json.isNull("activeOrders")) {
                    val arr = json.getJSONArray("activeOrders")
                    for (i in 0 until arr.length()) {
                      arr.optJSONObject(i)?.let {
                        orderAdapter.fromJson(it.toString())?.let { o -> ordersList.add(o) }
                      }
                    }
                  }

                  val cartStateDto = if (json.has("cartState") && !json.isNull("cartState")) {
                    cartAdapter.fromJson(json.getJSONObject("cartState").toString())
                  } else null

                  val checkoutSummaryDto = if (json.has("checkoutSummary") && !json.isNull("checkoutSummary")) {
                    checkoutAdapter.fromJson(json.getJSONObject("checkoutSummary").toString())
                  } else null

                  val qtyOpts = mutableListOf<String>()
                  if (json.has("quantityOptions") && !json.isNull("quantityOptions")) {
                    val arr = json.getJSONArray("quantityOptions")
                    for (i in 0 until arr.length()) qtyOpts.add(arr.getString(i))
                  }

                  emit(AiStreamEvent.Meta(messageId, trackedOrderDto, ordersList, itemsList, cartStateDto, checkoutSummaryDto, qtyOpts))
                }
                "chunk" -> {
                  val text = json.optString("text")
                  if (text.isNotEmpty()) {
                    emit(AiStreamEvent.Chunk(text))
                  }
                }
                "done" -> {
                  val messageId = if (json.has("messageId") && !json.isNull("messageId")) json.getString("messageId") else null
                  val fullReply = json.optString("fullReply", "")
                  val suggestions = mutableListOf<String>()
                  if (json.has("suggestions") && !json.isNull("suggestions")) {
                    val arr = json.getJSONArray("suggestions")
                    for (i in 0 until arr.length()) {
                      suggestions.add(arr.getString(i))
                    }
                  }
                  val cartStateDto = if (json.has("cartState") && !json.isNull("cartState")) {
                    cartAdapter.fromJson(json.getJSONObject("cartState").toString())
                  } else null
                  val checkoutSummaryDto = if (json.has("checkoutSummary") && !json.isNull("checkoutSummary")) {
                    checkoutAdapter.fromJson(json.getJSONObject("checkoutSummary").toString())
                  } else null
                  val qtyOpts = mutableListOf<String>()
                  if (json.has("quantityOptions") && !json.isNull("quantityOptions")) {
                    val arr = json.getJSONArray("quantityOptions")
                    for (i in 0 until arr.length()) qtyOpts.add(arr.getString(i))
                  }
                  emit(AiStreamEvent.Done(messageId, fullReply, suggestions, cartStateDto, checkoutSummaryDto, qtyOpts))
                }
                "error" -> {
                  emit(AiStreamEvent.Error(json.optString("error", "Streaming error.")))
                }
              }
            } catch (je: Exception) {
              Log.w(TAG, "Error parsing SSE chunk: ${je.message}")
            }
          }
        }
        line = reader.readLine()
      }
    } finally {
      try {
        reader.close()
      } catch (ignored: Exception) {}
    }
  }.flowOn(Dispatchers.IO)

  suspend fun sendChatMessage(
    message: String,
    canteenId: String? = null,
    conversationHistory: List<ChatMessage> = emptyList(),
    cartItems: List<AiCartItemInputDto>? = null,
    cartCanteenId: String? = null,
  ): Result<AiChatResponseDto> {
    val cleanPrompt = message.trim()

    return try {
      val authHeader = ensureStudentAuthHeader()
      val studentProfile = SessionManager.getStudentSession()
      val userDoc = SessionManager.getUserSession()
      val reg = studentProfile?.registrationNumber?.ifBlank { null } ?: userDoc?.registrationNumber?.ifBlank { null }
      val email = studentProfile?.email?.ifBlank { null } ?: userDoc?.email?.ifBlank { null }
      val name = studentProfile?.name?.ifBlank { null } ?: userDoc?.name?.ifBlank { null }
      val effectiveStudentId = reg ?: email ?: userDoc?.uid ?: "student_guest"

      val historyDtos = conversationHistory.takeLast(12).map {
        AiChatMessageDto(
          role = if (it.role == MessageRole.USER) "user" else "model",
          content = it.content,
        )
      }

      val request = AiChatRequestDto(
        message = cleanPrompt,
        canteenId = canteenId,
        conversationHistory = historyDtos,
        studentId = effectiveStudentId,
        cartItems = cartItems,
        cartCanteenId = cartCanteenId,
      )

      val response = apiService.sendAiMessage(
        body = request,
        authHeader = authHeader,
        studentIdHeader = effectiveStudentId,
        studentRegHeader = reg,
        studentEmailHeader = email,
        studentNameHeader = name,
      )

      if (response.isSuccessful && response.body() != null) {
        Result.success(response.body()!!)
      } else {
        val errMessage = response.errorBody()?.string() ?: "HTTP ${response.code()}"
        Log.w(TAG, "Backend returned error: $errMessage")
        Result.failure(IOException(errMessage))
      }
    } catch (e: Exception) {
      Log.w(TAG, "Backend unreachable: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun submitFeedback(
    messageId: String,
    userQuestion: String? = null,
    assistantResponse: String? = null,
    feedbackType: String,
    reason: String? = null,
  ): Result<Boolean> {
    return try {
      val token = SessionManager.getStudentToken()
      val authHeader = if (token.isNotBlank()) "Bearer $token" else null
      val req = AiFeedbackRequestDto(
        messageId = messageId,
        userQuestion = userQuestion,
        assistantResponse = assistantResponse,
        feedbackType = feedbackType,
        reason = reason,
      )
      val response = apiService.submitAiFeedback(req, authHeader)
      if (response.isSuccessful && response.body()?.success == true) {
        Result.success(true)
      } else {
        Result.failure(IOException("Server error: ${response.code()}"))
      }
    } catch (e: Exception) {
      Log.w(TAG, "submitFeedback failed: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun getSuggestions(): Result<List<String>> {
    return try {
      val response = apiService.getAiSuggestions()
      if (response.isSuccessful && response.body() != null) {
        Result.success(response.body()!!.suggestions)
      } else {
        Result.success(defaultSuggestions)
      }
    } catch (e: Exception) {
      Log.w(TAG, "getSuggestions exception: ${e.message}")
      Result.success(defaultSuggestions)
    }
  }

  suspend fun getMemory(): Result<AiMemoryResponseDto> {
    return try {
      val authHeader = ensureStudentAuthHeader()
      if (authHeader.isNullOrBlank()) {
        return Result.failure(IOException("Not authenticated"))
      }
      val response = apiService.getAiMemory(authHeader)
      if (response.isSuccessful && response.body() != null) {
        Result.success(response.body()!!)
      } else {
        Result.failure(IOException("HTTP ${response.code()}"))
      }
    } catch (e: Exception) {
      Log.w(TAG, "getMemory failed: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun updatePreferences(request: AiUpdatePreferencesRequestDto): Result<AiMemoryResponseDto> {
    return try {
      val authHeader = ensureStudentAuthHeader()
      if (authHeader.isNullOrBlank()) {
        return Result.failure(IOException("Not authenticated"))
      }
      val response = apiService.updateAiPreferences(request, authHeader)
      if (response.isSuccessful && response.body() != null) {
        Result.success(response.body()!!)
      } else {
        Result.failure(IOException("HTTP ${response.code()}"))
      }
    } catch (e: Exception) {
      Log.w(TAG, "updatePreferences failed: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun clearMemory(scope: String = "conversation"): Result<Boolean> {
    return try {
      val authHeader = ensureStudentAuthHeader()
      if (authHeader.isNullOrBlank()) {
        return Result.success(true)
      }
      val response = apiService.clearAiMemory(scope = scope, authHeader = authHeader)
      if (response.isSuccessful) Result.success(true) else Result.failure(IOException("HTTP ${response.code()}"))
    } catch (e: Exception) {
      Log.w(TAG, "clearMemory failed: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun performCartAction(request: AiCartActionRequestDto): Result<AiCartActionResponseDto> {
    return try {
      val authHeader = ensureStudentAuthHeader()
      if (authHeader.isNullOrBlank()) {
        return Result.failure(IOException("Please log in to manage your cart."))
      }
      val response = apiService.performAiCartAction(request, authHeader)
      if (response.isSuccessful && response.body() != null) {
        Result.success(response.body()!!)
      } else {
        val errBody = response.errorBody()?.string() ?: "HTTP ${response.code()}"
        Result.failure(IOException(errBody))
      }
    } catch (e: Exception) {
      Log.w(TAG, "performCartAction failed: ${e.message}")
      Result.failure(e)
    }
  }

  companion object {
    val defaultSuggestions = listOf(
      "Recommend something tasty",
      "What's popular today?",
      "Find food under ₹100",
      "Track my latest order",
      "Check my order status",
      "Explore available canteens",
    )
  }
}
