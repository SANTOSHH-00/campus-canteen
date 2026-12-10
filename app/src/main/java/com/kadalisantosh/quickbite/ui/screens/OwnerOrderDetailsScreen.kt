// Owner Order Details: Kitchen management screen for inspecting student orders and updating preparation status
package com.kadalisantosh.quickbite.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.kadalisantosh.quickbite.data.api.toDocument
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kadalisantosh.quickbite.ui.theme.WarmCream
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kadalisantosh.quickbite.data.firebase.OrderDocument
import com.kadalisantosh.quickbite.ui.components.FoodImagePlaceholder
import com.kadalisantosh.quickbite.ui.theme.BlackPrimary
import com.kadalisantosh.quickbite.ui.theme.PureWhite
import com.kadalisantosh.quickbite.ui.theme.TextDark
import com.kadalisantosh.quickbite.ui.theme.TextMuted
import com.kadalisantosh.quickbite.ui.viewmodel.OwnerDashboardViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

import com.kadalisantosh.quickbite.ui.theme.DrawerAmber
import com.kadalisantosh.quickbite.ui.theme.DrawerAmberLight
import com.kadalisantosh.quickbite.ui.theme.BorderGray
import com.kadalisantosh.quickbite.ui.theme.RatingStarYellow
import com.kadalisantosh.quickbite.data.api.MongoRepository
import com.kadalisantosh.quickbite.data.api.MongoReviewDto

private val OrangeAccent = DrawerAmber
private val GreenReady = Color(0xFF16A34A)
private val BadgePreparingBg = DrawerAmberLight
private val BadgeReadyBg = Color(0xFFF0FDF4)
private val BadgePickedUpBg = Color(0xFFF3F4F6)
private val CardBorderColor = BorderGray
private val DividerColor = BorderGray.copy(alpha = 0.5f)
private val PageBackground = WarmCream

@Composable
fun OwnerOrderDetailsScreen(
  orderId: String,
  onBack: () -> Unit,
  dashboardViewModel: OwnerDashboardViewModel = viewModel(),
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val allOrders by dashboardViewModel.orders.collectAsState()
  var fetchedOrder by remember { mutableStateOf<OrderDocument?>(null) }
  var isFetching by remember { mutableStateOf(false) }

  val order = remember(allOrders, fetchedOrder, orderId) {
    allOrders.find { it.orderId == orderId }
      ?: fetchedOrder
      ?: com.kadalisantosh.quickbite.data.api.MongoRepository.getCachedOrder(orderId)
  }

  DisposableEffect(orderId) {
    com.kadalisantosh.quickbite.data.api.WebSocketManager.subscribe("order:$orderId")
    onDispose {
      com.kadalisantosh.quickbite.data.api.WebSocketManager.unsubscribe("order:$orderId")
    }
  }

  LaunchedEffect(orderId) {
    com.kadalisantosh.quickbite.data.api.WebSocketManager.observeOrder(orderId).collect { updatedDto ->
      fetchedOrder = updatedDto.toDocument()
    }
  }

  LaunchedEffect(orderId) {
    dashboardViewModel.observeOrder(orderId).collect { remoteOrder ->
      if (remoteOrder != null) {
        fetchedOrder = remoteOrder
      }
    }
  }

  if (order == null) {
    Box(
      modifier = modifier
        .fillMaxSize()
        .background(PageBackground)
        .statusBarsPadding()
        .navigationBarsPadding(),
      contentAlignment = Alignment.Center,
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.material3.CircularProgressIndicator(color = OrangeAccent)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = if (isFetching) "Loading order details..." else "Order not found",
          color = TextMuted,
          fontSize = 14.sp,
          fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(
          onClick = onBack,
          colors = ButtonDefaults.buttonColors(containerColor = BlackPrimary),
          shape = RoundedCornerShape(12.dp),
        ) {
          Text("Go Back", color = PureWhite)
        }
      }
    }
    return
  }

  var showRejectDialog by remember { mutableStateOf(false) }
  var rejectionReasonOption by remember { mutableStateOf("Items temporarily out of stock") }
  var customRejectionReason by remember { mutableStateOf("") }

  var orderReview by remember(order.orderId) {
    mutableStateOf<MongoReviewDto?>(
      if (order.reviewRating > 0) {
        MongoReviewDto(
          rating = order.reviewRating,
          comment = order.reviewComment,
          userName = order.reviewUserName.ifBlank { order.studentName },
        )
      } else null
    )
  }

  LaunchedEffect(order.orderId) {
    MongoRepository.getOrderReview(order.orderId).onSuccess { res ->
      if (res.hasReviewed && res.review != null) {
        orderReview = res.review
      }
    }
  }

  val normStatus = order.status.uppercase().trim()
  val isPending = normStatus in listOf("PENDING", "NEW", "WAITING")
  val isAccepted = normStatus in listOf("ACCEPTED", "CONFIRMED")
  val isPreparing = normStatus == "PREPARING"
  val isReady = normStatus == "READY"
  val isPickedUp = normStatus in listOf("COMPLETED", "DELIVERED", "PICKED_UP")
  val isRejected = normStatus == "REJECTED"

  val statusLabel = when {
    isPickedUp -> "Picked Up"
    isReady -> "Ready"
    isPreparing -> "Preparing"
    isAccepted -> "Accepted"
    isRejected -> "Rejected"
    else -> "Incoming"
  }

  val statusTextColor = when {
    isPickedUp -> Color(0xFF6B7280)
    isReady -> GreenReady
    isPreparing || isAccepted -> OrangeAccent
    isRejected -> Color(0xFFDC2626)
    else -> Color(0xFFD97706)
  }

  val statusBgColor = when {
    isPickedUp -> BadgePickedUpBg
    isReady -> BadgeReadyBg
    isPreparing || isAccepted -> BadgePreparingBg
    isRejected -> Color(0xFFFEE2E2)
    else -> Color(0xFFFEF3C7)
  }

  val timeFormatter = remember {
    SimpleDateFormat("h:mm a", Locale.getDefault()).apply {
      timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    }
  }
  val dateFormatter = remember {
    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).apply {
      timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    }
  }
  val exactPlacedEpoch = remember(order.orderPlacedAt, order.createdAt, order.orderId) {
    order.getExactPlacedEpoch()
  }
  val orderTime = remember(exactPlacedEpoch) {
    if (exactPlacedEpoch > 0) timeFormatter.format(Date(exactPlacedEpoch)) else "-"
  }
  val orderDate = remember(exactPlacedEpoch) {
    if (exactPlacedEpoch > 0) dateFormatter.format(Date(exactPlacedEpoch)) else ""
  }
  val preparingTime = remember(order.preparingAt, order.updatedAt, isPreparing, isReady, isPickedUp) {
    when {
      order.preparingAt > 0 -> timeFormatter.format(Date(order.preparingAt))
      isPreparing || isReady || isPickedUp -> {
        if (order.updatedAt > 0) timeFormatter.format(Date(order.updatedAt)) else orderTime
      }
      else -> "-"
    }
  }
  val readyTime = remember(order.readyAt, order.updatedAt, isReady, isPickedUp) {
    when {
      order.readyAt > 0 -> timeFormatter.format(Date(order.readyAt))
      isReady || isPickedUp -> {
        if (order.updatedAt > 0 && !isPreparing) timeFormatter.format(Date(order.updatedAt)) else "-"
      }
      else -> "-"
    }
  }
  val completedTime = remember(order.completedAt, order.updatedAt, isPickedUp) {
    when {
      order.completedAt > 0 -> timeFormatter.format(Date(order.completedAt))
      isPickedUp -> {
        if (order.updatedAt > 0) timeFormatter.format(Date(order.updatedAt)) else "-"
      }
      else -> "-"
    }
  }

  // Phone calling & copying action
  val effectivePhone = order.studentPhone
  val onCallStudent = {
    if (effectivePhone.isNotBlank()) {
      try {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Student Phone", effectivePhone)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, "Copied $effectivePhone to clipboard", Toast.LENGTH_SHORT).show()

        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
          data = Uri.parse("tel:$effectivePhone")
        }
        context.startActivity(dialIntent)
      } catch (e: Exception) {
        Toast.makeText(context, "Could not open dialer: ${e.message}", Toast.LENGTH_SHORT).show()
      }
    } else {
      Toast.makeText(context, "No phone number available", Toast.LENGTH_SHORT).show()
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(PageBackground)
      .statusBarsPadding()
      .navigationBarsPadding()
      .testTag("owner_order_details_screen"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(bottom = 120.dp) // Space for bottom action buttons
        .verticalScroll(rememberScrollState()),
    ) {

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(PureWhite)
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.testTag("order_details_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = TextDark,
            modifier = Modifier.size(24.dp),
          )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
          text = "Order Details (Owner)",
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold,
          color = TextDark,
        )
      }

      Spacer(modifier = Modifier.height(14.dp))

      Card(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = androidx.compose.foundation.BorderStroke(0.8.dp, CardBorderColor),
      ) {
        Column(modifier = Modifier.padding(18.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val tokenDisplay = if (order.tokenNumber.startsWith("#")) order.tokenNumber else "#Q${order.tokenNumber.ifBlank { "1042" }}"
            Text(
              text = tokenDisplay,
              fontSize = 22.sp,
              fontWeight = FontWeight.ExtraBold,
              color = TextDark,
            )

            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(statusBgColor)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
              Text(
                text = statusLabel,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = statusTextColor,
              )
            }
          }

          Spacer(modifier = Modifier.height(4.dp))

          Text(
            text = "$orderTime • $orderDate",
            fontSize = 13.sp,
            color = TextMuted,
          )

          Spacer(modifier = Modifier.height(12.dp))

          // Fulfilment banner: Dine-in vs Takeaway with packaging indicator
          val isDineIn = order.fulfillmentType.equals("DINE_IN", ignoreCase = true)
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(
              containerColor = if (isDineIn) Color(0xFFF0FDF4) else Color(0xFFFFFBEB)
            ),
            border = androidx.compose.foundation.BorderStroke(
              1.dp,
              if (isDineIn) Color(0xFF86EFAC) else Color(0xFFFDE68A)
            ),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = if (isDineIn) Icons.Outlined.Restaurant else Icons.Outlined.ShoppingBag,
                  contentDescription = null,
                  tint = if (isDineIn) Color(0xFF16A34A) else Color(0xFFD97706),
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text(
                    text = if (isDineIn) "Dine-in Order" else "Takeaway Order",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDineIn) Color(0xFF166534) else Color(0xFF92400E),
                  )
                  Text(
                    text = if (isDineIn) "Serve on tray/plates · No packaging required" else "Pack securely in takeaway containers",
                    fontSize = 12.sp,
                    color = if (isDineIn) Color(0xFF15803D) else Color(0xFFB45309),
                  )
                }
              }

              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .background(if (isDineIn) Color(0xFFDCFCE7) else Color(0xFFFEF3C7))
                  .padding(horizontal = 8.dp, vertical = 4.dp),
              ) {
                Text(
                  text = if (isDineIn) "₹0 PACK" else "+₹${if (order.packagingCharge > 0) order.packagingCharge else 10} PACK",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = if (isDineIn) Color(0xFF16A34A) else Color(0xFFB45309),
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          val customerPickupDisplay = order.customerPickupTime.ifBlank {
            order.pickupPreference.ifBlank { "ASAP" }
          }
          val isScheduledPickup = order.isScheduled || (!customerPickupDisplay.contains("ASAP", ignoreCase = true) && customerPickupDisplay.isNotBlank())
          val estimatedCompletionDisplay = order.estimatedCompletionTime.ifBlank {
            order.estimatedReadyTime.ifBlank { "In queue" }
          }

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(Color(0xFFF9FAFB))
              .border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(12.dp))
              .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text(
                text = if (isScheduledPickup) "Requested Pickup Time (Scheduled)" else "Customer Pickup Time",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (isScheduledPickup) Color(0xFFEA580C) else TextMuted,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = customerPickupDisplay,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (isScheduledPickup) Color(0xFFEA580C) else TextDark,
              )
            }

            Box(
              modifier = Modifier
                .width(1.dp)
                .height(26.dp)
                .background(Color(0xFFE5E7EB))
            )

            Column(horizontalAlignment = Alignment.End) {
              Text(
                text = "Estimated Completion",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = TextMuted,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = estimatedCompletionDisplay,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = OrangeAccent,
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))
          HorizontalDivider(thickness = 0.8.dp, color = DividerColor)
          Spacer(modifier = Modifier.height(14.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Color(0xFFFFF7ED)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = OrangeAccent,
                modifier = Modifier.size(24.dp),
              )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = order.studentName.ifBlank { "Rahul Sharma" },
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = effectivePhone,
                fontSize = 13.sp,
                color = TextMuted,
              )
              if (order.studentId.isNotBlank() || order.studentCourse.isNotBlank()) {
                val details = listOf(
                  if (order.studentId.isNotBlank()) "ID: ${order.studentId}" else "",
                  order.studentCourse.ifBlank { "" },
                ).filter { it.isNotBlank() }.joinToString(" • ")

                Text(
                  text = details,
                  fontSize = 11.5.sp,
                  color = Color(0xFF6B7280),
                )
              }
            }

            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color(0xFFFFF7ED))
                .clickable { onCallStudent() }
                .testTag("call_student_button"),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.Phone,
                contentDescription = "Call Student",
                tint = OrangeAccent,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      // Customer Feedback & Review Card (Reflecting student review on the owner side)
      Spacer(modifier = Modifier.height(14.dp))

      Card(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .testTag("owner_order_review_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = androidx.compose.foundation.BorderStroke(0.8.dp, CardBorderColor),
      ) {
        Column(modifier = Modifier.padding(18.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Box(
                modifier = Modifier
                  .size(32.dp)
                  .clip(CircleShape)
                  .background(DrawerAmberLight),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.Star,
                  contentDescription = null,
                  tint = DrawerAmber,
                  modifier = Modifier.size(18.dp),
                )
              }
              Spacer(Modifier.width(10.dp))
              Text(
                text = "Customer Review & Rating",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TextDark,
              )
            }

            val currentRating = orderReview?.rating ?: order.reviewRating
            if (currentRating > 0) {
              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .background(Color(0xFFFEF3C7))
                  .padding(horizontal = 8.dp, vertical = 4.dp),
              ) {
                Text(
                  text = "${currentRating.toInt()} ★",
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  color = DrawerAmber,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          val currentRating = orderReview?.rating ?: order.reviewRating
          val currentComment = orderReview?.comment?.ifBlank { null } ?: order.reviewComment.ifBlank { null }
          val currentReviewer = orderReview?.userName?.ifBlank { null } ?: order.reviewUserName.ifBlank { null } ?: order.studentName

          if (currentRating > 0) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFF9FAFB))
                .border(1.dp, Color(0xFFF3F4F6), RoundedCornerShape(12.dp))
                .padding(14.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                repeat(5) { idx ->
                  val starNum = idx + 1
                  Icon(
                    imageVector = if (starNum <= currentRating) Icons.Filled.Star else Icons.Outlined.Star,
                    contentDescription = null,
                    tint = if (starNum <= currentRating) RatingStarYellow else Color(0xFFD1D5DB),
                    modifier = Modifier.size(18.dp),
                  )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                  text = "$currentRating / 5.0",
                  fontSize = 13.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = TextDark,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                  text = "by $currentReviewer",
                  fontSize = 12.5.sp,
                  color = TextMuted,
                )
              }

              if (!currentComment.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = "\"$currentComment\"",
                  fontSize = 13.sp,
                  color = Color(0xFF374151),
                  lineHeight = 18.sp,
                )
              }
            }
          } else {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "No review submitted by the customer yet.",
                fontSize = 13.sp,
                color = TextMuted,
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      Card(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = androidx.compose.foundation.BorderStroke(0.8.dp, CardBorderColor),
      ) {
        Column(modifier = Modifier.padding(18.dp)) {
          Text(
            text = "Order Items",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = TextDark,
          )

          Spacer(modifier = Modifier.height(12.dp))

          val displayItems = order.items

          displayItems.forEach { item ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              FoodImagePlaceholder(
                itemName = item.name,
                imageUrl = item.imageUrl,
                compact = true,
                modifier = Modifier
                  .size(46.dp)
                  .clip(RoundedCornerShape(10.dp)),
              )
              Spacer(modifier = Modifier.width(12.dp))
              Text(
                text = item.name,
                fontSize = 14.sp,
                color = Color(0xFF374151),
                modifier = Modifier.weight(1f),
              )
              Text(
                text = "₹${item.price}",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF374151),
                modifier = Modifier.padding(end = 16.dp),
              )
              Text(
                text = "x${item.quantity}",
                fontSize = 13.sp,
                color = TextMuted,
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          HorizontalDivider(thickness = 0.8.dp, color = DividerColor)
          Spacer(modifier = Modifier.height(10.dp))

          val isDineIn = order.fulfillmentType.equals("DINE_IN", ignoreCase = true)
          val subtotalCalculated = if (order.itemsSubtotal > 0) order.itemsSubtotal else displayItems.sumOf { it.price * it.quantity }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Items Subtotal", fontSize = 13.5.sp, color = TextMuted)
            Text("₹$subtotalCalculated", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = TextDark)
          }

          Spacer(modifier = Modifier.height(5.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(if (isDineIn) "Packaging (Dine-in)" else "Packaging (Takeaway)", fontSize = 13.5.sp, color = TextMuted)
            Text(
              text = if (isDineIn || order.packagingCharge == 0) "FREE (₹0)" else "₹${order.packagingCharge}",
              fontSize = 13.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = if (isDineIn || order.packagingCharge == 0) Color(0xFF16A34A) else TextDark,
            )
          }

          if (order.taxAmount > 0) {
            Spacer(modifier = Modifier.height(5.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Taxes (GST 5%)", fontSize = 13.5.sp, color = TextMuted)
              Text("₹${order.taxAmount}", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = TextDark)
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          HorizontalDivider(thickness = 0.8.dp, color = DividerColor)
          Spacer(modifier = Modifier.height(8.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Total Amount",
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold,
              color = TextDark,
            )
            Text(
              text = "₹${if (order.totalAmount > 0) order.totalAmount else 90}",
              fontSize = 20.sp,
              fontWeight = FontWeight.ExtraBold,
              color = TextDark,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      Card(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = androidx.compose.foundation.BorderStroke(0.8.dp, CardBorderColor),
      ) {
        Column(modifier = Modifier.padding(18.dp)) {
          Text(
            text = "Order Status",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = TextDark,
          )

          Spacer(modifier = Modifier.height(16.dp))

          StatusTimelineStep(
            title = "Order Received",
            subtitle = null,
            time = orderTime,
            isCompleted = true,
            isActive = false,
            showConnectingLine = true,
          )

          StatusTimelineStep(
            title = "Preparing",
            subtitle = "Kitchen started",
            time = if (isPreparing || isReady || isPickedUp) preparingTime else "-",
            isCompleted = isPreparing || isReady || isPickedUp,
            isActive = isPreparing,
            showConnectingLine = true,
          )

          val counterAssigned = if (order.pickupCounter.isNotBlank()) order.pickupCounter else "Counter 1"
          StatusTimelineStep(
            title = "Ready for Pickup",
            subtitle = if (isReady || isPickedUp) "$counterAssigned assigned" else null,
            time = if (isReady || isPickedUp) readyTime else "-",
            isCompleted = isReady || isPickedUp,
            isActive = isReady,
            showConnectingLine = true,
          )

          StatusTimelineStep(
            title = "Picked Up",
            subtitle = if (isPickedUp) "Handed over to student" else null,
            time = if (isPickedUp) completedTime else "-",
            isCompleted = isPickedUp,
            isActive = isPickedUp,
            showConnectingLine = false,
          )
        }
      }

      Spacer(modifier = Modifier.height(20.dp))
    }

    // Reject confirmation dialog
    if (showRejectDialog) {
      AlertDialog(
        onDismissRequest = { showRejectDialog = false },
        title = {
          Text(
            text = "Reject Order #${order.tokenNumber}?",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFDC2626),
          )
        },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = "Please select or enter the reason for rejecting this student's order. A full refund will be automatically scheduled.",
              fontSize = 12.5.sp,
              color = TextDark,
            )

            val reasonOptions = listOf(
              "Items temporarily out of stock",
              "Kitchen overloaded / peak rush",
              "Canteen closing soon",
              "Unable to fulfill custom request",
              "Other reason",
            )

            reasonOptions.forEach { option ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .clickable { rejectionReasonOption = option }
                  .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                RadioButton(
                  selected = rejectionReasonOption == option,
                  onClick = { rejectionReasonOption = option },
                  colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFDC2626)),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = option,
                  fontSize = 13.sp,
                  fontWeight = if (rejectionReasonOption == option) FontWeight.SemiBold else FontWeight.Normal,
                  color = TextDark,
                )
              }
            }

            if (rejectionReasonOption == "Other reason") {
              OutlinedTextField(
                value = customRejectionReason,
                onValueChange = { customRejectionReason = it },
                placeholder = { Text("Enter specific rejection reason...", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        },
        confirmButton = {
          Button(
            onClick = {
              val finalReason = if (rejectionReasonOption == "Other reason") {
                customRejectionReason.ifBlank { "Canteen unable to accept order" }
              } else {
                rejectionReasonOption
              }
              val targetId = order.orderId.ifBlank { orderId }
              dashboardViewModel.rejectOrder(targetId, finalReason)
              showRejectDialog = false
              Toast.makeText(context, "Order #${order.tokenNumber} rejected. Refund scheduled.", Toast.LENGTH_SHORT).show()
              onBack()
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = RoundedCornerShape(10.dp),
          ) {
            Text("Confirm Rejection", color = PureWhite, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { showRejectDialog = false }) {
            Text("Keep Order", color = TextMuted)
          }
        },
        shape = RoundedCornerShape(20.dp),
        containerColor = PureWhite,
      )
    }

    Box(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .background(PureWhite)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
      when {
        isPending -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = {
                val targetId = order.orderId.ifBlank { orderId }
                dashboardViewModel.acceptOrder(targetId)
                Toast.makeText(context, "Order #${order.tokenNumber} accepted!", Toast.LENGTH_SHORT).show()
              },
              modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("owner_accept_button"),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
            ) {
              Text("Accept Order", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PureWhite)
            }

            Button(
              onClick = { showRejectDialog = true },
              modifier = Modifier
                .height(50.dp)
                .testTag("owner_reject_button"),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFEE2E2)),
              border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFDC2626)),
            ) {
              Text("Reject", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
            }
          }
        }
        isAccepted -> {
          Button(
            onClick = {
              val targetId = order.orderId.ifBlank { orderId }
              dashboardViewModel.updateOrderStatus(targetId, "PREPARING")
              Toast.makeText(context, "Order #${order.tokenNumber} moved to Preparing", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("owner_next_button"),
            shape = RoundedCornerShape(25.dp),
            colors = ButtonDefaults.buttonColors(containerColor = OrangeAccent),
          ) {
            Text(
              text = "Next: Start Preparing ➔",
              fontSize = 15.5.sp,
              fontWeight = FontWeight.Bold,
              color = PureWhite,
            )
          }
        }
        isPreparing -> {
          Button(
            onClick = {
              val targetId = order.orderId.ifBlank { orderId }
              dashboardViewModel.updateOrderStatus(targetId, "READY")
              Toast.makeText(context, "Order #${order.tokenNumber} marked Ready for Pickup", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("owner_next_button"),
            shape = RoundedCornerShape(25.dp),
            colors = ButtonDefaults.buttonColors(containerColor = OrangeAccent),
          ) {
            Text(
              text = "Next: Ready for Pickup ➔",
              fontSize = 15.5.sp,
              fontWeight = FontWeight.Bold,
              color = PureWhite,
            )
          }
        }
        isReady -> {
          Button(
            onClick = {
              val targetId = order.orderId.ifBlank { orderId }
              dashboardViewModel.updateOrderStatus(targetId, "COMPLETED")
              Toast.makeText(context, "Order #${order.tokenNumber} Handled & Picked Up", Toast.LENGTH_SHORT).show()
              onBack() // Exits to live orders screen
            },
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("owner_picked_up_button"),
            shape = RoundedCornerShape(25.dp),
            colors = ButtonDefaults.buttonColors(containerColor = GreenReady),
          ) {
            Text(
              text = "Handover & Complete Pickup ➔",
              fontSize = 15.5.sp,
              fontWeight = FontWeight.Bold,
              color = PureWhite,
            )
          }
        }
        isRejected -> {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .clip(RoundedCornerShape(24.dp))
              .background(Color(0xFFFEE2E2)),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "Order Rejected",
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
              color = Color(0xFFDC2626),
            )
          }
        }
        else -> {
          OutlinedButton(
            onClick = onBack,
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp),
            shape = RoundedCornerShape(24.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF9CA3AF)),
          ) {
            Text(
              text = "Order Completed • Back to Orders",
              fontSize = 14.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextDark,
            )
          }
        }
      }
    }
  }
}


@Composable
private fun StatusTimelineStep(
  title: String,
  subtitle: String?,
  time: String,
  isCompleted: Boolean,
  isActive: Boolean,
  showConnectingLine: Boolean,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.Top,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Box(
        modifier = Modifier
          .size(20.dp)
          .clip(CircleShape)
          .background(if (isCompleted) OrangeAccent else Color(0xFFE5E7EB)),
        contentAlignment = Alignment.Center,
      ) {
        if (isCompleted) {
          Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            tint = PureWhite,
            modifier = Modifier.size(12.dp),
          )
        }
      }

      if (showConnectingLine) {
        Box(
          modifier = Modifier
            .width(2.dp)
            .height(28.dp)
            .background(if (isCompleted) OrangeAccent else Color(0xFFE5E7EB)),
        )
      }
    }

    Spacer(modifier = Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        fontSize = 14.sp,
        fontWeight = if (isActive || isCompleted) FontWeight.Bold else FontWeight.Medium,
        color = if (isActive || isCompleted) TextDark else Color(0xFF9CA3AF),
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          fontSize = 12.sp,
          color = TextMuted,
        )
      }
    }

    Text(
      text = time,
      fontSize = 13.sp,
      color = if (time == "-") Color(0xFF9CA3AF) else Color(0xFF4B5563),
      textAlign = TextAlign.End,
    )
  }
}
