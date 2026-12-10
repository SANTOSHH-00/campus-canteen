// OwnerOrdersScreen: Jetpack Compose screen for OwnerOrders user interface
package com.kadalisantosh.quickbite.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kadalisantosh.quickbite.ui.theme.WarmCream
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kadalisantosh.quickbite.data.firebase.OrderDocument
import com.kadalisantosh.quickbite.data.firebase.OrderItemDocument
import com.kadalisantosh.quickbite.ui.components.FoodImagePlaceholder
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
import com.kadalisantosh.quickbite.ui.theme.BlackPrimary

private val OrangeAccent = DrawerAmber
private val GreenReady = Color(0xFF16A34A)
private val BadgePreparingBg = DrawerAmberLight
private val BadgeReadyBg = Color(0xFFF0FDF4)
private val BadgePickedUpBg = Color(0xFFF3F4F6)
private val CardBorderColor = BorderGray
private val PageBackground = WarmCream

// Tabs: Incoming (Pending), Preparing, Ready, Picked Up
private val FilterTabs = listOf("Incoming", "Preparing", "Ready", "Picked Up")

@Composable
fun OwnerOrdersScreen(
  canteenId: String,
  onBack: () -> Unit,
  onNavigateToOrderDetails: (String) -> Unit = {},
  dashboardViewModel: OwnerDashboardViewModel = viewModel(),
  initialTab: String = "Preparing",
  modifier: Modifier = Modifier,
) {
  var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
  val allOrders by dashboardViewModel.orders.collectAsState()

  // Filter feature for Picked Up orders
  var pickedUpFilterTime by remember { mutableStateOf("All") } // "All", "Today", "Yesterday"
  var pickedUpSearchQuery by remember { mutableStateOf("") }
  var showPickedUpFilterDialog by remember { mutableStateOf(false) }

  val sourceOrders = remember(allOrders) {
    allOrders.filter { !dashboardViewModel.isGuestOrder(it) }
  }

  var orderToReject by remember { mutableStateOf<OrderDocument?>(null) }
  var rejectionReasonOption by remember { mutableStateOf("Items temporarily out of stock") }
  var customRejectionReason by remember { mutableStateOf("") }

  // Counts for each tab
  val incomingCount = sourceOrders.count {
    it.status.equals("PENDING", ignoreCase = true) ||
    it.status.equals("NEW", ignoreCase = true) ||
    it.status.equals("WAITING", ignoreCase = true)
  }
  val preparingCount = sourceOrders.count {
    it.status.equals("PREPARING", ignoreCase = true) ||
    it.status.equals("ACCEPTED", ignoreCase = true)
  }
  val readyCount = sourceOrders.count { it.status.equals("READY", ignoreCase = true) }
  val pickedUpCount = sourceOrders.count {
    it.status.equals("COMPLETED", ignoreCase = true) ||
    it.status.equals("DELIVERED", ignoreCase = true) ||
    it.status.equals("PICKED_UP", ignoreCase = true)
  }

  val filteredOrders = remember(sourceOrders, selectedTab, pickedUpFilterTime, pickedUpSearchQuery) {
    when (selectedTab) {
      "Incoming" -> sourceOrders.filter {
        it.status.equals("PENDING", ignoreCase = true) ||
        it.status.equals("NEW", ignoreCase = true) ||
        it.status.equals("WAITING", ignoreCase = true)
      }
      "Preparing" -> sourceOrders.filter {
        it.status.equals("PREPARING", ignoreCase = true) ||
        it.status.equals("ACCEPTED", ignoreCase = true)
      }
      "Ready" -> sourceOrders.filter { it.status.equals("READY", ignoreCase = true) }
      "Picked Up" -> {
        val now = System.currentTimeMillis()
        val oneDayMs = 24 * 60 * 60 * 1000L
        sourceOrders.filter {
          it.status.equals("COMPLETED", ignoreCase = true) ||
          it.status.equals("DELIVERED", ignoreCase = true) ||
          it.status.equals("PICKED_UP", ignoreCase = true)
        }.filter { order ->
          val matchesTime = when (pickedUpFilterTime) {
            "Today" -> (now - order.createdAt) < oneDayMs
            "Yesterday" -> {
              val diff = now - order.createdAt
              diff in oneDayMs..(2 * oneDayMs)
            }
            else -> true
          }
          val matchesQuery = pickedUpSearchQuery.isBlank() ||
            order.tokenNumber.contains(pickedUpSearchQuery, ignoreCase = true) ||
            order.studentName.contains(pickedUpSearchQuery, ignoreCase = true) ||
            order.studentCourse.contains(pickedUpSearchQuery, ignoreCase = true)
          matchesTime && matchesQuery
        }
      }
      else -> sourceOrders.filter {
        it.status.equals("PREPARING", ignoreCase = true) ||
        it.status.equals("ACCEPTED", ignoreCase = true)
      }
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(PageBackground)
      .statusBarsPadding()
      .navigationBarsPadding()
      .testTag("owner_orders_screen"),
  ) {
    Column(
      modifier = Modifier.fillMaxSize(),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(PureWhite)
          .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("owner_orders_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
              tint = TextDark,
              modifier = Modifier.size(24.dp),
            )
          }

          Spacer(modifier = Modifier.width(10.dp))

          Column {
            Text(
              text = "Live Orders",
              fontSize = 20.sp,
              fontWeight = FontWeight.Bold,
              color = TextDark,
            )
            Text(
              text = "${preparingCount + readyCount} active in kitchen",
              fontSize = 12.sp,
              color = TextMuted,
            )
          }
        }

        // Filter icon feature for Picked Up orders
        if (selectedTab == "Picked Up") {
          val isFilterActive = pickedUpFilterTime != "All" || pickedUpSearchQuery.isNotBlank()
          IconButton(
            onClick = { showPickedUpFilterDialog = true },
            modifier = Modifier
              .clip(CircleShape)
              .background(if (isFilterActive) BadgePreparingBg else Color(0xFFF3F4F6)),
          ) {
            Icon(
              imageVector = Icons.Default.Tune,
              contentDescription = "Filter Picked Up Orders",
              tint = if (isFilterActive) OrangeAccent else TextDark,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      LazyRow(
        modifier = Modifier
          .fillMaxWidth()
          .background(PureWhite)
          .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
      ) {
        items(FilterTabs) { tab ->
          val isSelected = selectedTab.equals(tab, ignoreCase = true)
          val count = when (tab) {
            "Incoming" -> incomingCount
            "Preparing" -> preparingCount
            "Ready" -> readyCount
            "Picked Up" -> pickedUpCount
            else -> 0
          }

          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(18.dp))
              .background(if (isSelected) OrangeAccent else Color(0xFFF3F4F6))
              .clickable { selectedTab = tab }
              .padding(horizontal = 16.dp, vertical = 8.dp)
              .testTag("order_tab_$tab"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "$tab ($count)",
              fontSize = 13.sp,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              color = if (isSelected) PureWhite else Color(0xFF4B5563),
            )
          }
        }
      }

      // Active filter chip banner for Picked Up tab
      if (selectedTab == "Picked Up" && (pickedUpFilterTime != "All" || pickedUpSearchQuery.isNotBlank())) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Filtered by: ${if (pickedUpFilterTime != "All") pickedUpFilterTime else ""} ${if (pickedUpSearchQuery.isNotBlank()) "\"$pickedUpSearchQuery\"" else ""}".trim(),
            fontSize = 12.sp,
            color = OrangeAccent,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Clear Filter",
            fontSize = 12.sp,
            color = Color(0xFFDC2626),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable {
              pickedUpFilterTime = "All"
              pickedUpSearchQuery = ""
            },
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      if (filteredOrders.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = if (selectedTab == "Picked Up" && (pickedUpFilterTime != "All" || pickedUpSearchQuery.isNotBlank()))
              "No completed orders match your filters."
            else
              "No $selectedTab orders right now.",
            fontSize = 14.sp,
            color = TextMuted,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
          contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(filteredOrders, key = { it.orderId.ifBlank { it.tokenNumber } }) { order ->
            LiveOrderCard(
              order = order,
              onClick = {
                onNavigateToOrderDetails(order.orderId)
              },
              onAccept = {
                dashboardViewModel.acceptOrder(order.orderId)
              },
              onReject = {
                orderToReject = order
              },
              onAdvanceStatus = { nextStatus ->
                dashboardViewModel.updateOrderStatus(order.orderId, nextStatus)
              },
            )
          }
        }
      }
    }

    // Reject Order Confirmation Dialog
    if (orderToReject != null) {
      val targetOrder = orderToReject!!
      AlertDialog(
        onDismissRequest = { orderToReject = null },
        title = {
          Text(
            text = "Reject Order #${targetOrder.tokenNumber}?",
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
              dashboardViewModel.rejectOrder(targetOrder.orderId, finalReason)
              orderToReject = null
              customRejectionReason = ""
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = RoundedCornerShape(10.dp),
          ) {
            Text("Confirm Rejection", color = PureWhite, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { orderToReject = null }) {
            Text("Keep Order", color = TextMuted)
          }
        },
        shape = RoundedCornerShape(20.dp),
        containerColor = PureWhite,
      )
    }

    if (showPickedUpFilterDialog) {
      AlertDialog(
        onDismissRequest = { showPickedUpFilterDialog = false },
        title = {
          Text(
            text = "Filter Picked Up Orders",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = TextDark,
          )
        },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Search field
            OutlinedTextField(
              value = pickedUpSearchQuery,
              onValueChange = { pickedUpSearchQuery = it },
              placeholder = { Text("Search by Token or Student", fontSize = 13.sp) },
              leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
              trailingIcon = {
                if (pickedUpSearchQuery.isNotEmpty()) {
                  IconButton(onClick = { pickedUpSearchQuery = "" }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = TextMuted)
                  }
                }
              },
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            )

            Text(
              text = "TIME RANGE",
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = TextMuted,
              letterSpacing = 0.5.sp,
            )

            listOf("All", "Today", "Yesterday").forEach { timeOption ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .clickable { pickedUpFilterTime = timeOption }
                  .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                RadioButton(
                  selected = pickedUpFilterTime == timeOption,
                  onClick = { pickedUpFilterTime = timeOption },
                  colors = RadioButtonDefaults.colors(selectedColor = OrangeAccent),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = if (timeOption == "All") "All Completed Orders" else timeOption,
                  fontSize = 14.sp,
                  fontWeight = if (pickedUpFilterTime == timeOption) FontWeight.Bold else FontWeight.Normal,
                  color = TextDark,
                )
              }
            }
          }
        },
        confirmButton = {
          Button(
            onClick = { showPickedUpFilterDialog = false },
            colors = ButtonDefaults.buttonColors(containerColor = OrangeAccent),
            shape = RoundedCornerShape(12.dp),
          ) {
            Text("Apply Filter", color = PureWhite, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = {
            pickedUpFilterTime = "All"
            pickedUpSearchQuery = ""
            showPickedUpFilterDialog = false
          }) {
            Text("Reset", color = TextMuted)
          }
        },
        shape = RoundedCornerShape(20.dp),
        containerColor = PureWhite,
      )
    }
  }
}


@Composable
private fun LiveOrderCard(
  order: OrderDocument,
  onClick: () -> Unit,
  onAccept: (() -> Unit)? = null,
  onReject: (() -> Unit)? = null,
  onAdvanceStatus: ((String) -> Unit)? = null,
) {
  val normStatus = order.status.uppercase().trim()
  val isIncoming = normStatus in listOf("PENDING", "NEW", "WAITING")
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
    else -> OrangeAccent
  }

  val statusBgColor = when {
    isPickedUp -> BadgePickedUpBg
    isReady -> BadgeReadyBg
    else -> BadgePreparingBg
  }

  val timeFormatter = remember {
    SimpleDateFormat("h:mm a", Locale.getDefault()).apply {
      timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    }
  }
  val orderTime = remember(order.orderPlacedAt, order.createdAt, order.orderId) {
    val exactPlaced = order.getExactPlacedEpoch()
    if (exactPlaced > 0) timeFormatter.format(Date(exactPlaced)) else ""
  }

  val tokenDisplay = if (order.tokenNumber.startsWith("#")) order.tokenNumber else "#Q${order.tokenNumber.ifBlank { "1042" }}"

  Card(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(role = Role.Button, onClick = onClick)
      .testTag("order_card_${order.orderId}"),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = PureWhite),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    border = androidx.compose.foundation.BorderStroke(0.8.dp, CardBorderColor),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
    ) {
      // Top Row: #Q1042, Time, Status badge (Preparing / Ready)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = tokenDisplay,
          fontSize = 17.sp,
          fontWeight = FontWeight.ExtraBold,
          color = TextDark,
        )

        Text(
          text = orderTime,
          fontSize = 12.5.sp,
          color = Color(0xFF6B7280),
        )

        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(statusBgColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Text(
            text = statusLabel,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = statusTextColor,
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Student Name & Fulfilment Badge (Dine-in vs Takeaway)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = order.studentName.ifBlank { "Student" },
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          color = TextDark,
        )

        val isDineIn = order.fulfillmentType.equals("DINE_IN", ignoreCase = true)
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isDineIn) Color(0xFFF0FDF4) else Color(0xFFFFFBEB))
            .border(0.8.dp, if (isDineIn) Color(0xFF86EFAC) else Color(0xFFFDE68A), RoundedCornerShape(8.dp))
            .padding(horizontal = 7.dp, vertical = 2.5.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = if (isDineIn) Icons.Outlined.Restaurant else Icons.Outlined.ShoppingBag,
              contentDescription = null,
              tint = if (isDineIn) Color(0xFF16A34A) else Color(0xFFD97706),
              modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(3.5.dp))
            Text(
              text = if (isDineIn) "Dine-in (No Pack)" else "Takeaway (Pack)",
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = if (isDineIn) Color(0xFF16A34A) else Color(0xFFB45309),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Order Items summary & Total Price
      // Show food images in Order History cards; keep active order cards clean with item names
      val showHistoryImages = order.status.uppercase().trim() in listOf("COMPLETED", "PICKED_UP", "COLLECTED", "CANCELLED", "REJECTED")
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(if (showHistoryImages) 8.dp else 4.dp),
        ) {
          if (order.items.isNotEmpty()) {
            if (showHistoryImages) {
              order.items.take(3).forEach { item ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  FoodImagePlaceholder(
                    itemName = item.name,
                    imageUrl = item.imageUrl,
                    compact = true,
                    modifier = Modifier
                      .size(40.dp)
                      .clip(RoundedCornerShape(10.dp)),
                  )
                  Text(
                    text = "${item.quantity} x ${item.name}",
                    fontSize = 13.5.sp,
                    color = Color(0xFF4B5563),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
              if (order.items.size > 3) {
                Text(
                  text = "+ ${order.items.size - 3} more items",
                  fontSize = 12.sp,
                  color = TextMuted,
                )
              }
            } else {
              order.items.take(2).forEach { item ->
                Text(
                  text = "${item.quantity} x ${item.name}",
                  fontSize = 13.5.sp,
                  color = Color(0xFF4B5563),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              if (order.items.size > 2) {
                Text(
                  text = "+ ${order.items.size - 2} more items",
                  fontSize = 12.sp,
                  color = TextMuted,
                )
              }
            }
          } else {
            Text(text = "No items", fontSize = 13.5.sp, color = TextMuted)
          }
        }

        Spacer(modifier = Modifier.width(10.dp))

        // Total Price (e.g. ₹90)
        Text(
          text = "₹${if (order.totalAmount > 0) order.totalAmount else 90}",
          fontSize = 16.sp,
          fontWeight = FontWeight.ExtraBold,
          color = TextDark,
        )
      }

      Spacer(modifier = Modifier.height(10.dp))
      HorizontalDivider(thickness = 0.8.dp, color = CardBorderColor)
      Spacer(modifier = Modifier.height(8.dp))

      val customerPickupDisplay = order.customerPickupTime.ifBlank {
        order.pickupPreference.ifBlank { "ASAP" }
      }
      val completionDisplay = order.estimatedCompletionTime.ifBlank {
        order.estimatedReadyTime.ifBlank { "In queue" }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          val isScheduled = order.isScheduled || (!customerPickupDisplay.contains("ASAP", ignoreCase = true) && customerPickupDisplay.isNotBlank())
          Text(
            text = if (isScheduled) "Pickup (Scheduled): " else "Pickup: ",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (isScheduled) Color(0xFFEA580C) else TextMuted,
          )
          Text(
            text = customerPickupDisplay,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (isScheduled) Color(0xFFEA580C) else TextDark,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = "Est. Ready: ",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = TextMuted,
          )
          Text(
            text = completionDisplay,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = OrangeAccent,
          )
        }

        if (isReady) {
          val counter = if (order.pickupCounter.isNotBlank()) order.pickupCounter else "Counter 1"
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(Color(0xFFFFF7ED))
              .padding(horizontal = 7.dp, vertical = 2.5.dp),
          ) {
            Text(
              text = counter,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = OrangeAccent,
            )
          }
        }
      }

      // Action Buttons per status - styled to match app theme (Amber / Slate)
      if (isIncoming && onAccept != null && onReject != null) {
        Spacer(modifier = Modifier.height(14.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Themed Accept Button (Warm Golden Amber with Check Icon)
          Button(
            onClick = onAccept,
            modifier = Modifier
              .weight(1f)
              .height(44.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = DrawerAmber,
              contentColor = PureWhite,
            ),
            shape = RoundedCornerShape(14.dp),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
          ) {
            Icon(
              imageVector = Icons.Default.Check,
              contentDescription = null,
              tint = PureWhite,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Accept Order", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
          }

          // Themed Reject Button (Soft Rose Pill with Close Icon)
          Button(
            onClick = onReject,
            modifier = Modifier.height(44.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = Color(0xFFFFF1F2),
              contentColor = Color(0xFFDC2626),
            ),
            shape = RoundedCornerShape(14.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFDA4AF)),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = null,
              tint = Color(0xFFDC2626),
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text("Reject", color = Color(0xFFDC2626), fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
        }
      } else if (isAccepted && onAdvanceStatus != null) {
        Spacer(modifier = Modifier.height(14.dp))
        Button(
          onClick = { onAdvanceStatus("PREPARING") },
          modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = BlackPrimary,
            contentColor = PureWhite,
          ),
          shape = RoundedCornerShape(14.dp),
          elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
        ) {
          Text("Start Preparation", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        }
      } else if (isPreparing && onAdvanceStatus != null) {
        Spacer(modifier = Modifier.height(14.dp))
        Button(
          onClick = { onAdvanceStatus("READY") },
          modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = DrawerAmber,
            contentColor = PureWhite,
          ),
          shape = RoundedCornerShape(14.dp),
          elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
        ) {
          Text("Mark Ready for Pickup", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        }
      }
    }
  }
}
