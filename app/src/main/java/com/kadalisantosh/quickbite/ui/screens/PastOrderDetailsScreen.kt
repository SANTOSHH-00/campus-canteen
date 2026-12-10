// PastOrderDetailsScreen: Dedicated past order summary, review, and repeat order experience
package com.kadalisantosh.quickbite.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kadalisantosh.quickbite.data.CampusBlockCanteen
import com.kadalisantosh.quickbite.data.CartItem
import com.kadalisantosh.quickbite.data.FoodCategory
import com.kadalisantosh.quickbite.data.FoodItem
import com.kadalisantosh.quickbite.data.FulfillmentType
import com.kadalisantosh.quickbite.data.OrderRecord
import com.kadalisantosh.quickbite.data.OrderStatus
import com.kadalisantosh.quickbite.data.api.MongoRepository
import com.kadalisantosh.quickbite.data.api.MongoReviewDto
import com.kadalisantosh.quickbite.data.api.RepeatOrderCheckResponseDto
import com.kadalisantosh.quickbite.ui.components.FoodImagePlaceholder
import com.kadalisantosh.quickbite.ui.state.CanteenAppState
import com.kadalisantosh.quickbite.ui.theme.BlackPrimary
import com.kadalisantosh.quickbite.ui.theme.BorderGray
import com.kadalisantosh.quickbite.ui.theme.DrawerAmber
import com.kadalisantosh.quickbite.ui.theme.DrawerAmberLight
import com.kadalisantosh.quickbite.ui.theme.MintFresh
import com.kadalisantosh.quickbite.ui.theme.PureWhite
import com.kadalisantosh.quickbite.ui.theme.RatingStarYellow
import com.kadalisantosh.quickbite.ui.theme.SpiceRed
import com.kadalisantosh.quickbite.ui.theme.TextDark
import com.kadalisantosh.quickbite.ui.theme.TextMuted
import com.kadalisantosh.quickbite.ui.theme.WarmCream
import kotlinx.coroutines.launch

/**
 * PastOrderDetailsScreen:
 * Modern, clean, theme-compatible order summary screen displayed when a student opens an already
 * picked-up / completed order from Order History.
 *
 * Sections:
 * 1. Top Header (Back, "Order Details", Completed/Picked Up Status Badge, Refresh)
 * 2. Order Information Card (Order ID with 1-tap copy, Placed Date & Time, Kitchen, Fulfilment Type, Payment Mode & Status)
 * 3. Ordered Food Items Section (Historical food image, Name, Quantity, Price, Subtotal, Options/Addons)
 * 4. Kitchen / Canteen Information Card (Canteen Name, Block/Floor Location, Counter, Campus pickup notice)
 * 5. Price Breakdown Summary (Subtotal, Packaging, Taxes, Final Total, Payment Mode)
 * 6. Review & Rating Section ("How was your order?", 1-5 Star interactive rating, comment, Submit/Edit review)
 * 7. Sticky Bottom Repeat Order Action (Live menu availability check, cart conflict resolution, add to cart & review)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PastOrderDetailsScreen(
  order: OrderRecord,
  appState: CanteenAppState,
  onBack: () -> Unit,
  onNavigateToCart: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current
  val coroutineScope = rememberCoroutineScope()

  var currentOrder by remember(order.id) { mutableStateOf(order) }
  var isRefreshing by remember { mutableStateOf(false) }

  // Review states
  var hasReviewed by remember { mutableStateOf(false) }
  var existingReview by remember { mutableStateOf<MongoReviewDto?>(null) }
  var isReviewLoading by remember { mutableStateOf(true) }
  var isSubmittingReview by remember { mutableStateOf(false) }
  var ratingSelected by remember { mutableIntStateOf(5) }
  var reviewCommentInput by remember { mutableStateOf("") }
  var isEditingReview by remember { mutableStateOf(false) }

  // Repeat Order states
  var isCheckingRepeat by remember { mutableStateOf(false) }
  var repeatCheckResult by remember { mutableStateOf<RepeatOrderCheckResponseDto?>(null) }
  var showConflictDialog by remember { mutableStateOf(false) }
  var showUnavailableDialog by remember { mutableStateOf(false) }
  var unavailableMessage by remember { mutableStateOf("") }

  // Student info from session / appState
  val studentId = appState.currentUser?.registrationNumber?.ifBlank { appState.currentUser?.email }
    ?: appState.currentUser?.email ?: "student"
  val studentName = appState.currentUser?.name?.ifBlank { "Student" } ?: "Student"

  // Fetch fresh order details and review status from MongoDB
  fun loadOrderReview() {
    val queryId = currentOrder.id.ifBlank { currentOrder.tokenNumber }
    if (queryId.isBlank()) {
      isReviewLoading = false
      return
    }
    coroutineScope.launch {
      isReviewLoading = true
      MongoRepository.getOrderReview(queryId).onSuccess { res ->
        hasReviewed = res.hasReviewed
        existingReview = res.review
        if (res.hasReviewed && res.review != null) {
          ratingSelected = res.review.rating.toInt().coerceIn(1, 5)
          reviewCommentInput = res.review.comment
        }
        isReviewLoading = false
      }.onFailure {
        isReviewLoading = false
      }
    }
  }

  fun refreshOrderDetails() {
    val queryId = currentOrder.id.ifBlank { currentOrder.tokenNumber }
    if (queryId.isBlank()) return
    coroutineScope.launch {
      isRefreshing = true
      MongoRepository.getOrder(queryId).onSuccess { fetchedDto ->
        currentOrder = fetchedDto.toOrderRecord()
      }
      loadOrderReview()
      isRefreshing = false
    }
  }

  LaunchedEffect(order.id) {
    loadOrderReview()
  }

  // Handle Repeat Order logic
  fun executeRepeatOrder(replaceCart: Boolean = false) {
    val targetCanteenId = currentOrder.canteenId.ifBlank { "canteen_33" }
    val check = repeatCheckResult ?: return

    if (check.canteenClosed) {
      val canteenTitle = check.canteen?.name ?: currentOrder.pickupCanteenName
      Toast.makeText(
        context,
        "$canteenTitle is currently closed. ${check.canteen?.closeReason ?: "New orders are paused."}",
        Toast.LENGTH_LONG
      ).show()
      return
    }

    if (check.noneAvailable || check.availableItems.isEmpty()) {
      unavailableMessage = "All food items from this past order are currently unavailable or out of stock on the canteen menu."
      showUnavailableDialog = true
      return
    }

    // Convert available items to CartItem with CURRENT prices
    val targetCanteen = appState.allCanteens.find { it.id == targetCanteenId }
      ?: CampusBlockCanteen(
        id = targetCanteenId,
        name = check.canteen?.name ?: currentOrder.pickupCanteenName,
        betweenBlocks = check.canteen?.betweenBlocks ?: currentOrder.pickupLocation,
        floorInfo = check.canteen?.floorInfo ?: "5th Floor",
        primaryBlocks = emptyList(),
        specialty = "",
        crowdStatus = com.kadalisantosh.quickbite.data.CrowdStatus.LOW,
        avgWaitMinutes = 6,
        isOpen = true,
      )

    val cartItemsToAdd = check.availableItems.map { itm ->
      CartItem(
        foodItem = FoodItem(
          id = itm.id.ifBlank { itm.itemId },
          name = itm.name,
          price = itm.price, // Uses current menu price
          prepTime = "${itm.prepMinutes} min",
          prepMinutes = itm.prepMinutes,
          category = FoodCategory.QUICK_ORDER,
          imageLabel = itm.name,
          imageUrl = itm.imageUrl,
          isAvailable = true,
        ),
        quantity = itm.quantity.coerceAtLeast(1),
        selectedOption = itm.selectedOption,
      )
    }

    appState.addItemsToCart(
      newItems = cartItemsToAdd,
      targetCanteen = targetCanteen,
      replaceExisting = replaceCart,
    )

    // Notify student if some items could not be added
    if (check.unavailableItems.isNotEmpty()) {
      val missingNames = check.unavailableItems.joinToString(", ") { it.name }
      Toast.makeText(
        context,
        "Added ${cartItemsToAdd.size} item(s) to cart. Note: '$missingNames' is currently out of stock.",
        Toast.LENGTH_LONG
      ).show()
    } else {
      Toast.makeText(context, "Items added to your cart!", Toast.LENGTH_SHORT).show()
    }

    onNavigateToCart()
  }

  fun onRepeatOrderClicked() {
    val queryId = currentOrder.id.ifBlank { currentOrder.tokenNumber }
    if (queryId.isBlank()) return

    coroutineScope.launch {
      isCheckingRepeat = true
      MongoRepository.checkRepeatOrder(queryId).onSuccess { res ->
        isCheckingRepeat = false
        repeatCheckResult = res

        if (res.canteenClosed) {
          val canteenTitle = res.canteen?.name ?: currentOrder.pickupCanteenName
          Toast.makeText(
            context,
            "$canteenTitle is currently closed. ${res.canteen?.closeReason ?: "Orders paused."}",
            Toast.LENGTH_LONG
          ).show()
          return@onSuccess
        }

        if (res.noneAvailable || res.availableItems.isEmpty()) {
          unavailableMessage = "None of the items from this past order are currently available in the kitchen."
          showUnavailableDialog = true
          return@onSuccess
        }

        // Multi-canteen cart conflict check
        val targetCanteenId = currentOrder.canteenId.ifBlank { "canteen_33" }
        val hasExistingCart = appState.cartItems.isNotEmpty()
        val isDifferentCanteen = hasExistingCart && appState.selectedCanteen.id != targetCanteenId

        if (isDifferentCanteen) {
          showConflictDialog = true
        } else {
          executeRepeatOrder(replaceCart = false)
        }
      }.onFailure { err ->
        isCheckingRepeat = false
        Toast.makeText(context, "Unable to check item availability: ${err.message}", Toast.LENGTH_SHORT).show()
      }
    }
  }

  fun submitReview() {
    val queryId = currentOrder.id.ifBlank { currentOrder.tokenNumber }
    if (queryId.isBlank()) return

    coroutineScope.launch {
      isSubmittingReview = true
      MongoRepository.submitOrderReview(
        orderId = queryId,
        studentId = studentId,
        userName = studentName,
        rating = ratingSelected.toDouble(),
        comment = reviewCommentInput.trim(),
        canteenId = currentOrder.canteenId,
      ).onSuccess { res ->
        isSubmittingReview = false
        hasReviewed = true
        existingReview = res.review
        isEditingReview = false
        Toast.makeText(context, "Thank you! Your review has been saved.", Toast.LENGTH_SHORT).show()
      }.onFailure { err ->
        isSubmittingReview = false
        Toast.makeText(context, err.message ?: "Failed to submit review.", Toast.LENGTH_SHORT).show()
      }
    }
  }

  // Formatting helpers
  val tokenRaw = currentOrder.tokenNumber.ifBlank { "042" }
  val tokenDisplay = if (tokenRaw.startsWith("#")) tokenRaw else "#Q$tokenRaw"

  val formattedOrderId = if (currentOrder.id.startsWith("QB")) currentOrder.id else "QB${currentOrder.id.takeLast(8)}"
  val placedDateDisplay = currentOrder.orderDate.ifBlank {
    if (currentOrder.orderTime.isNotBlank()) currentOrder.orderTime else "Completed Order"
  }
  val paymentMethodDisplay = when (currentOrder.paymentMethod.uppercase().trim()) {
    "PAY_AT_PICKUP", "CASH", "OFFLINE" -> "Pay at Pickup (Cash / UPI)"
    else -> "Online / Razorpay"
  }
  val isDineIn = currentOrder.fulfillmentType == FulfillmentType.DINE_IN

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(WarmCream)
      .statusBarsPadding()
      .navigationBarsPadding()
      .testTag("past_order_details_screen"),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      // ══════════════════════════════════════════════════════════════
      // SECTION 1: HEADER
      // ══════════════════════════════════════════════════════════════
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(PureWhite)
          .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.testTag("past_order_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = TextDark,
            modifier = Modifier.size(22.dp),
          )
        }

        Spacer(Modifier.width(6.dp))

        Text(
          text = "Order Details",
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = TextDark,
          modifier = Modifier.weight(1f),
        )

        IconButton(
          onClick = { refreshOrderDetails() },
          modifier = Modifier.size(36.dp),
        ) {
          if (isRefreshing) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = DrawerAmber,
            )
          } else {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = "Refresh",
              tint = TextDark,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        Spacer(Modifier.width(6.dp))

        // Actual Completed / Picked Up status badge
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFDCFCE7))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.CheckCircle,
              contentDescription = null,
              tint = MintFresh,
              modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
              text = if (currentOrder.status == OrderStatus.COMPLETED) "Picked Up" else "Completed",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = MintFresh,
            )
          }
        }
      }

      HorizontalDivider(thickness = 1.dp, color = BorderGray.copy(alpha = 0.5f))

      // Main Scrollable Content
      PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { refreshOrderDetails() },
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {

          // ══════════════════════════════════════════════════════════════
          // SECTION 2: ORDER INFORMATION
          // ══════════════════════════════════════════════════════════════
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, BorderGray.copy(alpha = 0.6f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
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
                      imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                      contentDescription = null,
                      tint = DrawerAmber,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  Spacer(Modifier.width(10.dp))
                  Text(
                    text = "Order Information",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                  )
                }

                // Token Number Chip
                Box(
                  modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(DrawerAmberLight)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                  Text(
                    text = tokenDisplay,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = DrawerAmber,
                  )
                }
              }

              Spacer(Modifier.height(12.dp))
              HorizontalDivider(color = Color(0xFFF1F5F9))
              Spacer(Modifier.height(12.dp))

              // Order ID row with 1-tap copy
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Order ID",
                  fontSize = 13.5.sp,
                  color = TextMuted,
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                      clipboardManager.setText(AnnotatedString(formattedOrderId))
                      Toast.makeText(context, "Order ID copied to clipboard", Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                ) {
                  Text(
                    text = formattedOrderId,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextDark,
                  )
                  Spacer(Modifier.width(4.dp))
                  Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copy Order ID",
                    tint = DrawerAmber,
                    modifier = Modifier.size(14.dp),
                  )
                }
              }

              Spacer(Modifier.height(8.dp))

              // Kitchen / Canteen
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(text = "Kitchen", fontSize = 13.5.sp, color = TextMuted)
                Text(
                  text = currentOrder.pickupCanteenName.ifBlank { "Govinda's Kitchen" },
                  fontSize = 13.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = TextDark,
                )
              }

              Spacer(Modifier.height(8.dp))

              // Order placed date & time
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(text = "Order Placed", fontSize = 13.5.sp, color = TextMuted)
                Text(
                  text = placedDateDisplay,
                  fontSize = 13.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = TextDark,
                )
              }

              Spacer(Modifier.height(8.dp))

              // Order type: Dine-in or Takeaway
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(text = "Order Type", fontSize = 13.5.sp, color = TextMuted)
                Box(
                  modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isDineIn) DrawerAmberLight else Color(0xFFEFF6FF))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                  Text(
                    text = if (isDineIn) "Dine-in" else "Takeaway",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDineIn) DrawerAmber else Color(0xFF1D4ED8),
                  )
                }
              }

              Spacer(Modifier.height(8.dp))

              // Payment mode
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(text = "Payment Mode", fontSize = 13.5.sp, color = TextMuted)
                Text(
                  text = paymentMethodDisplay,
                  fontSize = 13.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = TextDark,
                )
              }

              Spacer(Modifier.height(8.dp))

              // Payment status
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(text = "Payment Status", fontSize = 13.5.sp, color = TextMuted)
                Box(
                  modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFFDCFCE7))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                  Text(
                    text = currentOrder.paymentStatus.ifBlank { "PAID" },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MintFresh,
                  )
                }
              }
            }
          }

          // ══════════════════════════════════════════════════════════════
          // SECTION 3: ORDERED FOOD ITEMS
          // ══════════════════════════════════════════════════════════════
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, BorderGray.copy(alpha = 0.6f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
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
                      .background(Color(0xFFEFF6FF)),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Default.Restaurant,
                      contentDescription = null,
                      tint = Color(0xFF2563EB),
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  Spacer(Modifier.width(10.dp))
                  Text(
                    text = "Items Ordered",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                  )
                }
                Text(
                  text = "${currentOrder.items.size} item(s)",
                  fontSize = 13.sp,
                  color = TextMuted,
                  fontWeight = FontWeight.Medium,
                )
              }

              Spacer(Modifier.height(14.dp))

              currentOrder.items.forEachIndexed { index, item ->
                if (index > 0) {
                  Spacer(Modifier.height(12.dp))
                  HorizontalDivider(color = Color(0xFFF1F5F9))
                  Spacer(Modifier.height(12.dp))
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  // Actual Food Image or theme-compatible Food Placeholder
                  FoodImagePlaceholder(
                    itemName = item.foodItem.name,
                    imageUrl = item.foodItem.imageUrl,
                    modifier = Modifier
                      .size(64.dp)
                      .clip(RoundedCornerShape(12.dp)),
                    compact = true,
                  )

                  Spacer(Modifier.width(14.dp))

                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = item.foodItem.name,
                      fontSize = 14.5.sp,
                      fontWeight = FontWeight.Bold,
                      color = TextDark,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )

                    if (!item.selectedOption.isNullOrBlank()) {
                      Text(
                        text = "Option: ${item.selectedOption}",
                        fontSize = 12.sp,
                        color = TextMuted,
                      )
                    }

                    if (item.selectedAddons.isNotEmpty()) {
                      Text(
                        text = "Addons: " + item.selectedAddons.joinToString { it.name },
                        fontSize = 12.sp,
                        color = TextMuted,
                      )
                    }

                    Spacer(Modifier.height(4.dp))

                    Text(
                      text = "₹${item.foodItem.price} × ${item.quantity}",
                      fontSize = 13.sp,
                      color = TextMuted,
                      fontWeight = FontWeight.Medium,
                    )
                  }

                  Text(
                    text = "₹${item.totalPrice}",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                  )
                }
              }
            }
          }

          // ══════════════════════════════════════════════════════════════
          // SECTION 4: KITCHEN / CANTEEN INFORMATION
          // ══════════════════════════════════════════════════════════════
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, BorderGray.copy(alpha = 0.6f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(DrawerAmberLight),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Default.Storefront,
                    contentDescription = null,
                    tint = DrawerAmber,
                    modifier = Modifier.size(18.dp),
                  )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                  text = "Canteen Details",
                  fontSize = 15.sp,
                  fontWeight = FontWeight.Bold,
                  color = TextDark,
                )
              }

              Spacer(Modifier.height(12.dp))
              HorizontalDivider(color = Color(0xFFF1F5F9))
              Spacer(Modifier.height(12.dp))

              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(DrawerAmberLight),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Default.Storefront,
                    contentDescription = null,
                    tint = DrawerAmber,
                    modifier = Modifier.size(20.dp),
                  )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                  Text(
                    text = currentOrder.pickupCanteenName.ifBlank { "Govinda's Kitchen" },
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                  )
                  Text(
                    text = "${currentOrder.pickupLocation} · Counter: ${currentOrder.pickupCounter}",
                    fontSize = 12.5.sp,
                    color = TextMuted,
                  )
                }
              }

              Spacer(Modifier.height(10.dp))

              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .background(Color(0xFFF8FAFC))
                  .border(0.5.dp, Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
                  .padding(horizontal = 10.dp, vertical = 6.dp),
              ) {
                Text(
                  text = "Campus Canteen Pickup — Collected directly at the kitchen counter.",
                  fontSize = 11.5.sp,
                  color = Color(0xFF475569),
                )
              }
            }
          }

          // ══════════════════════════════════════════════════════════════
          // SECTION 5: PRICE SUMMARY
          // ══════════════════════════════════════════════════════════════
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, BorderGray.copy(alpha = 0.6f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(DrawerAmberLight),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Default.Payments,
                    contentDescription = null,
                    tint = DrawerAmber,
                    modifier = Modifier.size(18.dp),
                  )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                  text = "Bill Details",
                  fontSize = 15.sp,
                  fontWeight = FontWeight.Bold,
                  color = TextDark,
                )
              }

              Spacer(Modifier.height(12.dp))
              HorizontalDivider(color = Color(0xFFF1F5F9))
              Spacer(Modifier.height(12.dp))

              val itemsSubtotal = if (currentOrder.itemsSubtotal > 0) {
                currentOrder.itemsSubtotal
              } else {
                currentOrder.items.sumOf { it.totalPrice }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(text = "Item Subtotal", fontSize = 13.5.sp, color = TextMuted)
                Text(text = "₹$itemsSubtotal", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = TextDark)
              }

              Spacer(Modifier.height(8.dp))

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = if (isDineIn) "Packaging Charge (Dine-in)" else "Packaging Charge",
                  fontSize = 13.5.sp,
                  color = TextMuted,
                )
                Text(
                  text = if (isDineIn || currentOrder.packagingCharge <= 0) "₹0" else "₹${currentOrder.packagingCharge}",
                  fontSize = 13.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = TextDark,
                )
              }

              Spacer(Modifier.height(8.dp))

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(text = "Taxes & GST (5%)", fontSize = 13.5.sp, color = TextMuted)
                Text(text = "₹${currentOrder.taxAmount}", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = TextDark)
              }

              Spacer(Modifier.height(12.dp))
              HorizontalDivider(color = Color(0xFFE2E8F0))
              Spacer(Modifier.height(12.dp))

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column {
                  Text(
                    text = "Total Paid",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                  )
                  Text(
                    text = "Via $paymentMethodDisplay",
                    fontSize = 11.5.sp,
                    color = MintFresh,
                    fontWeight = FontWeight.Medium,
                  )
                }

                Text(
                  text = "₹${currentOrder.totalPrice}",
                  fontSize = 20.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = TextDark,
                )
              }
            }
          }

          // ══════════════════════════════════════════════════════════════
          // SECTION 6: REVIEW SECTION (PART 2)
          // ══════════════════════════════════════════════════════════════
          Card(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("past_order_review_section"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, BorderGray.copy(alpha = 0.6f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column {
                  Text(
                    text = "How was your order?",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextDark,
                  )
                  Text(
                    text = "Your feedback helps us improve the food and service.",
                    fontSize = 12.sp,
                    color = TextMuted,
                  )
                }

                if (hasReviewed && !isEditingReview) {
                  Box(
                    modifier = Modifier
                      .clip(RoundedCornerShape(6.dp))
                      .background(Color(0xFFDCFCE7))
                      .padding(horizontal = 8.dp, vertical = 3.dp),
                  ) {
                    Text(
                      text = "Reviewed",
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                      color = MintFresh,
                    )
                  }
                }
              }

              Spacer(Modifier.height(14.dp))

              if (isReviewLoading) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                  horizontalArrangement = Arrangement.Center,
                ) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = DrawerAmber,
                  )
                  Spacer(Modifier.width(8.dp))
                  Text(text = "Loading feedback...", fontSize = 12.sp, color = TextMuted)
                }
              } else if (hasReviewed && !isEditingReview && existingReview != null) {
                // Display existing submitted review
                val rev = existingReview!!
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF9FAFB))
                    .border(1.dp, Color(0xFFF3F4F6), RoundedCornerShape(12.dp))
                    .padding(14.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      repeat(5) { idx ->
                        val starNumber = idx + 1
                        Icon(
                          imageVector = if (starNumber <= rev.rating) Icons.Filled.Star else Icons.Outlined.Star,
                          contentDescription = null,
                          tint = if (starNumber <= rev.rating) RatingStarYellow else Color(0xFFD1D5DB),
                          modifier = Modifier.size(20.dp),
                        )
                      }
                      Spacer(Modifier.width(6.dp))
                      Text(
                        text = "${rev.rating} / 5",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextDark,
                      )
                    }

                    TextButton(
                      onClick = { isEditingReview = true },
                      modifier = Modifier.height(28.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit",
                        tint = DrawerAmber,
                        modifier = Modifier.size(14.dp),
                      )
                      Spacer(Modifier.width(4.dp))
                      Text(text = "Edit", fontSize = 12.sp, color = DrawerAmber, fontWeight = FontWeight.Bold)
                    }
                  }

                  if (rev.comment.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                      text = "\"${rev.comment}\"",
                      fontSize = 13.sp,
                      color = Color(0xFF374151),
                    )
                  }
                }
              } else {
                // Interactive Review Input Form
                Column(modifier = Modifier.fillMaxWidth()) {
                  // Star Rating Row
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row {
                      for (star in 1..5) {
                        Icon(
                          imageVector = if (star <= ratingSelected) Icons.Filled.Star else Icons.Outlined.Star,
                          contentDescription = "$star Stars",
                          tint = if (star <= ratingSelected) RatingStarYellow else Color(0xFFD1D5DB),
                          modifier = Modifier
                            .size(34.dp)
                            .clickable { ratingSelected = star }
                            .padding(2.dp),
                        )
                      }
                    }

                    Text(
                      text = when (ratingSelected) {
                        5 -> "Excellent (5 Stars)"
                        4 -> "Very Good (4 Stars)"
                        3 -> "Good (3 Stars)"
                        2 -> "Fair (2 Stars)"
                        else -> "Needs Improvement (1 Star)"
                      },
                      fontSize = 12.5.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = DrawerAmber,
                    )
                  }

                  Spacer(Modifier.height(12.dp))

                  // Optional written feedback field
                  OutlinedTextField(
                    value = reviewCommentInput,
                    onValueChange = { reviewCommentInput = it },
                    placeholder = { Text("Write your feedback (optional)...", fontSize = 13.sp, color = TextMuted) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                      focusedBorderColor = DrawerAmber,
                      unfocusedBorderColor = BorderGray,
                      focusedContainerColor = PureWhite,
                      unfocusedContainerColor = PureWhite,
                    ),
                  )

                  Spacer(Modifier.height(12.dp))

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    if (isEditingReview) {
                      OutlinedButton(
                        onClick = { isEditingReview = false },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(38.dp),
                      ) {
                        Text(text = "Cancel", fontSize = 13.sp, color = TextMuted)
                      }
                      Spacer(Modifier.width(8.dp))
                    }

                    Button(
                      onClick = { submitReview() },
                      enabled = !isSubmittingReview,
                      shape = RoundedCornerShape(8.dp),
                      colors = ButtonDefaults.buttonColors(containerColor = DrawerAmber),
                      modifier = Modifier
                        .height(38.dp)
                        .testTag("submit_review_button"),
                    ) {
                      if (isSubmittingReview) {
                        CircularProgressIndicator(
                          modifier = Modifier.size(16.dp),
                          strokeWidth = 2.dp,
                          color = PureWhite,
                        )
                        Spacer(Modifier.width(6.dp))
                      }
                      Text(
                        text = if (isEditingReview) "Update Review" else "Submit Review",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite,
                      )
                    }
                  }
                }
              }
            }
          }

          // Padding so content is not obscured by sticky bottom bar
          Spacer(Modifier.height(80.dp))
        }
      }
    }

    // ══════════════════════════════════════════════════════════════
    // SECTION 7: STICKY BOTTOM ACTION — REPEAT ORDER BUTTON
    // ══════════════════════════════════════════════════════════════
    Box(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .background(PureWhite)
        .border(BorderStroke(1.dp, BorderGray.copy(alpha = 0.5f)))
        .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
      Button(
        onClick = { onRepeatOrderClicked() },
        enabled = !isCheckingRepeat,
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp)
          .testTag("repeat_order_button"),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = DrawerAmber,
          disabledContainerColor = DrawerAmber.copy(alpha = 0.6f),
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
      ) {
        if (isCheckingRepeat) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
            color = PureWhite,
          )
          Spacer(Modifier.width(10.dp))
          Text(
            text = "Checking Availability...",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = PureWhite,
          )
        } else {
          Icon(
            imageVector = Icons.Default.Replay,
            contentDescription = "Repeat Order",
            tint = PureWhite,
            modifier = Modifier.size(20.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = "Repeat Order",
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Bold,
            color = PureWhite,
          )
        }
      }
    }
  }

  // Multi-Canteen Conflict Confirmation Dialog
  if (showConflictDialog) {
    AlertDialog(
      onDismissRequest = { showConflictDialog = false },
      title = {
        Text(
          text = "Replace Existing Cart?",
          fontWeight = FontWeight.Bold,
          color = TextDark,
        )
      },
      text = {
        Text(
          text = "Your cart currently contains items from ${appState.selectedCanteen.name}. College canteen rules require all items in one order to be from the same canteen.\n\nWould you like to clear your current cart and add items from ${currentOrder.pickupCanteenName}?",
          fontSize = 13.5.sp,
          color = Color(0xFF4B5563),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showConflictDialog = false
            executeRepeatOrder(replaceCart = true)
          },
          colors = ButtonDefaults.buttonColors(containerColor = DrawerAmber),
        ) {
          Text("Replace Cart", color = PureWhite, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showConflictDialog = false }) {
          Text("Keep Current Cart", color = TextMuted)
        }
      },
    )
  }

  // Items Unavailable Dialog
  if (showUnavailableDialog) {
    AlertDialog(
      onDismissRequest = { showUnavailableDialog = false },
      title = {
        Text(
          text = "Items Currently Unavailable",
          fontWeight = FontWeight.Bold,
          color = TextDark,
        )
      },
      text = {
        Text(
          text = unavailableMessage,
          fontSize = 13.5.sp,
          color = Color(0xFF4B5563),
        )
      },
      confirmButton = {
        Button(
          onClick = { showUnavailableDialog = false },
          colors = ButtonDefaults.buttonColors(containerColor = DrawerAmber),
        ) {
          Text("OK", color = PureWhite, fontWeight = FontWeight.Bold)
        }
      },
    )
  }
}
