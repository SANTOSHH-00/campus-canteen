// AiAssistantScreen: Jetpack Compose screen for AiAssistant user interface
package com.kadalisantosh.quickbite.ui.screens

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.kadalisantosh.quickbite.R
import com.kadalisantosh.quickbite.data.CartItem
import com.kadalisantosh.quickbite.data.FoodCategory
import com.kadalisantosh.quickbite.data.FoodItem
import com.kadalisantosh.quickbite.data.OrderRecord
import com.kadalisantosh.quickbite.data.OrderStatus
import com.kadalisantosh.quickbite.data.api.AiCartItemInputDto
import com.kadalisantosh.quickbite.data.api.AiCheckoutSummaryDto
import com.kadalisantosh.quickbite.data.api.AiOrderItemDto
import com.kadalisantosh.quickbite.data.api.AiRecommendedItemDto
import com.kadalisantosh.quickbite.data.api.AiTrackedOrderDto
import com.kadalisantosh.quickbite.data.api.ChatMessage
import com.kadalisantosh.quickbite.data.api.MessageRole
import com.kadalisantosh.quickbite.data.api.MongoOrderDto
import com.kadalisantosh.quickbite.data.api.MongoOrderItemDto
import com.kadalisantosh.quickbite.data.session.SessionManager
import com.kadalisantosh.quickbite.ui.components.MunchMateIcon
import com.kadalisantosh.quickbite.ui.state.CanteenAppState
import com.kadalisantosh.quickbite.util.RazorpayPaymentBridge
import java.util.UUID
import com.kadalisantosh.quickbite.ui.theme.BlackPrimary
import com.kadalisantosh.quickbite.ui.theme.BorderGray
import com.kadalisantosh.quickbite.ui.theme.CardSurface
import com.kadalisantosh.quickbite.ui.theme.DrawerAmber
import com.kadalisantosh.quickbite.ui.theme.DrawerAmberDark
import com.kadalisantosh.quickbite.ui.theme.DrawerAmberLight
import com.kadalisantosh.quickbite.ui.theme.GoldenAmber
import com.kadalisantosh.quickbite.ui.theme.MintFresh
import com.kadalisantosh.quickbite.ui.theme.PureWhite
import com.kadalisantosh.quickbite.ui.theme.SoftGray
import com.kadalisantosh.quickbite.ui.theme.SpiceRed
import com.kadalisantosh.quickbite.ui.theme.TextDark
import com.kadalisantosh.quickbite.ui.theme.TextMuted
import com.kadalisantosh.quickbite.ui.theme.WarmCream
import com.kadalisantosh.quickbite.ui.viewmodel.AiAssistantViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantScreen(
  appState: CanteenAppState,
  onBack: (() -> Unit)? = null,
  onClose: (() -> Unit)? = onBack,
  onRequestExpand: () -> Unit = {},
  viewModel: AiAssistantViewModel = viewModel(),
  modifier: Modifier = Modifier,
) {
  val messages by viewModel.messages.collectAsState()
  val isLoading by viewModel.isLoading.collectAsState()
  val isProcessingOrder by viewModel.isProcessingOrder.collectAsState()
  val suggestions by viewModel.suggestions.collectAsState()
  val inputText by viewModel.inputText.collectAsState()
  val errorMessage by viewModel.errorMessage.collectAsState()
  val memoryState by viewModel.memoryState.collectAsState()

  var showMemoryDialog by remember { mutableStateOf(false) }
  var showCustomQtyDialog by remember { mutableStateOf(false) }
  var customQtyInput by remember { mutableStateOf("") }
  val listState = rememberLazyListState()
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  fun sendChatPrompt(prompt: String? = null) {
    onRequestExpand()
    val cartInputs = appState.cartItems.map {
      AiCartItemInputDto(
        itemId = it.foodItem.id,
        name = it.foodItem.name,
        price = it.foodItem.price.toDouble(),
        quantity = it.quantity,
      )
    }
    viewModel.sendMessage(
      promptText = prompt,
      canteenId = appState.selectedCanteen.id,
      cartItems = cartInputs,
      cartCanteenId = appState.selectedCanteen.id,
    )
  }

  fun handleInChatCheckoutPay(
    summary: AiCheckoutSummaryDto,
    fulfillmentType: String,
    paymentMethod: String,
  ) {
    if (isProcessingOrder) return
    val studentProfile = SessionManager.getStudentSession()
    val userDoc = SessionManager.getUserSession()
    val studentId = studentProfile?.registrationNumber?.ifBlank { null }
      ?: userDoc?.registrationNumber?.ifBlank { null }
      ?: userDoc?.uid?.ifBlank { null }
      ?: appState.currentUser?.registrationNumber?.ifBlank { null }
      ?: ""

    if (studentId.isBlank() || studentId.contains("guest", ignoreCase = true)) {
      viewModel.appendPaymentFailureMessage("Please sign in to your student account to complete your order.", summary)
      return
    }

    val idempotencyKey = UUID.randomUUID().toString()
    val orderItems = summary.items.map {
      MongoOrderItemDto(
        itemId = it.itemId.ifBlank { it.id },
        name = it.name,
        price = it.price.toInt(),
        quantity = it.quantity,
        imageUrl = it.imageUrl,
      )
    }

    suspend fun finalizeOrderOnBackend(
      rzpOrderId: String,
      rzpPaymentId: String,
      rzpSignature: String,
      method: String,
      status: String,
    ) {
      val dto = MongoOrderDto(
        orderId = "",
        studentId = studentId,
        studentName = appState.displayUserName,
        studentPhone = appState.currentUser?.phone ?: "",
        studentCourse = appState.currentUser?.course ?: "",
        studentRollNumber = studentProfile?.registrationNumber ?: appState.currentUser?.registrationNumber ?: "",
        canteenId = summary.canteenId,
        pickupCanteenName = summary.canteenName,
        items = orderItems,
        itemsSubtotal = summary.itemsSubtotal.toInt(),
        packagingCharge = summary.packagingCharge.toInt(),
        taxAmount = summary.taxAmount.toInt(),
        totalAmount = summary.totalAmount.toInt(),
        fulfillmentType = fulfillmentType,
        paymentMethod = method,
        paymentStatus = status,
        razorpayOrderId = rzpOrderId,
        razorpayPaymentId = rzpPaymentId,
        razorpaySignature = rzpSignature,
        pickupPreference = if (summary.pickupTime.equals("ASAP", ignoreCase = true)) "Pickup ASAP" else "Pickup at ${summary.pickupTime}",
        customerPickupTime = summary.pickupTime,
      )
      val orderRes = com.kadalisantosh.quickbite.data.api.ApiClient.apiService.createOrder(dto, idempotencyKey = idempotencyKey)
      val created = orderRes.body()
      if (orderRes.isSuccessful && created != null) {
        viewModel.performDirectCartAction(action = "clear")
        appState.clearCart()
        appState.refreshOrders()
        viewModel.appendConfirmedOrderMessage(
          AiTrackedOrderDto(
            orderId = created.orderId,
            tokenNumber = created.tokenNumber.ifBlank { created.orderId.takeLast(3) },
            canteenId = created.canteenId,
            canteenName = created.pickupCanteenName.ifBlank { summary.canteenName },
            status = created.status.ifBlank { "PENDING" },
            paymentStatus = created.paymentStatus.ifBlank { status },
            paymentMethod = method,
            totalAmount = created.totalAmount.toDouble(),
            orderDate = created.orderPlacedAtLocal?.ifBlank { "Just now" } ?: "Just now",
            estimatedReadyTime = created.estimatedReadyTime.ifBlank { "5-10 mins" },
            pickupLocation = created.pickupLocation.ifBlank { "Counter 1" },
            itemsSummary = summary.items.joinToString(", ") { "${it.name} x${it.quantity}" },
            items = summary.items.map { AiOrderItemDto(it.itemId, it.name, it.quantity, it.price) },
          )
        )
      } else {
        val errText = orderRes.errorBody()?.string() ?: "Order creation failed. Please try again."
        viewModel.appendPaymentFailureMessage(errText, summary)
      }
    }

    val activity = context as? Activity
    viewModel.setProcessingOrder(true)

    coroutineScope.launch {
      if (paymentMethod == "PAY_AT_PICKUP" || activity == null) {
        finalizeOrderOnBackend("", "", "", "PAY_AT_PICKUP", "PENDING")
        return@launch
      }

      try {
        val createRes = appState.firestoreRepo.createPaymentOrder(
          amount = summary.totalAmount,
          canteenId = summary.canteenId,
          fulfillmentType = fulfillmentType,
        )
        val paymentOrderDto = createRes.getOrNull()
        val keyId = paymentOrderDto?.keyId?.trim()?.takeIf { it.isNotBlank() && !it.contains("simulation") }
          ?: "rzp_test_U1WGhPfztyvRk4"
        val rzpOrderId = paymentOrderDto?.razorpayOrderId?.trim()
          ?.takeIf { it.isNotBlank() && !it.startsWith("order_sim_") }.orEmpty()
        val amountInPaise = if ((paymentOrderDto?.amount ?: 0) > 0) paymentOrderDto!!.amount else (summary.totalAmount * 100).toInt()

        RazorpayPaymentBridge.startPayment(
          activity = activity,
          keyId = keyId,
          razorpayOrderId = rzpOrderId,
          amountInPaise = amountInPaise,
          canteenName = summary.canteenName,
          customerName = appState.displayUserName,
          customerEmail = appState.currentUser?.email ?: "",
          customerPhone = appState.currentUser?.phone ?: "",
          onSuccess = { payRes ->
            coroutineScope.launch {
              var verified = true
              if (payRes.orderId.isNotBlank() && payRes.signature.isNotBlank()) {
                val verifyRes = appState.firestoreRepo.verifyPayment(
                  razorpayOrderId = payRes.orderId,
                  razorpayPaymentId = payRes.paymentId,
                  razorpaySignature = payRes.signature,
                )
                verified = verifyRes.isSuccess && (verifyRes.getOrNull()?.success == true)
              }
              if (!verified) {
                viewModel.appendPaymentFailureMessage(
                  "Payment signature verification failed on the server. Please contact support if amount was debited.",
                  summary,
                )
                return@launch
              }
              finalizeOrderOnBackend(
                rzpOrderId = payRes.orderId,
                rzpPaymentId = payRes.paymentId,
                rzpSignature = payRes.signature,
                method = "RAZORPAY",
                status = "PAID",
              )
            }
          },
          onError = { failure ->
            viewModel.appendPaymentFailureMessage(failure.message, summary)
          },
        )
      } catch (e: Exception) {
        viewModel.appendPaymentFailureMessage(
          e.localizedMessage ?: "Failed to launch Razorpay checkout.",
          summary,
        )
      }
    }
  }

  // Auto-scroll to latest message and expand sheet when generating answer
  val lastMsgLength = messages.lastOrNull()?.content?.length ?: 0
  LaunchedEffect(messages.size, lastMsgLength, isLoading) {
    if (isLoading) {
      onRequestExpand()
    }
    if (messages.isNotEmpty() || isLoading) {
      val targetIndex = if (isLoading) messages.size else maxOf(0, messages.size - 1)
      listState.animateScrollToItem(targetIndex)
    }
  }

  // Automatically expand sheet to full screen when answering begins or messages are present
  LaunchedEffect(isLoading) {
    if (isLoading) {
      onRequestExpand()
    }
  }

  LaunchedEffect(messages.size) {
    if (messages.isNotEmpty()) {
      onRequestExpand()
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(WarmCream)
      .imePadding()
  ) {
    MunchMateTopBar(
      onBack = onBack,
      onClose = onClose,
      onClearChat = { viewModel.clearConversation() },
      onOpenMemory = {
        viewModel.loadMemoryAndHistory(forceReload = false)
        showMemoryDialog = true
      },
      hasMessages = messages.isNotEmpty(),
    )

    if (showMemoryDialog) {
      MunchMateMemoryDialog(
        memoryState = memoryState,
        onDismiss = { showMemoryDialog = false },
        onRemoveNote = { note -> viewModel.updatePreferences(removeNote = note) },
        onClearPreferences = { viewModel.clearPreferences() },
        onClearConversation = {
          viewModel.clearConversation()
          showMemoryDialog = false
        },
      )
    }

    if (showCustomQtyDialog) {
      AlertDialog(
        onDismissRequest = { showCustomQtyDialog = false },
        containerColor = PureWhite,
        title = { Text("Enter Quantity", fontWeight = FontWeight.Bold, color = BlackPrimary) },
        text = {
          OutlinedTextField(
            value = customQtyInput,
            onValueChange = { v -> customQtyInput = v.filter { it.isDigit() }.take(2) },
            placeholder = { Text("e.g. 4") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
          )
        },
        confirmButton = {
          TextButton(
            onClick = {
              val qty = customQtyInput.toIntOrNull()
              if (qty != null && qty > 0) {
                showCustomQtyDialog = false
                customQtyInput = ""
                sendChatPrompt(qty.toString())
              }
            }
          ) {
            Text("Confirm", color = DrawerAmberDark, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { showCustomQtyDialog = false }) {
            Text("Cancel", color = TextMuted)
          }
        },
      )
    }

    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
    ) {
      if (messages.isEmpty()) {
        // Welcome Screen State with clean greeting & suggestion chips
        MunchMateWelcomeContent(
          suggestions = suggestions,
          appState = appState,
          onSuggestionClick = { prompt -> sendChatPrompt(prompt) },
        )
      } else {
        // Active Messages List
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          items(messages, key = { it.id }) { message ->
            ChatBubbleItem(
              message = message,
              appState = appState,
              isProcessingOrder = isProcessingOrder,
              onRetry = {
                onRequestExpand()
                viewModel.retryLastMessage(canteenId = appState.selectedCanteen.id)
              },
              onFeedback = { msg, type, reason ->
                viewModel.onFeedbackSelected(msg, type, reason)
              },
              onSelectOrder = { orderDto ->
                sendChatPrompt("Track order #${orderDto.orderId}")
              },
              onSelectQuantity = { qtyText ->
                if (qtyText.equals("Custom", ignoreCase = true)) {
                  customQtyInput = ""
                  showCustomQtyDialog = true
                } else {
                  sendChatPrompt(qtyText)
                }
              },
              onSyncAddItem = { recItem ->
                viewModel.performDirectCartAction(
                  action = "add",
                  dishNameOrId = recItem.id,
                  quantity = 1,
                  canteenId = recItem.canteenId,
                )
              },
              onCheckoutQuantityChange = { msgId, itemId, newQty, fulfillmentType ->
                viewModel.performDirectCartAction(
                  action = if (newQty <= 0) "remove" else "update",
                  dishNameOrId = itemId,
                  quantity = newQty.coerceAtLeast(0),
                  fulfillmentType = fulfillmentType,
                  targetMessageId = msgId,
                )
              },
              onFulfillmentChange = { msgId, fulfillmentType ->
                viewModel.performDirectCartAction(
                  action = "checkout",
                  fulfillmentType = fulfillmentType,
                  targetMessageId = msgId,
                )
              },
              onConfirmAndPay = { summary, fulfillmentType, paymentMethod ->
                handleInChatCheckoutPay(summary, fulfillmentType, paymentMethod)
              },
              onAddMoreItems = {
                sendChatPrompt("I want to add more items")
              },
            )
          }

          if (isLoading) {
            item(key = "loading_indicator") {
              MunchMateThinkingBubble()
            }
          }
        }
      }
    }

    // Dynamic Suggestion Chips Row (shown above input bar when messages exist)
    if (messages.isNotEmpty() && suggestions.isNotEmpty()) {
      LazyRow(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 4.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(suggestions) { chip ->
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = PureWhite,
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderGray),
            modifier = Modifier.clickable {
              sendChatPrompt(chip)
            },
          ) {
            Text(
              text = chip,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              color = BlackPrimary,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
      }
    }

    // Always-docked bottom input bar (Classic Bot Theme)
    MunchMateChatInputBar(
      inputText = inputText,
      onTextChanged = { viewModel.onInputTextChanged(it) },
      onSend = {
        sendChatPrompt()
      },
      isLoading = isLoading,
      onRequestExpand = onRequestExpand,
    )
  }
}

@Composable
private fun MunchMateTopBar(
  onClearChat: () -> Unit,
  onOpenMemory: () -> Unit,
  hasMessages: Boolean,
  onBack: (() -> Unit)? = null,
  onClose: (() -> Unit)? = null,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(WarmCream)
      .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (onBack != null && onClose == null) {
        IconButton(
          onClick = onBack,
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(SoftGray.copy(alpha = 0.6f)),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = BlackPrimary,
            modifier = Modifier.size(18.dp),
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
      }

      // MunchMate Identity Icon (Native Vector Chef Bot)
      Box(
        modifier = Modifier
          .size(40.dp)
          .shadow(2.dp, CircleShape)
          .clip(CircleShape)
          .background(PureWhite)
          .border(1.5.dp, DrawerAmberLight, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        MunchMateIcon(
          modifier = Modifier.size(32.dp),
        )
      }

      Spacer(modifier = Modifier.width(10.dp))

      Column {
        Text(
          text = "MunchMate",
          fontSize = 17.sp,
          fontWeight = FontWeight.Bold,
          color = BlackPrimary,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(6.dp)
              .clip(CircleShape)
              .background(MintFresh),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "Online · Food & Order Assistant",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = TextMuted,
          )
        }
      }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onOpenMemory) {
        Icon(
          imageVector = Icons.Default.Psychology,
          contentDescription = "Memory & Preferences",
          tint = DrawerAmberDark,
          modifier = Modifier.size(22.dp),
        )
      }
      if (hasMessages) {
        IconButton(onClick = onClearChat) {
          Icon(
            imageVector = Icons.Default.DeleteSweep,
            contentDescription = "Clear Chat",
            tint = TextMuted,
            modifier = Modifier.size(22.dp),
          )
        }
      }
      if (onClose != null) {
        IconButton(
          onClick = onClose,
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(SoftGray.copy(alpha = 0.6f)),
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Close",
            tint = BlackPrimary,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }

  HorizontalDivider(
    thickness = 1.dp,
    color = BorderGray.copy(alpha = 0.6f),
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MunchMateWelcomeContent(
  suggestions: List<String>,
  appState: CanteenAppState? = null,
  onSuggestionClick: (String) -> Unit,
) {
  val studentName = appState?.currentUser?.name?.trim() ?: appState?.displayUserName?.trim().orEmpty()
  val firstName = studentName
    .split(" ")
    .firstOrNull { it.isNotBlank() && !it.equals("Guest", ignoreCase = true) }

  val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
  val timeGreeting = when (hour) {
    in 4..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..21 -> "Good evening"
    else -> "Hello"
  }

  val welcomeGreeting = if (!firstName.isNullOrBlank()) {
    "$timeGreeting, $firstName!"
  } else {
    "$timeGreeting!"
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    // Elegant Header with MunchMate Chef Bot Icon
    Box(
      modifier = Modifier
        .size(68.dp)
        .shadow(6.dp, CircleShape, spotColor = DrawerAmber.copy(alpha = 0.4f))
        .clip(CircleShape)
        .background(PureWhite)
        .border(2.dp, DrawerAmberLight, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      MunchMateIcon(
        modifier = Modifier.size(46.dp),
      )
    }

    Spacer(modifier = Modifier.height(14.dp))

    Text(
      text = welcomeGreeting,
      fontSize = 20.sp,
      fontWeight = FontWeight.ExtraBold,
      color = BlackPrimary,
      textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(4.dp))

    Text(
      text = "Ask about food items, canteen queues, or track live orders",
      fontSize = 13.sp,
      fontWeight = FontWeight.Normal,
      color = TextMuted,
      textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(20.dp))

    val activeSuggestions = if (suggestions.isNotEmpty()) {
      suggestions
    } else {
      listOf(
        "⚡ Ready in under 5 mins",
        "🍕 Popular food today",
        "⏱️ Shortest canteen queue?",
        "📦 Track my live order",
        "🥗 Healthy veg options",
        "☕ Chai & Coffee menu",
        "💰 Best meals under ₹50"
      )
    }

    // Quick feature suggestion cards that comfortably occupy the space
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 4.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onSuggestionClick("What can I get ready in 5 minutes?") },
          shape = RoundedCornerShape(14.dp),
          color = PureWhite,
          border = androidx.compose.foundation.BorderStroke(1.dp, BorderGray.copy(alpha = 0.7f)),
          shadowElevation = 1.dp,
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(DrawerAmberLight),
              contentAlignment = Alignment.Center,
            ) {
              Text("⚡", fontSize = 16.sp)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text("Quick Bites", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = BlackPrimary)
              Text("Ready under 5 min", fontSize = 11.sp, color = TextMuted)
            }
          }
        }

        Surface(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onSuggestionClick("Which canteen has the shortest queue?") },
          shape = RoundedCornerShape(14.dp),
          color = PureWhite,
          border = androidx.compose.foundation.BorderStroke(1.dp, BorderGray.copy(alpha = 0.7f)),
          shadowElevation = 1.dp,
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(0xFFDCFCE7)),
              contentAlignment = Alignment.Center,
            ) {
              Text("⏱️", fontSize = 16.sp)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text("Low Wait", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = BlackPrimary)
              Text("Fastest canteens", fontSize = 11.sp, color = TextMuted)
            }
          }
        }
      }

      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .clickable { onSuggestionClick("Track my active order") },
        shape = RoundedCornerShape(14.dp),
        color = PureWhite,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderGray.copy(alpha = 0.7f)),
        shadowElevation = 1.dp,
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(CircleShape)
              .background(SoftGray),
            contentAlignment = Alignment.Center,
          ) {
            Text("📦", fontSize = 16.sp)
          }
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text("Track My Orders", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = BlackPrimary)
            Text("Check real-time preparation & pickup counter", fontSize = 11.sp, color = TextMuted)
          }
          Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(16.dp))

    // Quick suggestion chips
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.Center,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      activeSuggestions.forEach { chipText ->
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = PureWhite,
          shadowElevation = 1.dp,
          border = androidx.compose.foundation.BorderStroke(1.dp, BorderGray.copy(alpha = 0.8f)),
          modifier = Modifier
            .padding(horizontal = 3.dp)
            .clickable { onSuggestionClick(chipText) },
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            MunchMateIcon(
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
              text = chipText,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = BlackPrimary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ChatBubbleItem(
  message: ChatMessage,
  appState: CanteenAppState,
  isProcessingOrder: Boolean = false,
  onRetry: () -> Unit,
  onFeedback: (ChatMessage, String, String?) -> Unit,
  onSelectOrder: (AiTrackedOrderDto) -> Unit,
  onSelectQuantity: (String) -> Unit = {},
  onSyncAddItem: (AiRecommendedItemDto) -> Unit = {},
  onCheckoutQuantityChange: (String, String, Int, String) -> Unit = { _, _, _, _ -> },
  onFulfillmentChange: (String, String) -> Unit = { _, _ -> },
  onConfirmAndPay: (AiCheckoutSummaryDto, String, String) -> Unit = { _, _, _ -> },
  onAddMoreItems: () -> Unit = {},
) {
  val isUser = message.role == MessageRole.USER
  val timeFormatted = remember(message.timestamp) {
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(message.timestamp))
  }

  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
  ) {
    if (isUser) {
      Box(
        modifier = Modifier
          .fillMaxWidth(0.85f)
          .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp))
          .background(BlackPrimary)
          .padding(horizontal = 14.dp, vertical = 10.dp),
      ) {
        Text(
          text = message.content,
          fontSize = 14.sp,
          color = PureWhite,
          lineHeight = 20.sp,
        )
      }
    } else {
      Column(
        modifier = Modifier.fillMaxWidth(0.95f),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          MunchMateIcon(
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "MunchMate",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = DrawerAmberDark,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = timeFormatted,
            fontSize = 10.sp,
            color = TextMuted,
          )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .shadow(1.dp, RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
            .background(if (message.isError) Color(0xFFFEF2F2) else PureWhite)
            .border(
              width = 1.dp,
              color = if (message.isError) SpiceRed.copy(alpha = 0.4f) else BorderGray,
              shape = RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            )
            .padding(14.dp),
        ) {
          Column {
            Text(
              text = buildFormattedChatText(message.content),
              fontSize = 14.sp,
              color = if (message.isError) SpiceRed else TextDark,
              lineHeight = 21.sp,
            )

            // Retry action if there was an error
            if (message.isError) {
              Spacer(modifier = Modifier.height(10.dp))
              Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = DrawerAmber),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Refresh,
                  contentDescription = null,
                  tint = PureWhite,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Retry", fontSize = 12.sp, color = PureWhite, fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        if (!message.isError) {
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.padding(start = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            val isThumbsUp = message.userFeedback == "positive"
            val isThumbsDown = message.userFeedback == "negative"

            // 👍 Thumbs Up Button
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (isThumbsUp) DrawerAmber.copy(alpha = 0.15f) else PureWhite)
                .border(
                  width = 1.dp,
                  color = if (isThumbsUp) DrawerAmber else BorderGray,
                  shape = RoundedCornerShape(12.dp),
                )
                .clickable {
                  onFeedback(message, "positive", null)
                }
                .padding(horizontal = 8.dp, vertical = 5.dp),
              contentAlignment = Alignment.Center,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = if (isThumbsUp) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                  contentDescription = "Helpful answer",
                  tint = if (isThumbsUp) DrawerAmberDark else Color(0xFF6B6864),
                  modifier = Modifier.size(15.dp),
                )
                if (isThumbsUp) {
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = "Helpful",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = DrawerAmberDark,
                  )
                }
              }
            }

            // 👎 Thumbs Down Button
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (isThumbsDown) SpiceRed.copy(alpha = 0.12f) else PureWhite)
                .border(
                  width = 1.dp,
                  color = if (isThumbsDown) SpiceRed else BorderGray,
                  shape = RoundedCornerShape(12.dp),
                )
                .clickable {
                  onFeedback(message, "negative", null)
                }
                .padding(horizontal = 8.dp, vertical = 5.dp),
              contentAlignment = Alignment.Center,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = if (isThumbsDown) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                  contentDescription = "Not helpful answer",
                  tint = if (isThumbsDown) SpiceRed else Color(0xFF6B6864),
                  modifier = Modifier.size(15.dp),
                )
                if (isThumbsDown) {
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = "Reported",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = SpiceRed,
                  )
                }
              }
            }
          }
        }

        if (message.trackedOrder != null) {
          Spacer(modifier = Modifier.height(10.dp))
          AiOrderTrackingCard(
            order = message.trackedOrder,
            onOpenFullTracking = {
              val existing = appState.orders.find { it.id == message.trackedOrder.orderId }
              if (existing != null) {
                appState.openOrderTracking(existing)
              } else {
                val synthetic = OrderRecord(
                  id = message.trackedOrder.orderId,
                  tokenNumber = message.trackedOrder.tokenNumber,
                  items = emptyList(),
                  totalPrice = message.trackedOrder.totalAmount.toInt(),
                  status = when (message.trackedOrder.status.uppercase()) {
                    "CONFIRMED", "ACCEPTED" -> OrderStatus.NEW
                    "PREPARING" -> OrderStatus.PREPARING
                    "READY", "READY_FOR_PICKUP" -> OrderStatus.READY
                    "COMPLETED", "PICKED_UP", "COLLECTED" -> OrderStatus.COMPLETED
                    "CANCELLED", "REJECTED" -> OrderStatus.CANCELLED
                    else -> OrderStatus.NEW
                  },
                  orderTime = message.trackedOrder.orderDate,
                  estimatedReadyTime = message.trackedOrder.estimatedReadyTime,
                  pickupCanteenName = message.trackedOrder.canteenName,
                  pickupLocation = message.trackedOrder.pickupLocation,
                  canteenId = message.trackedOrder.canteenId,
                )
                appState.openOrderTracking(synthetic)
              }
            },
          )
        }

        if (message.selectableOrders.isNotEmpty()) {
          Spacer(modifier = Modifier.height(10.dp))
          AiSelectableOrdersCard(
            orders = message.selectableOrders,
            onSelectOrder = onSelectOrder,
          )
        }

        if (message.quantityOptions.isNotEmpty()) {
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            (message.quantityOptions + "Custom").forEach { qtyLabel ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = PureWhite,
                border = androidx.compose.foundation.BorderStroke(1.dp, DrawerAmber),
                modifier = Modifier.clickable { onSelectQuantity(qtyLabel) },
              ) {
                Text(
                  text = qtyLabel,
                  fontSize = 12.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = DrawerAmberDark,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
              }
            }
          }
        }

        if (message.checkoutSummary != null) {
          Spacer(modifier = Modifier.height(10.dp))
          AiOrderSummaryCard(
            summary = message.checkoutSummary,
            isProcessingOrder = isProcessingOrder,
            onQuantityChange = { itemId, newQty, fulfillment ->
              onCheckoutQuantityChange(message.id, itemId, newQty, fulfillment)
            },
            onFulfillmentChange = { fulfillment ->
              onFulfillmentChange(message.id, fulfillment)
            },
            onConfirmAndPay = { summary, fulfillment, paymentMethod ->
              onConfirmAndPay(summary, fulfillment, paymentMethod)
            },
            onAddMore = onAddMoreItems,
          )
        }

        if (message.recommendedItems.isNotEmpty()) {
          Spacer(modifier = Modifier.height(10.dp))
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            items(message.recommendedItems) { recItem ->
              AiFoodRecommendationCard(
                item = recItem,
                onAddToCart = {
                  val foodItem = FoodItem(
                    id = recItem.id,
                    name = recItem.name,
                    price = recItem.price.toInt(),
                    prepTime = recItem.prepTime.ifBlank { "5-7 min" },
                    prepMinutes = 7,
                    rating = recItem.rating,
                    category = FoodCategory.QUICK_ORDER,
                    imageLabel = recItem.name,
                    imageUrl = recItem.imageUrl,
                    description = "Available at ${recItem.canteenName}",
                    isAvailable = recItem.available,
                  )
                  appState.addToCart(foodItem)
                  onSyncAddItem(recItem)
                },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AiOrderTrackingCard(
  order: AiTrackedOrderDto,
  onOpenFullTracking: () -> Unit,
) {
  val stepIndex = when (order.status.uppercase().trim()) {
    "NEW", "WAITING", "PLACED", "PENDING" -> 0
    "CONFIRMED", "ACCEPTED" -> 1
    "PREPARING" -> 2
    "READY", "READY_FOR_PICKUP" -> 3
    "COMPLETED", "PICKED_UP", "COLLECTED" -> 4
    else -> 0
  }

  val stages = listOf(
    "Placed",
    "Accepted",
    "Preparing",
    "Ready",
    "Picked Up",
  )

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = PureWhite,
    border = androidx.compose.foundation.BorderStroke(1.dp, DrawerAmberLight),
    shadowElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "Order #${order.orderId}",
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
            color = BlackPrimary,
          )
          Text(
            text = "${order.canteenName} • ${order.pickupLocation}",
            fontSize = 11.5.sp,
            color = TextMuted,
          )
          if (order.itemsSummary.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = "${order.itemsSummary} • ₹${order.totalAmount.toInt()} (${order.paymentStatus})",
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Medium,
              color = TextDark,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(DrawerAmber)
            .padding(horizontal = 10.dp, vertical = 4.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "Token #${order.tokenNumber}",
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = PureWhite,
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // 5-Stage Tracking Timeline Indicator
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        stages.forEachIndexed { index, name ->
          val isCompleted = index < stepIndex
          val isCurrent = index == stepIndex
          val stepColor = when {
            isCompleted || isCurrent -> DrawerAmber
            else -> BorderGray
          }

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f),
          ) {
            Box(
              modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (isCompleted || isCurrent) DrawerAmber else PureWhite)
                .border(1.5.dp, stepColor, CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              if (isCompleted) {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = null,
                  tint = PureWhite,
                  modifier = Modifier.size(13.dp),
                )
              } else if (isCurrent) {
                Box(
                  modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(PureWhite)
                )
              }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
              text = name,
              fontSize = 9.sp,
              fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Medium,
              color = if (isCurrent) DrawerAmberDark else (if (isCompleted) TextDark else TextMuted),
              textAlign = TextAlign.Center,
              maxLines = 1,
            )
          }

          // Connecting Line between stage dots
          if (index < stages.size - 1) {
            Box(
              modifier = Modifier
                .weight(0.6f)
                .height(2.5.dp)
                .offset(y = (-8).dp)
                .background(if (index < stepIndex) DrawerAmber else BorderGray.copy(alpha = 0.5f)),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Status Note Box
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(8.dp))
          .background(
            if (order.status.uppercase() == "READY") Color(0xFFECFDF5) else WarmCream
          )
          .padding(horizontal = 10.dp, vertical = 8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = if (order.status.uppercase() == "READY") "🔔" else "⏳",
            fontSize = 13.sp,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (order.status.uppercase() == "READY") {
              "Ready for Pickup! Show token #${order.tokenNumber} at the counter."
            } else {
              "Estimated ready time: ${order.estimatedReadyTime}"
            },
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (order.status.uppercase() == "READY") Color(0xFF065F46) else TextDark,
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Button(
        onClick = onOpenFullTracking,
        colors = ButtonDefaults.buttonColors(containerColor = BlackPrimary),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 8.dp),
      ) {
        Text(
          text = "Open Full Tracking Screen",
          fontSize = 12.5.sp,
          fontWeight = FontWeight.Bold,
          color = PureWhite,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
          imageVector = Icons.Default.ChevronRight,
          contentDescription = null,
          tint = PureWhite,
          modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}

@Composable
private fun AiSelectableOrdersCard(
  orders: List<AiTrackedOrderDto>,
  onSelectOrder: (AiTrackedOrderDto) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 4.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = "Select an order to track live:",
      fontSize = 12.sp,
      fontWeight = FontWeight.Bold,
      color = TextDark,
    )

    orders.forEach { order ->
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .clickable { onSelectOrder(order) },
        shape = RoundedCornerShape(12.dp),
        color = PureWhite,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderGray),
        shadowElevation = 1.dp,
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = "Order #${order.orderId}",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.5.sp,
                color = BlackPrimary,
              )
              Spacer(modifier = Modifier.width(6.dp))
              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(6.dp))
                  .background(DrawerAmber.copy(alpha = 0.15f))
                  .padding(horizontal = 6.dp, vertical = 2.dp),
              ) {
                Text(
                  text = order.status,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  color = DrawerAmberDark,
                )
              }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
              text = "${order.canteenName} • ${order.orderDate.ifBlank { "Today" }}",
              fontSize = 11.5.sp,
              color = TextMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (order.itemsSummary.isNotBlank()) {
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = order.itemsSummary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = TextDark,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = "Track",
            tint = DrawerAmber,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun AiOrderSummaryCard(
  summary: AiCheckoutSummaryDto,
  isProcessingOrder: Boolean,
  onQuantityChange: (itemId: String, newQty: Int, fulfillmentType: String) -> Unit,
  onFulfillmentChange: (fulfillmentType: String) -> Unit,
  onConfirmAndPay: (AiCheckoutSummaryDto, String, String) -> Unit,
  onAddMore: () -> Unit,
) {
  var selectedFulfillment by remember(summary.fulfillmentType) { mutableStateOf(summary.fulfillmentType.ifBlank { "TAKEAWAY" }) }
  var selectedPaymentMethod by remember { mutableStateOf("ONLINE") }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = PureWhite,
    border = androidx.compose.foundation.BorderStroke(1.dp, DrawerAmberLight),
    shadowElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "Order Summary",
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
            color = BlackPrimary,
          )
          Text(
            text = summary.canteenName,
            fontSize = 12.sp,
            color = TextMuted,
          )
        }
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(WarmCream)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
          Text(
            text = summary.pickupTime.ifBlank { "ASAP" },
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = DrawerAmberDark,
          )
        }
      }

      HorizontalDivider(color = BorderGray.copy(alpha = 0.5f))

      summary.items.forEach { item ->
        val itemId = item.itemId.ifBlank { item.id }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(WarmCream),
              contentAlignment = Alignment.Center,
            ) {
              if (item.imageUrl.isNotBlank()) {
                AsyncImage(
                  model = item.imageUrl,
                  contentDescription = item.name,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize(),
                )
              } else {
                Icon(
                  imageVector = Icons.Default.Fastfood,
                  contentDescription = null,
                  tint = DrawerAmber,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text(
                text = item.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = BlackPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "₹${item.price.toInt()} each",
                fontSize = 11.sp,
                color = TextMuted,
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Box(
              modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(SoftGray)
                .clickable(enabled = !isProcessingOrder) {
                  onQuantityChange(itemId, item.quantity - 1, selectedFulfillment)
                },
              contentAlignment = Alignment.Center,
            ) {
              Text("-", fontWeight = FontWeight.Bold, color = BlackPrimary, fontSize = 14.sp)
            }
            Text(
              text = "${item.quantity}",
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
              color = BlackPrimary,
            )
            Box(
              modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(DrawerAmberLight)
                .clickable(enabled = !isProcessingOrder) {
                  onQuantityChange(itemId, item.quantity + 1, selectedFulfillment)
                },
              contentAlignment = Alignment.Center,
            ) {
              Text("+", fontWeight = FontWeight.Bold, color = DrawerAmberDark, fontSize = 14.sp)
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = "₹${item.subtotal.toInt()}",
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
              color = BlackPrimary,
            )
          }
        }
      }

      HorizontalDivider(color = BorderGray.copy(alpha = 0.5f))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf("TAKEAWAY" to "Takeaway", "DINE_IN" to "Dine-In").forEach { (code, label) ->
          val active = selectedFulfillment == code
          Surface(
            modifier = Modifier
              .weight(1f)
              .clickable(enabled = !isProcessingOrder) {
                selectedFulfillment = code
                onFulfillmentChange(code)
              },
            shape = RoundedCornerShape(10.dp),
            color = if (active) DrawerAmber.copy(alpha = 0.15f) else SoftGray,
            border = androidx.compose.foundation.BorderStroke(1.dp, if (active) DrawerAmber else BorderGray),
          ) {
            Text(
              text = label,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = if (active) DrawerAmberDark else TextDark,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(vertical = 7.dp),
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Items Subtotal", fontSize = 12.sp, color = TextMuted)
          Text("₹${summary.itemsSubtotal.toInt()}", fontSize = 12.sp, color = TextDark)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Packaging Charge", fontSize = 12.sp, color = TextMuted)
          Text("₹${summary.packagingCharge.toInt()}", fontSize = 12.sp, color = TextDark)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("GST (5%)", fontSize = 12.sp, color = TextMuted)
          Text("₹${summary.taxAmount.toInt()}", fontSize = 12.sp, color = TextDark)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Total Payable", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = BlackPrimary)
          Text("₹${summary.totalAmount.toInt()}", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = DrawerAmberDark)
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf("ONLINE" to "Razorpay Online", "PAY_AT_PICKUP" to "Pay at Pickup").forEach { (code, label) ->
          val active = selectedPaymentMethod == code
          Surface(
            modifier = Modifier
              .weight(1f)
              .clickable(enabled = !isProcessingOrder) { selectedPaymentMethod = code },
            shape = RoundedCornerShape(10.dp),
            color = if (active) BlackPrimary else PureWhite,
            border = androidx.compose.foundation.BorderStroke(1.dp, if (active) BlackPrimary else BorderGray),
          ) {
            Text(
              text = label,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
              color = if (active) PureWhite else TextDark,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(vertical = 7.dp),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onAddMore,
          enabled = !isProcessingOrder,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.weight(0.4f),
        ) {
          Text("Edit", fontSize = 12.sp, color = BlackPrimary, fontWeight = FontWeight.Bold)
        }

        Button(
          onClick = { onConfirmAndPay(summary, selectedFulfillment, selectedPaymentMethod) },
          enabled = !isProcessingOrder,
          colors = ButtonDefaults.buttonColors(containerColor = DrawerAmber),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.weight(0.6f),
        ) {
          if (isProcessingOrder) {
            CircularProgressIndicator(
              color = PureWhite,
              strokeWidth = 2.dp,
              modifier = Modifier.size(16.dp),
            )
          } else {
            Text(
              text = if (selectedPaymentMethod == "ONLINE") "Pay ₹${summary.totalAmount.toInt()}" else "Confirm Order",
              fontSize = 12.5.sp,
              fontWeight = FontWeight.Bold,
              color = PureWhite,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AiFoodRecommendationCard(
  item: AiRecommendedItemDto,
  onAddToCart: () -> Unit,
) {
  Box(
    modifier = Modifier
      .width(180.dp)
      .shadow(2.dp, RoundedCornerShape(14.dp))
      .clip(RoundedCornerShape(14.dp))
      .background(PureWhite)
      .border(1.dp, BorderGray, RoundedCornerShape(14.dp))
      .padding(10.dp),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(90.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(WarmCream),
        contentAlignment = Alignment.Center,
      ) {
        if (item.imageUrl.isNotBlank()) {
          AsyncImage(
            model = item.imageUrl,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(
            imageVector = Icons.Default.Fastfood,
            contentDescription = null,
            tint = DrawerAmber,
            modifier = Modifier.size(36.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = item.name,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        color = BlackPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      Text(
        text = item.canteenName,
        fontSize = 11.sp,
        color = TextMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      Spacer(modifier = Modifier.height(6.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "₹${item.price.toInt()}",
          fontSize = 14.sp,
          fontWeight = FontWeight.ExtraBold,
          color = DrawerAmberDark,
        )

        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(DrawerAmber)
            .clickable { onAddToCart() }
            .padding(horizontal = 8.dp, vertical = 4.dp),
          contentAlignment = Alignment.Center,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.ShoppingCart,
              contentDescription = null,
              tint = PureWhite,
              modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = "Add",
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = PureWhite,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun MunchMateThinkingBubble() {
  val infiniteTransition = rememberInfiniteTransition(label = "munchmate_pulse")
  val alpha by infiniteTransition.animateFloat(
    initialValue = 0.3f,
    targetValue = 1.0f,
    animationSpec = infiniteRepeatable(
      animation = tween(600, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "dotAlpha",
  )

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.padding(start = 4.dp),
  ) {
    MunchMateIcon(
      modifier = Modifier.size(18.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Box(
      modifier = Modifier
        .clip(RoundedCornerShape(12.dp))
        .background(PureWhite)
        .border(1.dp, BorderGray, RoundedCornerShape(12.dp))
        .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "MunchMate is typing",
          fontSize = 12.sp,
          color = TextMuted,
          fontWeight = FontWeight.Medium,
        )
        listOf(0f, 0.35f, 0.7f).forEach { phase ->
          Box(
            modifier = Modifier
              .size(5.dp)
              .clip(CircleShape)
              .background(DrawerAmber.copy(alpha = ((alpha + phase).coerceIn(0.25f, 1f)))),
          )
        }
      }
    }
  }
}

@Composable
private fun MunchMateChatInputBar(
  inputText: String,
  onTextChanged: (String) -> Unit,
  onSend: () -> Unit,
  isLoading: Boolean,
  onRequestExpand: () -> Unit = {},
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    color = WarmCream,
    tonalElevation = 2.dp,
  ) {
    Column {
      HorizontalDivider(
        thickness = 1.dp,
        color = BorderGray.copy(alpha = 0.5f),
      )

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = inputText,
          onValueChange = onTextChanged,
          placeholder = {
            Text(
              text = "Ask about food, canteens or track orders...",
              fontSize = 13.5.sp,
              color = TextMuted,
            )
          },
          textStyle = androidx.compose.ui.text.TextStyle(
            color = TextDark,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Normal,
          ),
          modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .onFocusChanged {
              if (it.isFocused) {
                onRequestExpand()
              }
            },
          shape = RoundedCornerShape(24.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextDark,
            unfocusedTextColor = TextDark,
            focusedContainerColor = PureWhite,
            unfocusedContainerColor = PureWhite,
            focusedBorderColor = DrawerAmber,
            unfocusedBorderColor = BorderGray,
            cursorColor = DrawerAmber,
          ),
          maxLines = 3,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
          keyboardActions = KeyboardActions(onSend = {
            if (inputText.isNotBlank() && !isLoading) {
              onSend()
            }
          }),
        )

        Spacer(modifier = Modifier.width(8.dp))

        Box(
          modifier = Modifier
            .size(46.dp)
            .shadow(
              elevation = if (inputText.isNotBlank() && !isLoading) 3.dp else 0.dp,
              shape = CircleShape,
              spotColor = DrawerAmber.copy(alpha = 0.5f),
            )
            .clip(CircleShape)
            .background(
              if (inputText.isNotBlank() && !isLoading) DrawerAmber else SoftGray
            )
            .clickable(enabled = inputText.isNotBlank() && !isLoading) {
              onSend()
            },
          contentAlignment = Alignment.Center,
        ) {
          if (isLoading) {
            CircularProgressIndicator(
              color = PureWhite,
              strokeWidth = 2.dp,
              modifier = Modifier.size(20.dp),
            )
          } else {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Send,
              contentDescription = "Send",
              tint = if (inputText.isNotBlank()) PureWhite else TextMuted,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

private fun buildFormattedChatText(raw: String): AnnotatedString {
  return buildAnnotatedString {
    val parts = raw.split("**")
    parts.forEachIndexed { index, segment ->
      if (index % 2 == 1) {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
          append(segment)
        }
      } else {
        append(segment)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MunchMateMemoryDialog(
  memoryState: com.kadalisantosh.quickbite.data.api.AiMemoryResponseDto?,
  onDismiss: () -> Unit,
  onRemoveNote: (String) -> Unit,
  onClearPreferences: () -> Unit,
  onClearConversation: () -> Unit,
) {
  val prefs = memoryState?.preferences
  val ordering = memoryState?.orderingContext

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = PureWhite,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Default.Psychology,
          contentDescription = null,
          tint = DrawerAmberDark,
          modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "MunchMate Memory",
          fontWeight = FontWeight.Bold,
          fontSize = 17.sp,
          color = BlackPrimary,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "MunchMate personalizes suggestions using your saved preferences and real order history.",
          fontSize = 12.sp,
          color = TextMuted,
        )

        if (ordering != null && ordering.totalOrdersPlaced > 0) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = WarmCream,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text("Ordering Profile", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = BlackPrimary)
              Text("Total Orders: ${ordering.totalOrdersPlaced}", fontSize = 12.sp, color = TextDark)
              ordering.preferredCanteen?.let {
                Text("Usual Canteen: ${it.canteenName}", fontSize = 12.sp, color = TextDark)
              }
              if (ordering.frequentlyOrderedItems.isNotEmpty()) {
                Text(
                  "Favorites: ${ordering.frequentlyOrderedItems.take(3).joinToString { it.name }}",
                  fontSize = 12.sp,
                  color = TextDark,
                )
              }
            }
          }
        }

        val hasPrefs = prefs != null && (
          prefs.dietary != "unknown" ||
            prefs.spiceLevel != "unknown" ||
            prefs.explicitNotes.isNotEmpty() ||
            prefs.dislikedItems.isNotEmpty()
          )

        Text("Remembered Preferences", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = BlackPrimary)
        if (!hasPrefs) {
          Text(
            text = "No saved food preferences yet. Tell MunchMate things like \"I don't like spicy food\" or \"I'm vegetarian\"!",
            fontSize = 12.sp,
            color = TextMuted,
          )
        } else {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (prefs?.dietary != null && prefs.dietary != "unknown") {
              Surface(shape = RoundedCornerShape(12.dp), color = DrawerAmberLight) {
                Text("Diet: ${prefs.dietary}", fontSize = 11.sp, color = BlackPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
              }
            }
            if (prefs?.spiceLevel != null && prefs.spiceLevel != "unknown") {
              Surface(shape = RoundedCornerShape(12.dp), color = DrawerAmberLight) {
                Text("Spice: ${prefs.spiceLevel}", fontSize = 11.sp, color = BlackPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
              }
            }
            prefs?.explicitNotes?.forEach { note ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = SoftGray,
                modifier = Modifier.clickable { onRemoveNote(note) },
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                  Text(note, fontSize = 11.sp, color = TextDark)
                  Spacer(modifier = Modifier.width(4.dp))
                  Icon(Icons.Default.Close, contentDescription = "Remove", tint = TextMuted, modifier = Modifier.size(12.dp))
                }
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onClearConversation,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
          ) {
            Text("Clear Chat", fontSize = 11.5.sp, color = BlackPrimary)
          }
          OutlinedButton(
            onClick = onClearPreferences,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
          ) {
            Text("Reset Prefs", fontSize = 11.5.sp, color = SpiceRed)
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Done", color = DrawerAmberDark, fontWeight = FontWeight.Bold)
      }
    },
  )
}
