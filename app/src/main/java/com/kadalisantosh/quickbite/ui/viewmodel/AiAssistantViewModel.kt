// AiAssistantViewModel: ViewModel managing UI state and business logic for AiAssistant
package com.kadalisantosh.quickbite.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kadalisantosh.quickbite.data.api.AiAssistantRepository
import com.kadalisantosh.quickbite.data.api.AiCartActionRequestDto
import com.kadalisantosh.quickbite.data.api.AiCartItemInputDto
import com.kadalisantosh.quickbite.data.api.AiCartStateDto
import com.kadalisantosh.quickbite.data.api.AiCheckoutSummaryDto
import com.kadalisantosh.quickbite.data.api.AiMemoryResponseDto
import com.kadalisantosh.quickbite.data.api.AiStreamEvent
import com.kadalisantosh.quickbite.data.api.AiTrackedOrderDto
import com.kadalisantosh.quickbite.data.api.AiUpdatePreferencesRequestDto
import com.kadalisantosh.quickbite.data.api.ChatMessage
import com.kadalisantosh.quickbite.data.api.MessageRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID

class AiAssistantViewModel(
  private val repository: AiAssistantRepository = AiAssistantRepository(),
) : ViewModel() {

  private val TAG = "AiAssistantViewModel"

  private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
  val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

  private val _isLoading = MutableStateFlow(false)
  val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

  private val _errorMessage = MutableStateFlow<String?>(null)
  val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

  private val _suggestions = MutableStateFlow<List<String>>(AiAssistantRepository.defaultSuggestions)
  val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

  private val _inputText = MutableStateFlow("")
  val inputText: StateFlow<String> = _inputText.asStateFlow()

  private val _memoryState = MutableStateFlow<AiMemoryResponseDto?>(null)
  val memoryState: StateFlow<AiMemoryResponseDto?> = _memoryState.asStateFlow()

  private val _isMemoryLoading = MutableStateFlow(false)
  val isMemoryLoading: StateFlow<Boolean> = _isMemoryLoading.asStateFlow()

  private var hasLoadedInitialHistory = false
  private var lastUserMessage: String? = null
  private var lastCartItems: List<AiCartItemInputDto>? = null
  private var lastCartCanteenId: String? = null

  private val _isProcessingOrder = MutableStateFlow(false)
  val isProcessingOrder: StateFlow<Boolean> = _isProcessingOrder.asStateFlow()

  fun setProcessingOrder(processing: Boolean) {
    _isProcessingOrder.value = processing
  }

  init {
    loadSuggestions()
    loadMemoryAndHistory()
  }

  fun loadMemoryAndHistory(forceReload: Boolean = false) {
    viewModelScope.launch {
      _isMemoryLoading.value = true
      try {
        val res = repository.getMemory()
        if (res.isSuccess) {
          val mem = res.getOrNull()
          _memoryState.value = mem
          if (!hasLoadedInitialHistory || forceReload) {
            hasLoadedInitialHistory = true
            if (_messages.value.isEmpty() && mem != null && mem.interactionHistory.recentMessages.isNotEmpty()) {
              val restored = mem.interactionHistory.recentMessages.map { m ->
                ChatMessage(
                  role = if (m.role == "user") MessageRole.USER else MessageRole.ASSISTANT,
                  content = m.content,
                )
              }
              _messages.value = restored
            }
          }
        }
      } catch (_: Throwable) {
      } finally {
        _isMemoryLoading.value = false
      }
    }
  }

  fun updatePreferences(
    dietary: String? = null,
    spiceLevel: String? = null,
    removeNote: String? = null,
    addNote: String? = null,
  ) {
    viewModelScope.launch {
      val res = repository.updatePreferences(
        AiUpdatePreferencesRequestDto(
          dietary = dietary,
          spiceLevel = spiceLevel,
          removeNote = removeNote,
          addNote = addNote,
        )
      )
      if (res.isSuccess) {
        loadMemoryAndHistory(forceReload = false)
      }
    }
  }

  fun clearPreferences() {
    viewModelScope.launch {
      val res = repository.clearMemory(scope = "preferences")
      if (res.isSuccess) {
        loadMemoryAndHistory(forceReload = false)
      }
    }
  }

  fun onInputTextChanged(text: String) {
    _inputText.value = text
  }

  fun loadSuggestions() {
    viewModelScope.launch {
      try {
        val res = repository.getSuggestions()
        if (res.isSuccess) {
          val list = res.getOrNull()
          if (!list.isNullOrEmpty()) {
            _suggestions.value = list
          }
        }
      } catch (e: Throwable) {
        // Fall back quietly to default chips
      }
    }
  }

  fun sendMessage(
    promptText: String? = null,
    canteenId: String? = null,
    cartItems: List<AiCartItemInputDto>? = lastCartItems,
    cartCanteenId: String? = lastCartCanteenId,
  ) {
    val textToSend = (promptText ?: _inputText.value).trim()
    if (textToSend.isEmpty() || _isLoading.value) return

    _inputText.value = ""
    _errorMessage.value = null
    lastUserMessage = textToSend
    lastCartItems = cartItems
    lastCartCanteenId = cartCanteenId

    val priorHistory = _messages.value.filter { !it.isError && it.content.isNotBlank() }

    val userMessage = ChatMessage(
      role = MessageRole.USER,
      content = textToSend,
    )

    _messages.value = _messages.value + userMessage
    _isLoading.value = true

    val assistantMsgId = UUID.randomUUID().toString()

    viewModelScope.launch {
      var hasAppendedAssistantBubble = false
      val currentReply = StringBuilder()

      try {
        repository.streamChatMessage(
          message = textToSend,
          canteenId = canteenId,
          conversationHistory = priorHistory,
          cartItems = cartItems,
          cartCanteenId = cartCanteenId,
        ).catch { streamErr ->
          Log.w(TAG, "Stream flow error: ${streamErr.message}")
          if (currentReply.isEmpty()) {
            _messages.value = _messages.value.filterNot { it.id == assistantMsgId }
            fallbackSyncCall(textToSend, canteenId, priorHistory, assistantMsgId, cartItems, cartCanteenId)
          } else {
            _isLoading.value = false
          }
        }.collect { event ->
          when (event) {
            is AiStreamEvent.Meta -> {
              if (!hasAppendedAssistantBubble) {
                hasAppendedAssistantBubble = true
                val newMsg = ChatMessage(
                  id = assistantMsgId,
                  role = MessageRole.ASSISTANT,
                  content = "",
                  messageId = event.messageId,
                  recommendedItems = event.recommendedItems,
                  trackedOrder = event.trackedOrder,
                  selectableOrders = if (event.trackedOrder == null && event.activeOrders.size > 1) event.activeOrders else emptyList(),
                  cartState = event.cartState,
                  checkoutSummary = event.checkoutSummary,
                  quantityOptions = event.quantityOptions,
                )
                _messages.value = _messages.value + newMsg
              } else {
                updateAssistantMessage(assistantMsgId) { msg ->
                  msg.copy(
                    messageId = event.messageId ?: msg.messageId,
                    recommendedItems = event.recommendedItems,
                    trackedOrder = event.trackedOrder,
                    selectableOrders = if (event.trackedOrder == null && event.activeOrders.size > 1) event.activeOrders else emptyList(),
                    cartState = event.cartState ?: msg.cartState,
                    checkoutSummary = event.checkoutSummary ?: msg.checkoutSummary,
                    quantityOptions = if (event.quantityOptions.isNotEmpty()) event.quantityOptions else msg.quantityOptions,
                  )
                }
              }
            }
            is AiStreamEvent.Chunk -> {
              currentReply.append(event.text)
              if (!hasAppendedAssistantBubble) {
                hasAppendedAssistantBubble = true
                val newMsg = ChatMessage(
                  id = assistantMsgId,
                  role = MessageRole.ASSISTANT,
                  content = currentReply.toString(),
                )
                _messages.value = _messages.value + newMsg
              } else {
                updateAssistantMessage(assistantMsgId) { msg ->
                  msg.copy(content = currentReply.toString())
                }
              }
            }
            is AiStreamEvent.Done -> {
              _isLoading.value = false
              val finalContent = if (currentReply.isNotEmpty()) currentReply.toString() else event.fullReply
              if (!hasAppendedAssistantBubble) {
                hasAppendedAssistantBubble = true
                val newMsg = ChatMessage(
                  id = assistantMsgId,
                  role = MessageRole.ASSISTANT,
                  content = finalContent.ifBlank { "Here is the information from QuickBite." },
                  messageId = event.messageId,
                  cartState = event.cartState,
                  checkoutSummary = event.checkoutSummary,
                  quantityOptions = event.quantityOptions,
                )
                _messages.value = _messages.value + newMsg
              } else {
                updateAssistantMessage(assistantMsgId) { msg ->
                  msg.copy(
                    content = finalContent.ifBlank { msg.content.ifBlank { "Here is the information from QuickBite." } },
                    messageId = event.messageId ?: msg.messageId,
                    cartState = event.cartState ?: msg.cartState,
                    checkoutSummary = event.checkoutSummary ?: msg.checkoutSummary,
                    quantityOptions = if (event.quantityOptions.isNotEmpty()) event.quantityOptions else msg.quantityOptions,
                  )
                }
              }
              if (event.suggestions.isNotEmpty()) {
                _suggestions.value = event.suggestions
              }
            }
            is AiStreamEvent.Error -> {
              if (currentReply.isEmpty()) {
                _messages.value = _messages.value.filterNot { it.id == assistantMsgId }
                fallbackSyncCall(textToSend, canteenId, priorHistory, assistantMsgId, cartItems, cartCanteenId)
              } else {
                _isLoading.value = false
              }
            }
          }
        }
      } catch (e: Exception) {
        if (currentReply.isEmpty()) {
          _messages.value = _messages.value.filterNot { it.id == assistantMsgId }
          fallbackSyncCall(textToSend, canteenId, priorHistory, assistantMsgId, cartItems, cartCanteenId)
        } else {
          _isLoading.value = false
        }
      }
    }
  }

  private suspend fun fallbackSyncCall(
    prompt: String,
    canteenId: String?,
    priorHistory: List<ChatMessage>,
    assistantMsgId: String,
    cartItems: List<AiCartItemInputDto>? = null,
    cartCanteenId: String? = null,
  ) {
    try {
      val result = repository.sendChatMessage(
        message = prompt,
        canteenId = canteenId,
        conversationHistory = priorHistory,
        cartItems = cartItems,
        cartCanteenId = cartCanteenId,
      )
      _isLoading.value = false

      if (result.isSuccess) {
        val response = result.getOrThrow()
        val replyText = response.reply ?: "I couldn't process that right now. Please try again."
        val newMsg = ChatMessage(
          id = assistantMsgId,
          role = MessageRole.ASSISTANT,
          content = replyText,
          recommendedItems = response.recommendedItems,
          trackedOrder = response.trackedOrder,
          selectableOrders = if (response.trackedOrder == null && response.activeOrders.size > 1) response.activeOrders else emptyList(),
          cartState = response.cartState,
          checkoutSummary = response.checkoutSummary,
          quantityOptions = response.quantityOptions ?: emptyList(),
          messageId = response.messageId,
        )
        _messages.value = _messages.value + newMsg

        if (response.suggestions.isNotEmpty()) {
          _suggestions.value = response.suggestions
        }
      } else {
        val ex = result.exceptionOrNull()
        val friendlyError = getFriendlyErrorMessage(ex)
        _errorMessage.value = friendlyError
        val errorMsg = ChatMessage(
          id = assistantMsgId,
          role = MessageRole.ASSISTANT,
          content = friendlyError,
          isError = true,
        )
        _messages.value = _messages.value + errorMsg
      }
    } catch (t: Throwable) {
      _isLoading.value = false
      val friendlyError = getFriendlyErrorMessage(t)
      _errorMessage.value = friendlyError
      val errorMsg = ChatMessage(
        id = assistantMsgId,
        role = MessageRole.ASSISTANT,
        content = friendlyError,
        isError = true,
      )
      _messages.value = _messages.value + errorMsg
    }
  }

  private fun updateAssistantMessage(id: String, transform: (ChatMessage) -> ChatMessage) {
    val list = _messages.value.toMutableList()
    val index = list.indexOfFirst { it.id == id }
    if (index != -1) {
      list[index] = transform(list[index])
      _messages.value = list
    }
  }

  private fun getFriendlyErrorMessage(throwable: Throwable?): String {
    return when (throwable) {
      is UnknownHostException -> "You appear to be offline. Please check your internet connection."
      is SocketTimeoutException -> "The connection timed out. Please tap Retry."
      else -> {
        val msg = throwable?.message?.lowercase() ?: ""
        when {
          msg.contains("404") || msg.contains("not found") ->
            "QuickBite server is updating or waking up on Render. Please wait a moment and tap Retry."
          msg.contains("429") || msg.contains("too many") ->
            "High campus demand on MunchMate right now. Please wait a moment and tap Retry."
          msg.contains("failed to connect") || msg.contains("timeout") ->
            "Could not connect to QuickBite server. Please check your internet or tap Retry."
          else ->
            "Sorry, I ran into an issue connecting to the QuickBite server. Please check your internet or tap Retry."
        }
      }
    }
  }

  fun onFeedbackSelected(
    targetMessage: ChatMessage,
    feedbackType: String,
    reason: String? = null,
  ) {
    val currentMessages = _messages.value
    val index = currentMessages.indexOfFirst { it.id == targetMessage.id }
    if (index == -1) return

    val updatedMessage = targetMessage.copy(
      userFeedback = feedbackType,
      feedbackReason = reason,
    )

    val updatedList = currentMessages.toMutableList()
    updatedList[index] = updatedMessage
    _messages.value = updatedList

    val userQuestion = currentMessages.take(index).lastOrNull { it.role == MessageRole.USER }?.content ?: ""
    val backendMessageId = targetMessage.messageId ?: targetMessage.id

    viewModelScope.launch {
      repository.submitFeedback(
        messageId = backendMessageId,
        userQuestion = userQuestion,
        assistantResponse = targetMessage.content,
        feedbackType = feedbackType,
        reason = reason,
      )
    }
  }

  fun retryLastMessage(canteenId: String? = null) {
    lastUserMessage?.let { prompt ->
      val currentList = _messages.value.toMutableList()
      // Remove trailing error message
      if (currentList.isNotEmpty() && currentList.last().isError) {
        currentList.removeAt(currentList.lastIndex)
      }
      // Also remove preceding user message so it isn't duplicated
      if (currentList.isNotEmpty() && currentList.last().role == MessageRole.USER && currentList.last().content == prompt) {
        currentList.removeAt(currentList.lastIndex)
      }
      _messages.value = currentList
      sendMessage(promptText = prompt, canteenId = canteenId)
    }
  }

  fun performDirectCartAction(
    action: String,
    dishNameOrId: String? = null,
    quantity: Int? = null,
    canteenId: String? = null,
    fulfillmentType: String = "TAKEAWAY",
    targetMessageId: String? = null,
    onComplete: (com.kadalisantosh.quickbite.data.api.AiCartActionResponseDto?) -> Unit = {},
  ) {
    viewModelScope.launch {
      val res = repository.performCartAction(
        AiCartActionRequestDto(
          action = action,
          dishNameOrId = dishNameOrId,
          quantity = quantity,
          canteenId = canteenId,
          fulfillmentType = fulfillmentType,
        )
      )
      val body = res.getOrNull()
      if (body != null && body.success && targetMessageId != null) {
        val updatedSummary = body.checkoutSummary ?: if (!body.isEmpty && body.items.isNotEmpty()) {
          AiCheckoutSummaryDto(
            canteenId = body.canteenId,
            canteenName = body.canteenName,
            fulfillmentType = fulfillmentType,
            items = body.items,
            itemsSubtotal = body.itemsSubtotal,
            packagingCharge = body.packagingCharge,
            taxAmount = body.taxAmount,
            totalAmount = body.totalAmount,
          )
        } else null
        updateAssistantMessage(targetMessageId) { msg ->
          msg.copy(
            checkoutSummary = updatedSummary,
            cartState = AiCartStateDto(
              isEmpty = body.isEmpty,
              canteenId = body.canteenId,
              canteenName = body.canteenName,
              itemCount = body.itemCount,
              items = body.items,
              itemsSubtotal = body.itemsSubtotal,
              packagingCharge = body.packagingCharge,
              taxAmount = body.taxAmount,
              totalAmount = body.totalAmount,
            ),
          )
        }
      }
      onComplete(body)
    }
  }

  fun appendConfirmedOrderMessage(order: AiTrackedOrderDto) {
    _isProcessingOrder.value = false
    val msg = ChatMessage(
      role = MessageRole.ASSISTANT,
      content = "Your order **#${order.orderId}** at **${order.canteenName}** is confirmed!\n• Token Number: **#${order.tokenNumber}**\n• Total Paid: **₹${order.totalAmount.toInt()}** (${order.paymentStatus})\n• Status: **${order.status}**",
      confirmedOrder = order,
      trackedOrder = order,
    )
    _messages.value = _messages.value + msg
    _suggestions.value = listOf(
      "Track order #${order.orderId}",
      "What's popular today?",
    )
  }

  fun appendPaymentFailureMessage(reason: String, checkoutSummary: AiCheckoutSummaryDto?) {
    _isProcessingOrder.value = false
    val msg = ChatMessage(
      role = MessageRole.ASSISTANT,
      content = "Payment was not completed: $reason\nYour cart items are still saved. You can retry payment or switch to Pay at Pickup.",
      checkoutSummary = checkoutSummary,
      paymentFailedMessage = reason,
    )
    _messages.value = _messages.value + msg
  }

  fun clearConversation() {
    _messages.value = emptyList()
    _errorMessage.value = null
    viewModelScope.launch {
      repository.clearMemory(scope = "conversation")
      loadMemoryAndHistory(forceReload = false)
    }
  }
}
