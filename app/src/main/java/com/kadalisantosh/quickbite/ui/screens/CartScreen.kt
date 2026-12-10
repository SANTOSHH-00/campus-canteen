package com.kadalisantosh.quickbite.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kadalisantosh.quickbite.data.BottomNavTab
import com.kadalisantosh.quickbite.data.FoodItem
import com.kadalisantosh.quickbite.data.api.CartQueueItemRequestDto
import com.kadalisantosh.quickbite.data.api.CartQueueResponseDto
import com.kadalisantosh.quickbite.data.api.MongoRepository
import com.kadalisantosh.quickbite.data.api.WebSocketManager
import com.kadalisantosh.quickbite.data.api.formatUtcToLocalTime
import com.kadalisantosh.quickbite.ui.components.DiscoveryFoodCard
import com.kadalisantosh.quickbite.ui.components.FoodImagePlaceholder
import com.kadalisantosh.quickbite.ui.components.ModernEmptyCartIllustration
import com.kadalisantosh.quickbite.ui.state.CanteenAppState
import com.kadalisantosh.quickbite.ui.theme.BlackPrimary
import com.kadalisantosh.quickbite.ui.theme.BorderGray
import com.kadalisantosh.quickbite.ui.theme.CardSurface
import com.kadalisantosh.quickbite.ui.theme.DrawerAmber
import com.kadalisantosh.quickbite.ui.theme.MintFresh
import com.kadalisantosh.quickbite.ui.theme.PureWhite
import com.kadalisantosh.quickbite.ui.theme.SoftGray
import com.kadalisantosh.quickbite.ui.theme.TextDark
import com.kadalisantosh.quickbite.ui.theme.TextMuted
import com.kadalisantosh.quickbite.ui.theme.WarmCream
import kotlinx.coroutines.launch

/**
 * QuickBite Redesigned Cart Screen
 *
 * Requirements:
 * - Focus strictly on food items, quantities, removal, subtotal, charges indicator, and checkout action.
 * - Dine-in and Takeaway fulfilment selection has been moved to the dedicated Checkout screen.
 * - Modern, clean food-item cards without excessively bright borders or harsh outlines.
 * - Seamless checkout button that navigates directly to the dedicated Checkout screen.
 */
@Composable
fun CartScreen(
  appState: CanteenAppState,
  onNavigateToTab: (BottomNavTab) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val selectedCanteenId = appState.selectedCanteen.id
  var cartQueueData by remember { mutableStateOf<CartQueueResponseDto?>(null) }
  var couponCodeInput by remember { mutableStateOf("") }

  // Load and refresh kitchen queue metrics
  val refreshQueue: () -> Unit = {
    coroutineScope.launch {
      val itemsDto = appState.cartItems.map {
        CartQueueItemRequestDto(
          itemId = it.foodItem.id,
          name = it.foodItem.name,
          quantity = it.quantity,
        )
      }
      MongoRepository.getCartQueue(selectedCanteenId, itemsDto).onSuccess {
        cartQueueData = it
        appState.activeQueueWaitMinutes = it.estWaitMinutes
        val serverReadyTime = it.estimatedCompletionAt?.let { at -> formatUtcToLocalTime(at) }?.ifBlank { null }
          ?: it.estimatedCompletionTime.ifBlank { null }
        if (!serverReadyTime.isNullOrBlank()) {
          appState.serverEstimatedCompletionTime = serverReadyTime
        }
      }
    }
  }

  // Refresh queue data when cart items change
  LaunchedEffect(selectedCanteenId, appState.cartItems.size) {
    refreshQueue()
  }

  // WebSocket canteen queue live updates
  DisposableEffect(selectedCanteenId) {
    WebSocketManager.subscribe("canteen:$selectedCanteenId")
    onDispose {
      WebSocketManager.unsubscribe("canteen:$selectedCanteenId")
    }
  }

  LaunchedEffect(selectedCanteenId) {
    WebSocketManager.queueUpdates.collect { canteenId ->
      if (canteenId.isBlank() || canteenId == selectedCanteenId) {
        refreshQueue()
      }
    }
  }

  val cartListState = rememberLazyListState()

  LaunchedEffect(Unit) {
    appState.isBottomBarVisible = true
  }

  val canteen = appState.selectedCanteen
  val isCanteenOpen = canteen.isOpen
  val currentSubtotal = appState.subtotal
  val estimatedTax = appState.taxAmount
  val promoDiscount = appState.promoDiscountAmount
  val estimatedTotal = (currentSubtotal + estimatedTax - promoDiscount).coerceAtLeast(0)

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(WarmCream)
      .statusBarsPadding()
  ) {
    if (appState.cartItems.isEmpty()) {
      // ════════════════════════════════════════════════════════════════
      // EMPTY CART STATE
      // ════════════════════════════════════════════════════════════════
      val suggestedItems = remember(canteen.allItems, canteen.id) {
        canteen.allItems.filter { it.isAvailable }.sortedByDescending { it.rating ?: 4.5 }
      }
      val recentlyViewed = remember(appState.recentlyViewedItems) {
        appState.recentlyViewedItems.toList()
      }
      val recentlyOrderedItems = remember(appState.orders, canteen.allItems, appState.allKnownFoodItems) {
        val distinctItems = mutableListOf<FoodItem>()
        val seenIds = mutableSetOf<String>()
        for (order in appState.orders) {
          for (cartItem in order.items) {
            val food = cartItem.foodItem
            if (seenIds.add(food.id)) {
              val resolved = canteen.allItems.find { it.id == food.id }
                ?: appState.allKnownFoodItems[food.id]?.first
                ?: food
              distinctItems.add(resolved)
            }
          }
        }
        distinctItems
      }
      val favoriteItems = remember(appState.favoriteItemIds, canteen.allItems, appState.allKnownFoodItems) {
        appState.favoriteItemIds.mapNotNull { id ->
          canteen.allItems.find { it.id == id } ?: appState.allKnownFoodItems[id]?.first
        }
      }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        item(key = "empty_cart_header") {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
          ) {
            Text(
              text = "Cart",
              fontSize = 25.sp,
              fontWeight = FontWeight.ExtraBold,
              color = BlackPrimary,
              letterSpacing = (-0.5).sp,
            )
          }
        }

        item(key = "empty_cart_illustration") {
          Spacer(modifier = Modifier.height(10.dp))
          ModernEmptyCartIllustration()
        }

        item(key = "empty_cart_text_action") {
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = "Your cart is feeling a little empty!",
            fontSize = 19.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = BlackPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Explore the menu and find something delicious to add to your next break.",
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = TextMuted,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp,
            modifier = Modifier.padding(horizontal = 32.dp),
          )
          Spacer(modifier = Modifier.height(18.dp))
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(14.dp))
              .background(BlackPrimary)
              .clickable { onNavigateToTab(BottomNavTab.MENU) }
              .padding(horizontal = 26.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "Explore Menu",
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
              color = PureWhite,
            )
          }

          Spacer(modifier = Modifier.height(10.dp))
          TextButton(
            onClick = { onNavigateToTab(BottomNavTab.ORDERS) },
          ) {
            Text(
              text = "View Previous Orders",
              fontSize = 13.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = DrawerAmber,
            )
          }
          Spacer(modifier = Modifier.height(20.dp))
        }

        if (suggestedItems.isNotEmpty()) {
          item(key = "section_suggested_for_you") {
            EmptyCartDiscoverySection(
              title = "Suggested For You",
              items = suggestedItems,
              onAddToCart = { item -> appState.addToCart(item) },
              onItemClick = { item -> appState.openFoodDetail(item) },
              onSeeAllClick = { onNavigateToTab(BottomNavTab.MENU) },
            )
            Spacer(modifier = Modifier.height(22.dp))
          }
        }

        if (recentlyViewed.isNotEmpty()) {
          item(key = "section_recently_viewed") {
            EmptyCartDiscoverySection(
              title = "Recently Viewed",
              items = recentlyViewed,
              onAddToCart = { item -> appState.addToCart(item) },
              onItemClick = { item -> appState.openFoodDetail(item) },
            )
            Spacer(modifier = Modifier.height(22.dp))
          }
        }

        if (recentlyOrderedItems.isNotEmpty()) {
          item(key = "section_recently_ordered") {
            EmptyCartDiscoverySection(
              title = "Recently Ordered",
              items = recentlyOrderedItems,
              onAddToCart = { item -> appState.addToCart(item) },
              onItemClick = { item -> appState.openFoodDetail(item) },
            )
            Spacer(modifier = Modifier.height(22.dp))
          }
        }

        if (favoriteItems.isNotEmpty()) {
          item(key = "section_your_favourites") {
            EmptyCartDiscoverySection(
              title = "Your Favourites",
              items = favoriteItems,
              onAddToCart = { item -> appState.addToCart(item) },
              onItemClick = { item -> appState.openFoodDetail(item) },
            )
            Spacer(modifier = Modifier.height(22.dp))
          }
        }
      }
    } else {
      // ════════════════════════════════════════════════════════════════
      // ACTIVE CART SCREEN WITH REDESIGNED FOOD CARDS
      // ════════════════════════════════════════════════════════════════
      LazyColumn(
        state = cartListState,
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 18.dp)
          .padding(bottom = 96.dp), // Space for docked checkout bar
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Cart Header & Location Pill
        item(key = "cart_header") {
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text(
                text = "Cart",
                fontSize = 25.sp,
                fontWeight = FontWeight.ExtraBold,
                color = BlackPrimary,
                letterSpacing = (-0.5).sp,
              )
              Text(
                text = "${appState.totalCartCount} ${if (appState.totalCartCount == 1) "item" else "items"} from ${canteen.name}",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = TextMuted,
              )
            }

            // Clear Cart Button
            Surface(
              modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable { appState.clearCart() },
              shape = CircleShape,
              color = PureWhite,
              border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.32f)),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Default.Close,
                  contentDescription = "Clear Cart",
                  tint = TextDark,
                  modifier = Modifier.size(17.dp),
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          // Canteen Location Indicator Pill
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(PureWhite)
              .border(0.8.dp, BorderGray.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
              .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("📍", fontSize = 12.sp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "${canteen.name} · ${canteen.betweenBlocks} (${canteen.floorInfo})",
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextDark,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          // Kitchen Live Queue Status Card
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.30f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Kitchen Live Queue",
                  fontSize = 13.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = TextDark,
                )
                Box(
                  modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFFF3F4F6))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                  Text(
                    text = "Live Sync",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF4B5563),
                  )
                }
              }

              Spacer(modifier = Modifier.height(8.dp))

              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .background(Color(0xFFF9FAFB))
                  .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                val queuePos = cartQueueData?.queuePosition ?: 1
                val waitTime = cartQueueData?.estWaitMinutes ?: (appState.activeQueueWaitMinutes ?: canteen.avgWaitMinutes)
                val readyTime = cartQueueData?.estimatedCompletionAt?.let { formatUtcToLocalTime(it) }?.ifBlank { null }
                  ?: cartQueueData?.estimatedCompletionTime?.ifBlank { null }
                  ?: appState.estimatedReadyTimeFormatted

                Column {
                  Text(
                    text = "Queue Position #$queuePos",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextDark,
                  )
                  Text(
                    text = "Avg wait ~$waitTime mins",
                    fontSize = 11.sp,
                    color = TextMuted,
                  )
                }

                Column(horizontalAlignment = Alignment.End) {
                  Text(
                    text = "Estimated Ready",
                    fontSize = 11.sp,
                    color = TextMuted,
                  )
                  Text(
                    text = readyTime,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFEA580C),
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(6.dp))
        }

        // ════════════════════════════════════════════════════════════════
        // FOOD ITEM CARDS (Modern layout, soft surface separation)
        // ════════════════════════════════════════════════════════════════
        items(
          items = appState.cartItems,
          key = { "${it.foodItem.id}_${it.selectedOption}_${it.selectedAddons.map { a -> a.name }}_${it.hashCode()}" }
        ) { cartItem ->
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.30f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              // Food item image
              FoodImagePlaceholder(
                itemName = cartItem.foodItem.name,
                imageUrl = cartItem.foodItem.imageUrl,
                compact = true,
                modifier = Modifier
                  .size(68.dp)
                  .clip(RoundedCornerShape(14.dp)),
              )

              Spacer(modifier = Modifier.width(12.dp))

              // Food name, details, unit price
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = cartItem.foodItem.name,
                  fontSize = 14.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = BlackPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )

                val details = buildList {
                  if (cartItem.selectedOption != null) add(cartItem.selectedOption)
                  cartItem.selectedAddons.forEach { add("+${it.name}") }
                }.joinToString(" · ")

                if (details.isNotBlank()) {
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = details,
                    fontSize = 11.5.sp,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = "₹${cartItem.unitPrice * cartItem.quantity}",
                  fontSize = 15.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = DrawerAmber,
                )
              }

              Spacer(modifier = Modifier.width(8.dp))

              // Easy-to-use Plus/Minus Quantity Stepper Pill [- qty +]
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .clip(RoundedCornerShape(12.dp))
                  .background(SoftGray.copy(alpha = 0.6f))
                  .padding(horizontal = 4.dp, vertical = 4.dp),
              ) {
                Surface(
                  modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable { appState.decreaseCartItem(cartItem) },
                  shape = CircleShape,
                  color = PureWhite,
                  border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.4f)),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = if (cartItem.quantity == 1) Icons.Default.DeleteOutline else Icons.Default.Remove,
                      contentDescription = "Decrease",
                      tint = if (cartItem.quantity == 1) Color(0xFFDC2626) else TextDark,
                      modifier = Modifier.size(15.dp),
                    )
                  }
                }

                Text(
                  text = "${cartItem.quantity}",
                  fontSize = 13.5.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = BlackPrimary,
                  modifier = Modifier.padding(horizontal = 10.dp),
                )

                Surface(
                  modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable { appState.increaseCartItem(cartItem) },
                  shape = CircleShape,
                  color = PureWhite,
                  border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.4f)),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Default.Add,
                      contentDescription = "Increase",
                      tint = TextDark,
                      modifier = Modifier.size(15.dp),
                    )
                  }
                }
              }
            }
          }
        }

        // ════════════════════════════════════════════════════════════════
        // PROMO CODE CARD
        // ════════════════════════════════════════════════════════════════
        item(key = "promo_code_card") {
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, if (appState.appliedPromoCode != null) DrawerAmber else BorderGray.copy(alpha = 0.45f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              if (appState.appliedPromoCode == null) {
                BasicTextField(
                  value = couponCodeInput,
                  onValueChange = { couponCodeInput = it },
                  textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BlackPrimary,
                  ),
                  singleLine = true,
                  modifier = Modifier.weight(1f),
                  decorationBox = { innerTextField ->
                    if (couponCodeInput.isEmpty()) {
                      Text("Have a promo code? (e.g. QUICK20)", fontSize = 13.sp, color = TextMuted)
                    }
                    innerTextField()
                  },
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                  onClick = {
                    if (couponCodeInput.isNotBlank()) {
                      val success = appState.applyPromoCode(couponCodeInput)
                      if (success) {
                        Toast.makeText(context, "Promo code applied!", Toast.LENGTH_SHORT).show()
                      } else {
                        Toast.makeText(context, "Invalid promo code. Try QUICK20 or CAMPUS10", Toast.LENGTH_SHORT).show()
                      }
                    }
                  },
                  shape = RoundedCornerShape(10.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = DrawerAmber),
                  contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                  Text("Apply", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PureWhite)
                }
              } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("Promocode", fontSize = 13.sp, color = TextMuted)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(appState.appliedPromoCode!!, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = DrawerAmber)
                  Spacer(modifier = Modifier.width(4.dp))
                  Icon(Icons.Default.Check, contentDescription = "Applied", tint = MintFresh, modifier = Modifier.size(15.dp))
                }
                Text(
                  text = "Remove",
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  color = Color(0xFFDC2626),
                  modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                      appState.removePromoCode()
                      couponCodeInput = ""
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }
          }
        }

        // ════════════════════════════════════════════════════════════════
        // BILL & PRICE BREAKDOWN (Item Subtotal, Taxes, Notice)
        // ════════════════════════════════════════════════════════════════
        item(key = "bill_breakdown") {
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.30f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Text(
                text = "Bill Details",
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = BlackPrimary,
              )

              Spacer(modifier = Modifier.height(10.dp))

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text("Item Subtotal", fontSize = 13.sp, color = TextMuted)
                Text("₹$currentSubtotal", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = TextDark)
              }

              Spacer(modifier = Modifier.height(6.dp))

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text("Taxes (GST ${canteen.taxRatePercent}%)", fontSize = 13.sp, color = TextMuted)
                Text("₹$estimatedTax", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = TextDark)
              }

              if (promoDiscount > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text("Promo Discount (${appState.appliedPromoCode})", fontSize = 13.sp, color = MintFresh)
                  Text("-₹$promoDiscount", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = MintFresh)
                }
              }

              Spacer(modifier = Modifier.height(10.dp))
              HorizontalDivider(thickness = 0.8.dp, color = BorderGray.copy(alpha = 0.5f))
              Spacer(modifier = Modifier.height(10.dp))

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("Food Subtotal", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = BlackPrimary)
                Text("₹$estimatedTotal", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = BlackPrimary)
              }

              Spacer(modifier = Modifier.height(10.dp))

              // Notice that packaging charge is calculated at checkout based on fulfilment
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFF9FAFB),
                border = BorderStroke(0.8.dp, BorderGray.copy(alpha = 0.5f)),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text("ℹ️", fontSize = 13.sp)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = "Dine-in has ₹0 packaging charge. Takeaway packaging (₹${canteen.packagingCharge}) will be applied when selecting order type at checkout.",
                    fontSize = 11.5.sp,
                    color = TextMuted,
                    lineHeight = 16.sp,
                  )
                }
              }
            }
          }
        }

        item {
          Spacer(modifier = Modifier.height(10.dp))
        }
      }

      // ════════════════════════════════════════════════════════════════
      // PROMINENT CHECKOUT BUTTON (Docked cleanly above bottom nav)
      // ════════════════════════════════════════════════════════════════
      Box(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
          .background(PureWhite)
          .border(1.dp, BorderGray.copy(alpha = 0.6f), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
          .padding(horizontal = 18.dp, vertical = 12.dp)
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          if (!isCanteenOpen) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFFFEBEE))
                .border(1.dp, Color(0xFFEF5350).copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⛔", fontSize = 14.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "${canteen.name} is currently closed. Checkout paused.",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = Color(0xFFC62828),
                )
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
          }

          val canProceed = isCanteenOpen && appState.cartItems.isNotEmpty()

          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(54.dp)
              .shadow(
                elevation = if (canProceed) 6.dp else 0.dp,
                shape = RoundedCornerShape(27.dp),
                spotColor = DrawerAmber.copy(alpha = 0.4f),
              )
              .clip(RoundedCornerShape(27.dp))
              .background(if (canProceed) DrawerAmber else BorderGray)
              .clickable(enabled = canProceed) {
                appState.openCheckout()
              }
              .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "₹$estimatedTotal",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = PureWhite,
              )
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = if (isCanteenOpen) "Checkout" else "Canteen Closed",
                  fontSize = 15.sp,
                  fontWeight = FontWeight.Bold,
                  color = PureWhite,
                )
                if (isCanteenOpen) {
                  Spacer(modifier = Modifier.width(6.dp))
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Proceed to Checkout",
                    tint = PureWhite,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyCartDiscoverySection(
  title: String,
  items: List<FoodItem>,
  onAddToCart: (FoodItem) -> Unit,
  onItemClick: (FoodItem) -> Unit,
  onSeeAllClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = title,
        fontSize = 16.5.sp,
        fontWeight = FontWeight.ExtraBold,
        color = BlackPrimary,
      )
      if (onSeeAllClick != null) {
        Text(
          text = "See All",
          fontSize = 12.5.sp,
          fontWeight = FontWeight.Bold,
          color = DrawerAmber,
          modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable { onSeeAllClick() }
            .padding(horizontal = 4.dp, vertical = 2.dp),
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    LazyRow(
      contentPadding = PaddingValues(horizontal = 20.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      items(items, key = { it.id }) { item ->
        DiscoveryFoodCard(
          foodItem = item,
          onAddToCart = onAddToCart,
          onItemClick = onItemClick,
        )
      }
    }
  }
}
