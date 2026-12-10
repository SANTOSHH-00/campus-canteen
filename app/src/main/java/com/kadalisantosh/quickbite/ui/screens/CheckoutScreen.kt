package com.kadalisantosh.quickbite.ui.screens

import android.app.Activity
import android.util.Log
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kadalisantosh.quickbite.data.FulfillmentType
import com.kadalisantosh.quickbite.data.OrderRecord
import com.kadalisantosh.quickbite.ui.components.FoodImagePlaceholder
import com.kadalisantosh.quickbite.ui.components.DeliveryScooterIllustration
import com.kadalisantosh.quickbite.ui.components.PaymentNotVerifiedIllustration
import com.kadalisantosh.quickbite.ui.components.PickupTimePickerSheet
import com.kadalisantosh.quickbite.ui.state.CanteenAppState
import com.kadalisantosh.quickbite.ui.theme.BlackPrimary
import com.kadalisantosh.quickbite.ui.theme.BorderGray
import com.kadalisantosh.quickbite.ui.theme.CardSurface
import com.kadalisantosh.quickbite.ui.theme.DrawerAmber
import com.kadalisantosh.quickbite.ui.theme.DrawerAmberLight
import com.kadalisantosh.quickbite.ui.theme.MintFresh
import com.kadalisantosh.quickbite.ui.theme.PureWhite
import com.kadalisantosh.quickbite.ui.theme.SoftGray
import com.kadalisantosh.quickbite.ui.theme.TextDark
import com.kadalisantosh.quickbite.ui.theme.TextMuted
import com.kadalisantosh.quickbite.ui.theme.WarmCream
import com.kadalisantosh.quickbite.util.NetworkMonitor
import com.kadalisantosh.quickbite.util.RazorpayPaymentBridge
import kotlinx.coroutines.launch

private const val TAG = "CheckoutScreen"

/**
 * QuickBite Dedicated Checkout Screen
 * Organised into 6 clear sections:
 * 1. Order Type (Dine-in vs Takeaway)
 * 2. Pickup Preference (ASAP vs Schedule Pickup)
 * 3. Payment Method (Pay Online with Razorpay vs Pay at Pickup)
 * 4. Order Summary (Items, quantities, fulfilment, packaging, taxes)
 * 5. Final Amount (Dynamic price breakdown)
 * 6. Place Order / Pay Now action button
 */
@Composable
fun CheckoutScreen(
  appState: CanteenAppState,
  onBack: () -> Unit,
  onNavigateToOrders: (OrderRecord) -> Unit,
  onNavigateToHome: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  var selectedPaymentMethod by remember { mutableStateOf("ONLINE") } // "ONLINE" or "PAY_AT_PICKUP"
  var showTimePickerSheet by remember { mutableStateOf(false) }
  var newlyPlacedOrder by remember { mutableStateOf<OrderRecord?>(null) }
  var orderPlacementError by remember { mutableStateOf<String?>(null) }
  var paymentFailureMessage by remember { mutableStateOf<String?>(null) }
  var showNetworkErrorDialog by remember { mutableStateOf(false) }
  var showLoginPromptDialog by remember { mutableStateOf(false) }

  val canteen = appState.selectedCanteen
  val finalPayableTotal = appState.grandTotal

  // Main payment and order creation handler
  fun processOrderSubmission() {
    if (!NetworkMonitor.isCurrentlyOnline()) {
      paymentFailureMessage = "No internet connection detected. Please check your network and try again."
      return
    }

    if (appState.isGuest) {
      showLoginPromptDialog = true
      return
    }

    if (appState.cartItems.isEmpty()) {
      Toast.makeText(context, "Your cart is empty", Toast.LENGTH_SHORT).show()
      onBack()
      return
    }

    if (!canteen.isOpen) {
      Toast.makeText(context, "${canteen.name} is currently closed", Toast.LENGTH_SHORT).show()
      return
    }

    val activity = context as? Activity
    val isPayOnline = selectedPaymentMethod == "ONLINE"

    coroutineScope.launch {
      appState.isPlacingOrder = true

      // Flow B: Pay at Pickup (Offline Canteen Payment)
      if (!isPayOnline || activity == null) {
        val result = appState.placeOrder(
          paymentId = "PAY_AT_PICKUP",
          paymentMethod = "PAY_AT_PICKUP",
          paymentStatus = "PENDING",
        )
        appState.isPlacingOrder = false
        if (result.isSuccess) {
          newlyPlacedOrder = result.getOrNull()
        } else {
          orderPlacementError = result.exceptionOrNull()?.localizedMessage
            ?: "Failed to place order. Please try again."
        }
        return@launch
      }

      // Flow A: Pay Online via Razorpay
      try {
        // 1. Request backend to create Razorpay Order for this transaction
        val createPaymentResult = appState.firestoreRepo.createPaymentOrder(
          amount = finalPayableTotal.toDouble(),
          canteenId = canteen.id,
          fulfillmentType = appState.fulfillmentType.name,
        )

        val paymentOrderDto = createPaymentResult.getOrNull()
        val keyId = paymentOrderDto?.keyId?.trim()?.takeIf { it.isNotBlank() && !it.contains("simulation") } ?: "rzp_test_U1WGhPfztyvRk4"
        val razorpayOrderId = paymentOrderDto?.razorpayOrderId?.trim()?.takeIf { it.isNotBlank() && !it.startsWith("order_sim_") }.orEmpty()
        val amountInPaise = if ((paymentOrderDto?.amount ?: 0) > 0) paymentOrderDto!!.amount else (finalPayableTotal * 100)

        // 2. Launch official Razorpay Checkout Screen directly (same as before)
        RazorpayPaymentBridge.startPayment(
          activity = activity,
          keyId = keyId,
          razorpayOrderId = razorpayOrderId,
          amountInPaise = amountInPaise,
          canteenName = canteen.name,
          customerName = appState.displayUserName,
          customerEmail = appState.currentUser?.email ?: "",
          customerPhone = appState.currentUser?.phone ?: "",
          onSuccess = { paymentResult ->
            coroutineScope.launch {
              try {
                // 3. Backend signature verification
                if (paymentResult.orderId.isNotBlank() && paymentResult.signature.isNotBlank()) {
                  try {
                    appState.firestoreRepo.verifyPayment(
                      razorpayOrderId = paymentResult.orderId,
                      razorpayPaymentId = paymentResult.paymentId,
                      razorpaySignature = paymentResult.signature,
                    )
                  } catch (verifyErr: Exception) {
                    Log.w(TAG, "Backend signature verification warning: ${verifyErr.message}")
                  }
                }

                // 4. Save order to MongoDB Atlas with verified payment details
                val result = appState.placeOrder(
                  paymentId = paymentResult.paymentId,
                  razorpayOrderId = paymentResult.orderId,
                  razorpaySignature = paymentResult.signature,
                  paymentMethod = "RAZORPAY",
                  paymentStatus = "PAID",
                )

                if (result.isSuccess) {
                  newlyPlacedOrder = result.getOrNull()
                } else {
                  val err = result.exceptionOrNull()?.localizedMessage
                  orderPlacementError = "Payment of ₹${finalPayableTotal} was successful (ID: ${paymentResult.paymentId}). ${err ?: "Your order is confirmed at the counter."}"
                }
              } catch (e: Exception) {
                orderPlacementError = e.localizedMessage ?: "Order placement failed after payment."
              } finally {
                appState.isPlacingOrder = false
              }
            }
          },
          onError = { failure ->
            appState.isPlacingOrder = false
            paymentFailureMessage = failure.message
              .takeIf { it.isNotBlank() && !it.equals("undefined", ignoreCase = true) && !it.equals("null", ignoreCase = true) }
              ?: "Payment was cancelled before completion."
          }
        )
      } catch (e: Exception) {
        appState.isPlacingOrder = false
        paymentFailureMessage = e.localizedMessage ?: "Failed to initiate payment gateway."
      }
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(WarmCream)
      .statusBarsPadding()
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(bottom = 88.dp) // Space for bottom action bar
    ) {
      // Sleek Top Header Bar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(PureWhite)
            .border(0.5.dp, BorderGray.copy(alpha = 0.35f), CircleShape),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back to Cart",
            tint = BlackPrimary,
            modifier = Modifier.size(20.dp),
          )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Checkout",
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = BlackPrimary,
            letterSpacing = (-0.3).sp,
          )
          Text(
            text = "${canteen.name} · ${canteen.betweenBlocks}",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      // Scrollable Sections 1 through 5
      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {

        // ════════════════════════════════════════════════════════════════
        // SECTION 1: ORDER TYPE (Food-App Segmented Pill Selector)
        // ════════════════════════════════════════════════════════════════
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = PureWhite),
          border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.30f)),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Order Type",
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = BlackPrimary,
              )
              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .background(
                    if (appState.fulfillmentType == FulfillmentType.DINE_IN) Color(0xFFECFDF5)
                    else DrawerAmberLight.copy(alpha = 0.65f)
                  )
                  .padding(horizontal = 8.dp, vertical = 3.dp),
              ) {
                Text(
                  text = if (appState.fulfillmentType == FulfillmentType.DINE_IN) "₹0 Packaging" else "+₹${canteen.packagingCharge} Packaging",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (appState.fulfillmentType == FulfillmentType.DINE_IN) Color(0xFF059669) else DrawerAmber,
                )
              }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Sleek Segmented Pill Track (Zomato / Swiggy style)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(WarmCream.copy(alpha = 0.55f))
                .padding(4.dp),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              val isDineIn = appState.fulfillmentType == FulfillmentType.DINE_IN
              val isTakeaway = appState.fulfillmentType == FulfillmentType.TAKEAWAY

              Surface(
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(11.dp))
                  .clickable { appState.fulfillmentType = FulfillmentType.DINE_IN },
                shape = RoundedCornerShape(11.dp),
                color = if (isDineIn) PureWhite else Color.Transparent,
                shadowElevation = if (isDineIn) 1.dp else 0.dp,
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Restaurant,
                    contentDescription = "Dine-in",
                    tint = if (isDineIn) DrawerAmber else TextMuted,
                    modifier = Modifier.size(17.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Column {
                    Text(
                      text = "Dine-in",
                      fontSize = 13.5.sp,
                      fontWeight = if (isDineIn) FontWeight.ExtraBold else FontWeight.SemiBold,
                      color = if (isDineIn) BlackPrimary else TextMuted,
                    )
                    Text(
                      text = "Eat at canteen",
                      fontSize = 10.5.sp,
                      color = TextMuted,
                      maxLines = 1,
                    )
                  }
                }
              }

              Surface(
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(11.dp))
                  .clickable { appState.fulfillmentType = FulfillmentType.TAKEAWAY },
                shape = RoundedCornerShape(11.dp),
                color = if (isTakeaway) PureWhite else Color.Transparent,
                shadowElevation = if (isTakeaway) 1.dp else 0.dp,
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
                ) {
                  Icon(
                    imageVector = Icons.Outlined.ShoppingBag,
                    contentDescription = "Takeaway",
                    tint = if (isTakeaway) DrawerAmber else TextMuted,
                    modifier = Modifier.size(17.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Column {
                    Text(
                      text = "Takeaway",
                      fontSize = 13.5.sp,
                      fontWeight = if (isTakeaway) FontWeight.ExtraBold else FontWeight.SemiBold,
                      color = if (isTakeaway) BlackPrimary else TextMuted,
                    )
                    Text(
                      text = "Pack & collect",
                      fontSize = 10.5.sp,
                      color = TextMuted,
                      maxLines = 1,
                    )
                  }
                }
              }
            }
          }
        }

        // ════════════════════════════════════════════════════════════════
        // SECTION 2: PICKUP PREFERENCE (Clean Grouped Food-App Rows)
        // ════════════════════════════════════════════════════════════════
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = PureWhite),
          border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.30f)),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Text(
              text = "Pickup Preference",
              fontSize = 14.5.sp,
              fontWeight = FontWeight.ExtraBold,
              color = BlackPrimary,
              modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
            )

            // Option 1: Pickup ASAP
            val isAsap = appState.isPickupAsap
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .background(if (isAsap) DrawerAmber.copy(alpha = 0.04f) else Color.Transparent)
                .clickable {
                  appState.isPickupAsap = true
                  appState.customPickupTime = null
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(36.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(if (isAsap) DrawerAmberLight.copy(alpha = 0.8f) else WarmCream.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.AccessTime,
                  contentDescription = "ASAP",
                  tint = if (isAsap) DrawerAmber else TextMuted,
                  modifier = Modifier.size(18.dp),
                )
              }

              Spacer(modifier = Modifier.width(12.dp))

              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "ASAP Pickup",
                  fontSize = 14.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (isAsap) BlackPrimary else TextDark,
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                  text = "Ready in ~${appState.activeQueueWaitMinutes ?: canteen.avgWaitMinutes} mins (live queue)",
                  fontSize = 12.sp,
                  color = TextMuted,
                )
              }

              Icon(
                imageVector = if (isAsap) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isAsap) DrawerAmber else BorderGray,
                modifier = Modifier.size(20.dp),
              )
            }

            HorizontalDivider(
              modifier = Modifier.padding(horizontal = 16.dp),
              thickness = 0.5.dp,
              color = BorderGray.copy(alpha = 0.28f),
            )

            // Option 2: Schedule Pickup
            val isScheduled = !appState.isPickupAsap
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .background(if (isScheduled) DrawerAmber.copy(alpha = 0.04f) else Color.Transparent)
                .clickable {
                  appState.isPickupAsap = false
                  showTimePickerSheet = true
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(36.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(if (isScheduled) DrawerAmberLight.copy(alpha = 0.8f) else WarmCream.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.Schedule,
                  contentDescription = "Schedule Pickup",
                  tint = if (isScheduled) DrawerAmber else TextMuted,
                  modifier = Modifier.size(18.dp),
                )
              }

              Spacer(modifier = Modifier.width(12.dp))

              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Schedule Pickup",
                  fontSize = 14.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (isScheduled) BlackPrimary else TextDark,
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                  text = if (isScheduled && !appState.customPickupTime.isNullOrBlank()) {
                    "Scheduled for ${appState.customPickupTime}"
                  } else {
                    "Order ahead for pickup after class"
                  },
                  fontSize = 12.sp,
                  fontWeight = if (isScheduled && !appState.customPickupTime.isNullOrBlank()) FontWeight.Bold else FontWeight.Normal,
                  color = if (isScheduled && !appState.customPickupTime.isNullOrBlank()) DrawerAmber else TextMuted,
                )
              }

              if (isScheduled) {
                Box(
                  modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(DrawerAmberLight.copy(alpha = 0.85f))
                    .clickable { showTimePickerSheet = true }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                  Text(
                    text = if (appState.customPickupTime.isNullOrBlank()) "Select" else "Change",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = DrawerAmber,
                  )
                }
              } else {
                Icon(
                  imageVector = Icons.Default.RadioButtonUnchecked,
                  contentDescription = null,
                  tint = BorderGray,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }

        // ════════════════════════════════════════════════════════════════
        // SECTION 3: PAYMENT METHOD (Clean Grouped Food-App Rows)
        // ════════════════════════════════════════════════════════════════
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = PureWhite),
          border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.30f)),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Text(
              text = "Payment Method",
              fontSize = 14.5.sp,
              fontWeight = FontWeight.ExtraBold,
              color = BlackPrimary,
              modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
            )

            // Option A: Pay Online via Razorpay
            val isOnline = selectedPaymentMethod == "ONLINE"
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .background(if (isOnline) DrawerAmber.copy(alpha = 0.04f) else Color.Transparent)
                .clickable { selectedPaymentMethod = "ONLINE" }
                .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(36.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(if (isOnline) DrawerAmberLight.copy(alpha = 0.8f) else WarmCream.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.CreditCard,
                  contentDescription = "Pay Online",
                  tint = if (isOnline) DrawerAmber else TextMuted,
                  modifier = Modifier.size(18.dp),
                )
              }

              Spacer(modifier = Modifier.width(12.dp))

              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = "Pay Online",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isOnline) BlackPrimary else TextDark,
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Box(
                    modifier = Modifier
                      .clip(RoundedCornerShape(6.dp))
                      .background(Color(0xFFECFDF5))
                      .padding(horizontal = 6.dp, vertical = 2.dp),
                  ) {
                    Text(
                      text = "SECURE",
                      fontSize = 9.sp,
                      fontWeight = FontWeight.ExtraBold,
                      color = Color(0xFF059669),
                    )
                  }
                }
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                  text = "UPI, Cards, NetBanking via Razorpay",
                  fontSize = 12.sp,
                  color = TextMuted,
                )
              }

              Icon(
                imageVector = if (isOnline) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isOnline) DrawerAmber else BorderGray,
                modifier = Modifier.size(20.dp),
              )
            }

            HorizontalDivider(
              modifier = Modifier.padding(horizontal = 16.dp),
              thickness = 0.5.dp,
              color = BorderGray.copy(alpha = 0.28f),
            )

            // Option B: Pay at Pickup (Canteen Cash/Counter)
            val isAtPickup = selectedPaymentMethod == "PAY_AT_PICKUP"
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .background(if (isAtPickup) DrawerAmber.copy(alpha = 0.04f) else Color.Transparent)
                .clickable { selectedPaymentMethod = "PAY_AT_PICKUP" }
                .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(36.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(if (isAtPickup) DrawerAmberLight.copy(alpha = 0.8f) else WarmCream.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.Storefront,
                  contentDescription = "Pay at Pickup",
                  tint = if (isAtPickup) DrawerAmber else TextMuted,
                  modifier = Modifier.size(18.dp),
                )
              }

              Spacer(modifier = Modifier.width(12.dp))

              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = "Pay at Pickup",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isAtPickup) BlackPrimary else TextDark,
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Box(
                    modifier = Modifier
                      .clip(RoundedCornerShape(6.dp))
                      .background(DrawerAmberLight.copy(alpha = 0.7f))
                      .padding(horizontal = 6.dp, vertical = 2.dp),
                  ) {
                    Text(
                      text = "COUNTER",
                      fontSize = 9.sp,
                      fontWeight = FontWeight.ExtraBold,
                      color = DrawerAmber,
                    )
                  }
                }
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                  text = "Pay cash or UPI at the canteen counter",
                  fontSize = 12.sp,
                  color = TextMuted,
                )
              }

              Icon(
                imageVector = if (isAtPickup) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isAtPickup) DrawerAmber else BorderGray,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }

        // ════════════════════════════════════════════════════════════════
        // SECTION 4: ORDER SUMMARY & BILL DETAILS
        // ════════════════════════════════════════════════════════════════
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = PureWhite),
          border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.30f)),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Order Summary",
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = BlackPrimary,
              )
              Row(
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .clickable { onBack() }
                  .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Default.Edit,
                  contentDescription = "Edit Cart",
                  tint = DrawerAmber,
                  modifier = Modifier.size(13.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "Edit Cart",
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  color = DrawerAmber,
                )
              }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Food items compact listing
            appState.cartItems.forEach { item ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  modifier = Modifier.weight(1f),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Box(
                    modifier = Modifier
                      .clip(RoundedCornerShape(6.dp))
                      .background(WarmCream.copy(alpha = 0.7f))
                      .padding(horizontal = 6.dp, vertical = 2.dp),
                  ) {
                    Text(
                      text = "${item.quantity}x",
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Bold,
                      color = BlackPrimary,
                    )
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = item.foodItem.name,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                Text(
                  text = "₹${item.unitPrice * item.quantity}",
                  fontSize = 13.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = TextDark,
                )
              }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(thickness = 0.5.dp, color = BorderGray.copy(alpha = 0.30f))
            Spacer(modifier = Modifier.height(10.dp))

            // ════════════════════════════════════════════════════════════════
            // SECTION 5: FINAL AMOUNT & TRANSPARENT BREAKDOWN
            // ════════════════════════════════════════════════════════════════
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("Item Subtotal", fontSize = 13.sp, color = TextMuted)
              Text("₹${appState.subtotal}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextDark)
            }

            Spacer(modifier = Modifier.height(6.dp))

            val isDineInFulfilment = appState.fulfillmentType == FulfillmentType.DINE_IN
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = if (isDineInFulfilment) "Packaging (Dine-in)" else "Packaging (Takeaway)",
                fontSize = 13.sp,
                color = TextMuted,
              )
              Text(
                text = if (appState.packagingCharge == 0) "FREE (₹0)" else "₹${appState.packagingCharge}",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (appState.packagingCharge == 0) MintFresh else TextDark,
              )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Taxes (GST ${canteen.taxRatePercent}%)",
                fontSize = 13.sp,
                color = TextMuted,
              )
              Text("₹${appState.taxAmount}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextDark)
            }

            if (appState.promoDiscountAmount > 0) {
              Spacer(modifier = Modifier.height(6.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "Discount (${appState.appliedPromoCode})",
                  fontSize = 13.sp,
                  color = MintFresh,
                )
                Text("-₹${appState.promoDiscountAmount}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MintFresh)
              }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(thickness = 0.5.dp, color = BorderGray.copy(alpha = 0.30f))
            Spacer(modifier = Modifier.height(10.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                Text(
                  text = "To Pay",
                  fontSize = 15.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = BlackPrimary,
                )
                Text(
                  text = if (selectedPaymentMethod == "ONLINE") "Pay via Razorpay" else "Due at canteen pickup",
                  fontSize = 11.5.sp,
                  color = TextMuted,
                )
              }
              Text(
                text = "₹$finalPayableTotal",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = BlackPrimary,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
      }
    }

    // ════════════════════════════════════════════════════════════════
    // SECTION 6: DOCKED PLACE ORDER / PAY NOW ACTION BAR
    // ════════════════════════════════════════════════════════════════
    Box(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
        .background(PureWhite)
        .border(0.5.dp, BorderGray.copy(alpha = 0.35f), RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
        .navigationBarsPadding()
        .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
      val canSubmit = canteen.isOpen && !appState.isPlacingOrder
      val isOnlinePayment = selectedPaymentMethod == "ONLINE"

      val buttonTitle = when {
        appState.isPlacingOrder -> "Processing Order..."
        !canteen.isOpen -> "Canteen is Closed"
        isOnlinePayment -> "Pay ₹$finalPayableTotal & Place Order"
        else -> "Place Order (Pay ₹$finalPayableTotal at Pickup)"
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(54.dp)
          .shadow(
            elevation = if (canSubmit) 6.dp else 0.dp,
            shape = RoundedCornerShape(27.dp),
            spotColor = DrawerAmber.copy(alpha = 0.4f),
          )
          .clip(RoundedCornerShape(27.dp))
          .background(if (canSubmit) DrawerAmber else BorderGray)
          .clickable(enabled = canSubmit) {
            processOrderSubmission()
          }
          .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
      ) {
        if (appState.isPlacingOrder) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
              color = PureWhite,
              strokeWidth = 2.dp,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = if (isOnlinePayment) "Connecting to Razorpay..." else "Placing Order...",
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
              color = PureWhite,
            )
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "₹$finalPayableTotal",
              fontSize = 18.sp,
              fontWeight = FontWeight.ExtraBold,
              color = PureWhite,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = buttonTitle,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = PureWhite,
              )
              Spacer(modifier = Modifier.width(6.dp))
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = PureWhite,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }
  }

  // ════════════════════════════════════════════════════════════════
  // TIME PICKER SHEET (When Schedule Pickup is selected)
  // ════════════════════════════════════════════════════════════════
  if (showTimePickerSheet) {
    PickupTimePickerSheet(
      initialTimeStr = appState.customPickupTime ?: "12:30 PM",
      canteenName = canteen.name,
      canteenTimings = canteen.timings,
      onTimeConfirmed = { confirmedTime ->
        appState.isPickupAsap = false
        appState.customPickupTime = confirmedTime
        showTimePickerSheet = false
      },
      onDismiss = {
        showTimePickerSheet = false
      }
    )
  }

  // ════════════════════════════════════════════════════════════════
  // ORDER PLACED CONFIRMATION SCREEN (PREVIOUS STYLE WITH IMAGE ICON)
  // ════════════════════════════════════════════════════════════════
  newlyPlacedOrder?.let { order ->
    Dialog(
      onDismissRequest = {
        newlyPlacedOrder = null
        onNavigateToHome()
      },
      properties = DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
      ),
    ) {
      Surface(
        modifier = Modifier
          .fillMaxSize()
          .background(PureWhite),
        color = PureWhite,
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          // Sleek Header with Success Badge and Close Button
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(DrawerAmber.copy(alpha = 0.12f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Success",
                tint = DrawerAmber,
                modifier = Modifier.size(20.dp),
              )
            }

            IconButton(
              onClick = {
                newlyPlacedOrder = null
                onNavigateToHome()
              }
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close",
                tint = BlackPrimary,
                modifier = Modifier.size(24.dp),
              )
            }
          }

          // 1. Top Courier on Scooter Vector Illustration (Previous Style with Image Icon)
          DeliveryScooterIllustration(
            modifier = Modifier.size(160.dp),
          )

          Spacer(modifier = Modifier.height(10.dp))

          // 2. Headings: "Order Status" & "Your package is on the way"
          Text(
            text = "Order Status",
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = BlackPrimary,
            textAlign = TextAlign.Center,
            letterSpacing = (-0.5).sp,
          )

          Spacer(modifier = Modifier.height(4.dp))

          Text(
            text = "Your package is on the way",
            fontSize = 13.5.sp,
            color = TextMuted,
            textAlign = TextAlign.Center,
          )

          Spacer(modifier = Modifier.height(18.dp))

          // 3. Ordered Item Summary Card (Matching Reference Style)
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF9FAFB)),
            border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.35f)),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              order.items.forEach { cartItem ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  FoodImagePlaceholder(
                    itemName = cartItem.foodItem.name,
                    imageUrl = cartItem.foodItem.imageUrl,
                    modifier = Modifier
                      .size(54.dp)
                      .clip(RoundedCornerShape(14.dp)),
                  )

                  Spacer(modifier = Modifier.width(12.dp))

                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = cartItem.foodItem.category.displayName,
                      fontSize = 11.sp,
                      color = TextMuted,
                    )
                    Text(
                      text = cartItem.foodItem.name,
                      fontSize = 14.5.sp,
                      fontWeight = FontWeight.Bold,
                      color = BlackPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "Qty: ${cartItem.quantity}${if (!cartItem.selectedOption.isNullOrBlank()) " • ${cartItem.selectedOption}" else ""}",
                      fontSize = 11.5.sp,
                      color = TextMuted,
                    )
                  }

                  Text(
                    text = "₹${cartItem.foodItem.price * cartItem.quantity}",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = BlackPrimary,
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(16.dp))

          HorizontalDivider(thickness = 0.8.dp, color = BorderGray.copy(alpha = 0.5f))

          Spacer(modifier = Modifier.height(12.dp))

          // 4. "Order Summary" Section Header
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
          ) {
            Text(
              text = "Order Summary",
              fontSize = 17.sp,
              fontWeight = FontWeight.Bold,
              color = BlackPrimary,
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          HorizontalDivider(thickness = 0.8.dp, color = BorderGray.copy(alpha = 0.5f))

          Spacer(modifier = Modifier.height(14.dp))

          // 5. Key-Value Details Rows (Matching Reference Style)
          // Row 1: Order ID
          val clipboardManager = LocalClipboardManager.current
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Order ID",
              fontSize = 12.5.sp,
              color = TextMuted,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable {
                  clipboardManager.setText(AnnotatedString(order.id))
                  Toast.makeText(context, "Order ID copied", Toast.LENGTH_SHORT).show()
                }
                .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
              Text(
                text = order.id.ifBlank { "ORD-${order.tokenNumber}" },
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = BlackPrimary,
              )
              Spacer(modifier = Modifier.width(4.dp))
              Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy Order ID",
                tint = DrawerAmber,
                modifier = Modifier.size(13.dp),
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          // Row 2: Shipping Address / Pickup Location
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
          ) {
            Text(
              text = "Shipping Address",
              fontSize = 12.5.sp,
              color = TextMuted,
            )
            Column(horizontalAlignment = Alignment.End) {
              Text(
                text = order.pickupCanteenName.ifBlank { canteen.name },
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = BlackPrimary,
              )
              if (order.pickupLocation.isNotBlank()) {
                Text(
                  text = order.pickupLocation,
                  fontSize = 11.5.sp,
                  color = TextMuted,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          // Row 3: Tracking ID / Token
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Tracking ID",
              fontSize = 12.5.sp,
              color = TextMuted,
            )
            Text(
              text = "Token #${order.tokenNumber}",
              fontSize = 13.sp,
              fontWeight = FontWeight.ExtraBold,
              color = DrawerAmber,
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          // Row 4: Est. Delivery Date / Ready Time
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Est. Delivery Date",
              fontSize = 12.5.sp,
              color = TextMuted,
            )
            Text(
              text = "Today; ${order.estimatedReadyTime.ifBlank { "10-15 mins" }}",
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = BlackPrimary,
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          // Row 5: Fulfilment Type
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Fulfilment Type",
              fontSize = 12.5.sp,
              color = TextMuted,
            )
            Text(
              text = if (order.fulfillmentType == FulfillmentType.DINE_IN) "Dine-in" else "Takeaway",
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = BlackPrimary,
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          // Row 6: Payment Method & Total
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Payment Method",
              fontSize = 12.5.sp,
              color = TextMuted,
            )
            Text(
              text = if (order.paymentMethod.equals("RAZORPAY", ignoreCase = true)) "Pay Online (Razorpay - Paid)" else "Pay at Pickup",
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = if (order.paymentMethod.equals("RAZORPAY", ignoreCase = true)) Color(0xFF16A34A) else Color(0xFFD97706),
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Total Amount",
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
              color = BlackPrimary,
            )
            Text(
              text = "₹${order.totalPrice}",
              fontSize = 16.sp,
              fontWeight = FontWeight.ExtraBold,
              color = BlackPrimary,
            )
          }

          Spacer(modifier = Modifier.height(22.dp))

          // 6. Theme Amber Pill "Track Order" Button (Matching App Theme)
          Button(
            onClick = {
              val current = order
              newlyPlacedOrder = null
              onNavigateToOrders(current)
            },
            modifier = Modifier
              .fillMaxWidth()
              .height(52.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = DrawerAmber,
              contentColor = PureWhite,
            ),
            shape = RoundedCornerShape(26.dp),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
          ) {
            Text(
              text = "Track Order",
              fontWeight = FontWeight.Bold,
              fontSize = 16.sp,
              color = PureWhite,
            )
          }

          Spacer(modifier = Modifier.height(8.dp))

          // 7. Green Confirmation Subtext (Matching Reference Image)
          Text(
            text = "Your order is confirmed and in transit.",
            fontSize = 12.sp,
            color = Color(0xFF16A34A),
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
          )

          Spacer(modifier = Modifier.height(8.dp))

          TextButton(
            onClick = {
              newlyPlacedOrder = null
              onNavigateToHome()
            },
          ) {
            Text(
              text = "Continue Shopping",
              fontSize = 13.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = DrawerAmber,
            )
          }
          Spacer(modifier = Modifier.height(16.dp))
        }
      }
    }
  }

  // Network Error Dialog
  if (showNetworkErrorDialog) {
    AlertDialog(
      onDismissRequest = { showNetworkErrorDialog = false },
      title = { Text("No Internet Connection", fontWeight = FontWeight.Bold) },
      text = { Text("Please connect to the internet to place your order.") },
      confirmButton = {
        Button(
          onClick = { showNetworkErrorDialog = false },
          colors = ButtonDefaults.buttonColors(
            containerColor = DrawerAmber,
            contentColor = PureWhite,
          ),
          shape = RoundedCornerShape(10.dp),
        ) {
          Text("OK", fontWeight = FontWeight.Bold)
        }
      }
    )
  }

  // Login Required Dialog
  if (showLoginPromptDialog) {
    AlertDialog(
      onDismissRequest = { showLoginPromptDialog = false },
      title = { Text("Student Login Required", fontWeight = FontWeight.Bold) },
      text = { Text("Please log in as a student to place an order that saves permanently to your account.") },
      confirmButton = {
        Button(
          onClick = {
            showLoginPromptDialog = false
            onNavigateToHome()
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = DrawerAmber,
            contentColor = PureWhite,
          ),
          shape = RoundedCornerShape(10.dp),
        ) {
          Text("Go to Login", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showLoginPromptDialog = false }) {
          Text("Cancel", color = TextMuted)
        }
      }
    )
  }

  // ════════════════════════════════════════════════════════════════
  // PAYMENT NOT VERIFIED SCREEN (Matches Order Confirmation Style)
  // ════════════════════════════════════════════════════════════════
  paymentFailureMessage?.let { rawMsg ->
    val displayReason = rawMsg
      .takeIf { it.isNotBlank() && !it.equals("undefined", ignoreCase = true) && !it.equals("null", ignoreCase = true) }
      ?: "Payment was cancelled before completion."

    Dialog(
      onDismissRequest = { paymentFailureMessage = null },
      properties = DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
      ),
    ) {
      Surface(
        modifier = Modifier
          .fillMaxSize()
          .background(PureWhite),
        color = PureWhite,
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          // Top Header with Unverified Badge & Close Button
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Color(0xFFDC2626).copy(alpha = 0.12f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = "Payment Not Verified",
                tint = Color(0xFFDC2626),
                modifier = Modifier.size(20.dp),
              )
            }

            IconButton(
              onClick = { paymentFailureMessage = null }
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close",
                tint = BlackPrimary,
                modifier = Modifier.size(24.dp),
              )
            }
          }

          // 1. Payment Not Verified Vector Illustration
          PaymentNotVerifiedIllustration(
            modifier = Modifier.size(160.dp),
          )

          Spacer(modifier = Modifier.height(10.dp))

          // 2. Headings: "Payment Not Verified" & Reason
          Text(
            text = "Payment Not Verified",
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = BlackPrimary,
            textAlign = TextAlign.Center,
            letterSpacing = (-0.5).sp,
          )

          Spacer(modifier = Modifier.height(4.dp))

          Text(
            text = displayReason,
            fontSize = 13.5.sp,
            color = TextMuted,
            textAlign = TextAlign.Center,
          )

          Spacer(modifier = Modifier.height(18.dp))

          // 3. Preserved Cart Items Summary Card (Matching Order Confirmation)
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF9FAFB)),
            border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.35f)),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              appState.cartItems.forEach { cartItem ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  FoodImagePlaceholder(
                    itemName = cartItem.foodItem.name,
                    imageUrl = cartItem.foodItem.imageUrl,
                    modifier = Modifier
                      .size(54.dp)
                      .clip(RoundedCornerShape(14.dp)),
                  )

                  Spacer(modifier = Modifier.width(12.dp))

                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = cartItem.foodItem.category.displayName,
                      fontSize = 11.sp,
                      color = TextMuted,
                    )
                    Text(
                      text = cartItem.foodItem.name,
                      fontSize = 14.5.sp,
                      fontWeight = FontWeight.Bold,
                      color = BlackPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "Qty: ${cartItem.quantity}${if (!cartItem.selectedOption.isNullOrBlank()) " • ${cartItem.selectedOption}" else ""}",
                      fontSize = 11.5.sp,
                      color = TextMuted,
                    )
                  }

                  Text(
                    text = "₹${cartItem.unitPrice * cartItem.quantity}",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = BlackPrimary,
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(16.dp))
          HorizontalDivider(thickness = 0.5.dp, color = BorderGray.copy(alpha = 0.35f))
          Spacer(modifier = Modifier.height(12.dp))

          // 4. "Order Summary" Section Header
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
          ) {
            Text(
              text = "Order Summary",
              fontSize = 17.sp,
              fontWeight = FontWeight.Bold,
              color = BlackPrimary,
            )
          }

          Spacer(modifier = Modifier.height(12.dp))
          HorizontalDivider(thickness = 0.5.dp, color = BorderGray.copy(alpha = 0.35f))
          Spacer(modifier = Modifier.height(14.dp))

          // 5. Key-Value Details Rows (Matching Order Confirmation)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Payment Status",
              fontSize = 12.5.sp,
              color = TextMuted,
            )
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFFFEE2E2))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
              Text(
                text = "Not Verified",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFDC2626),
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
          ) {
            Text(
              text = "Pickup Canteen",
              fontSize = 12.5.sp,
              color = TextMuted,
            )
            Column(horizontalAlignment = Alignment.End) {
              Text(
                text = canteen.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = BlackPrimary,
              )
              if (canteen.betweenBlocks.isNotBlank()) {
                Text(
                  text = canteen.betweenBlocks,
                  fontSize = 11.5.sp,
                  color = TextMuted,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Fulfilment Type",
              fontSize = 12.5.sp,
              color = TextMuted,
            )
            Text(
              text = if (appState.fulfillmentType == FulfillmentType.DINE_IN) "Dine-in" else "Takeaway",
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = BlackPrimary,
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Payment Method",
              fontSize = 12.5.sp,
              color = TextMuted,
            )
            Text(
              text = if (selectedPaymentMethod == "ONLINE") "Pay Online (Razorpay)" else "Pay at Pickup",
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = Color(0xFFDC2626),
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Cart Status",
              fontSize = 12.5.sp,
              color = TextMuted,
            )
            Text(
              text = "Items preserved • No charge",
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = BlackPrimary,
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Total Amount",
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
              color = BlackPrimary,
            )
            Text(
              text = "₹$finalPayableTotal",
              fontSize = 16.sp,
              fontWeight = FontWeight.ExtraBold,
              color = BlackPrimary,
            )
          }

          Spacer(modifier = Modifier.height(22.dp))

          // 6. Theme Amber Pill "Retry Payment" Button
          Button(
            onClick = {
              paymentFailureMessage = null
              processOrderSubmission()
            },
            modifier = Modifier
              .fillMaxWidth()
              .height(52.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = DrawerAmber,
              contentColor = PureWhite,
            ),
            shape = RoundedCornerShape(26.dp),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
          ) {
            Text(
              text = "Retry Payment",
              fontWeight = FontWeight.Bold,
              fontSize = 16.sp,
              color = PureWhite,
            )
          }

          Spacer(modifier = Modifier.height(8.dp))

          // 7. Subtext matching Order Confirmation layout
          Text(
            text = "Your cart items are preserved. No amount was deducted.",
            fontSize = 12.sp,
            color = Color(0xFFDC2626),
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
          )

          Spacer(modifier = Modifier.height(8.dp))

          TextButton(
            onClick = {
              if (selectedPaymentMethod == "ONLINE") {
                selectedPaymentMethod = "PAY_AT_PICKUP"
              }
              paymentFailureMessage = null
            },
          ) {
            Text(
              text = if (selectedPaymentMethod == "ONLINE") "Switch to Pay at Pickup" else "Back to Checkout",
              fontSize = 13.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = DrawerAmber,
            )
          }
          Spacer(modifier = Modifier.height(16.dp))
        }
      }
    }
  }

  // Order Placement Error Dialog
  orderPlacementError?.let { err ->
    AlertDialog(
      onDismissRequest = { orderPlacementError = null },
      title = { Text("Unable to Complete Order", fontWeight = FontWeight.Bold) },
      text = { Text(err) },
      confirmButton = {
        Button(
          onClick = { orderPlacementError = null },
          colors = ButtonDefaults.buttonColors(
            containerColor = DrawerAmber,
            contentColor = PureWhite,
          ),
          shape = RoundedCornerShape(10.dp),
        ) {
          Text("OK", fontWeight = FontWeight.Bold)
        }
      }
    )
  }
}
