// MainScreen: Jetpack Compose screen for Main user interface
package com.kadalisantosh.quickbite.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kadalisantosh.quickbite.data.BottomNavTab
import com.kadalisantosh.quickbite.data.OrderStatus
import com.kadalisantosh.quickbite.ui.components.CampusBottomNav
import com.kadalisantosh.quickbite.ui.state.CanteenAppState
import com.kadalisantosh.quickbite.ui.state.rememberCanteenAppState
import com.kadalisantosh.quickbite.ui.theme.BlackPrimary
import com.kadalisantosh.quickbite.ui.theme.DeliveryOrange
import com.kadalisantosh.quickbite.ui.theme.PureWhite
import com.kadalisantosh.quickbite.ui.theme.WarmCream
import kotlinx.coroutines.delay

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.kadalisantosh.quickbite.ui.components.StudentProfileDrawer
import com.kadalisantosh.quickbite.ui.theme.DrawerAmber
import com.kadalisantosh.quickbite.ui.theme.GoldenAmber

import androidx.activity.compose.BackHandler
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.platform.LocalContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
  appState: CanteenAppState = rememberCanteenAppState(),
  userName: String = appState.displayUserName,
  onLogout: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var isProfileDrawerOpen by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val isOnline by com.kadalisantosh.quickbite.util.NetworkMonitor.isOnline.collectAsState()

  if (!isOnline) {
    NoInternetScreen(
      onRetrySuccess = {
        com.kadalisantosh.quickbite.util.NetworkMonitor.refreshConnectivity()
        appState.refreshHomeData()
        appState.refreshCurrentMenu()
      },
      modifier = modifier,
    )
    return
  }

  // Handle system back swiping / back gesture gracefully
  BackHandler(enabled = true) {
    when {
      appState.isAiAssistantOpen -> {
        appState.closeAiAssistant()
      }
      isProfileDrawerOpen -> {
        isProfileDrawerOpen = false
      }
      appState.isProfileScreenOpen -> {
        appState.closeProfileScreen()
      }
      appState.selectedPastOrder != null -> {
        appState.closePastOrderDetails()
      }
      appState.selectedOrderForTracking != null -> {
        appState.closeOrderTracking()
      }
      appState.selectedFoodForDetail != null -> {
        appState.closeFoodDetail()
      }
      appState.isFavoritesScreenOpen -> {
        appState.closeFavoritesScreen()
      }
      appState.isCheckoutScreenOpen -> {
        appState.closeCheckout()
      }
      appState.isMenuFilterOpen -> {
        appState.isMenuFilterOpen = false
      }
      appState.currentTab != BottomNavTab.HOME -> {
        // When swiping back from Menu, Orders, or AI Assistant, navigate back to Home
        appState.currentTab = BottomNavTab.HOME
        appState.isBottomBarVisible = true
      }
      else -> {
        // When already on Home, minimize app to background instead of popping back to Welcome/Login
        (context as? android.app.Activity)?.moveTaskToBack(true)
      }
    }
  }

  // Auto-dismiss floating cart pill after 3.5 seconds
  LaunchedEffect(appState.cartNotificationMessage) {
    if (appState.cartNotificationMessage != null) {
      delay(3500)
      appState.dismissCartNotification()
    }
  }

  val isDetailOrTracking = appState.selectedFoodForDetail != null ||
      appState.selectedOrderForTracking != null ||
      appState.selectedPastOrder != null ||
      appState.isMenuFilterOpen ||
      appState.isFavoritesScreenOpen ||
      appState.isProfileScreenOpen ||
      appState.isCheckoutScreenOpen
  val isHomeTab = appState.currentTab == BottomNavTab.HOME && !isDetailOrTracking
  val isMenuTab = appState.currentTab == BottomNavTab.MENU && !isDetailOrTracking
  val isScrollHideTab = isHomeTab

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(WarmCream)
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding()
    ) {
      if (appState.isProfileScreenOpen) {
        ProfileScreen(
          userName = userName,
          appState = appState,
          onBack = { appState.closeProfileScreen() },
          onLogout = onLogout,
        )
      } else if (appState.selectedPastOrder != null) {
        PastOrderDetailsScreen(
          order = appState.selectedPastOrder!!,
          appState = appState,
          onBack = { appState.closePastOrderDetails() },
          onNavigateToCart = {
            appState.closePastOrderDetails()
            appState.currentTab = BottomNavTab.CART
          },
        )
      } else if (appState.selectedOrderForTracking != null) {
        val trackingOrder = appState.selectedOrderForTracking!!
        if (trackingOrder.status == OrderStatus.COMPLETED) {
          PastOrderDetailsScreen(
            order = trackingOrder,
            appState = appState,
            onBack = { appState.closeOrderTracking() },
            onNavigateToCart = {
              appState.closeOrderTracking()
              appState.currentTab = BottomNavTab.CART
            },
          )
        } else {
          CustomerOrderTrackingScreen(
            order = trackingOrder,
            onBack = { appState.closeOrderTracking() },
            onOrderAgain = {
              appState.closeOrderTracking()
              appState.currentTab = BottomNavTab.MENU
            },
          )
        }
      } else if (appState.selectedFoodForDetail != null) {
        val selectedItem = appState.selectedFoodForDetail!!
        FoodDetailScreen(
          foodItem = selectedItem,
          isFavorite = appState.isItemFavorite(selectedItem.id),
          onBack = { appState.closeFoodDetail() },
          onToggleFavorite = { appState.toggleFavorite(it) },
          onAddToCart = { qty, option, addons ->
            appState.addCustomizedToCart(
              item = selectedItem,
              quantity = qty,
              selectedOption = option,
              selectedAddons = addons,
            )
          },
        )
      } else if (appState.isFavoritesScreenOpen) {
        FavoritesScreen(
          appState = appState,
          onBack = { appState.closeFavoritesScreen() },
        )
      } else if (appState.isCheckoutScreenOpen) {
        CheckoutScreen(
          appState = appState,
          onBack = { appState.closeCheckout() },
          onNavigateToOrders = { order ->
            appState.closeCheckout()
            appState.openOrderTracking(order)
          },
          onNavigateToHome = {
            appState.closeCheckout()
            appState.currentTab = BottomNavTab.HOME
          },
        )
      } else {
        Crossfade(
          targetState = appState.currentTab,
          animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
          label = "tabCrossfade",
        ) { targetTab ->
          when (targetTab) {
            BottomNavTab.HOME -> {
              HomeScreen(
                userName = userName,
                appState = appState,
                onNavigateToTab = { tab -> appState.currentTab = tab },
                onOpenProfileDrawer = { isProfileDrawerOpen = true },
              )
            }
            BottomNavTab.CANTEENS, BottomNavTab.MENU -> {
              MenuScreen(
                appState = appState,
              )
            }
            BottomNavTab.AI_ASSISTANT -> {
              LaunchedEffect(Unit) {
                appState.openAiAssistant()
                appState.currentTab = BottomNavTab.HOME
              }
              HomeScreen(
                userName = userName,
                appState = appState,
                onNavigateToTab = { tab -> appState.currentTab = tab },
                onOpenProfileDrawer = { isProfileDrawerOpen = true },
              )
            }
            BottomNavTab.CART -> {
              CartScreen(
                appState = appState,
                onNavigateToTab = { tab -> appState.currentTab = tab },
              )
            }
            BottomNavTab.ORDERS -> {
              OrdersScreen(
                appState = appState,
                onNavigateToTab = { tab -> appState.currentTab = tab },
                onOrderClick = { order ->
                  if (order.status == OrderStatus.COMPLETED) {
                    appState.openPastOrder(order)
                  } else {
                    appState.openOrderTracking(order)
                  }
                },
              )
            }
            BottomNavTab.PROFILE -> {
              LaunchedEffect(Unit) {
                appState.openProfileScreen()
                appState.currentTab = BottomNavTab.HOME
              }
              HomeScreen(
                userName = userName,
                appState = appState,
                onNavigateToTab = { tab -> appState.currentTab = tab },
                onOpenProfileDrawer = { isProfileDrawerOpen = true },
              )
            }
          }
        }
      }
    }

    if (!isDetailOrTracking && !appState.isAiAssistantOpen && appState.currentTab != BottomNavTab.CART) {
      val slideFraction by animateFloatAsState(
        targetValue = if (isScrollHideTab && !appState.isBottomBarVisible) 1f else 0f,
        animationSpec = tween(
          durationMillis = 280,
          easing = FastOutSlowInEasing
        ),
        label = "bottomBarSlide"
      )

      Box(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .graphicsLayer {
            translationY = slideFraction * size.height
          }
      ) {
        CampusBottomNav(
          currentTab = appState.currentTab,
          onTabSelected = { tab ->
            appState.currentTab = tab
            appState.isBottomBarVisible = true
            appState.dismissCartNotification()
          },
          onAiClick = {
            appState.openAiAssistant()
            appState.isBottomBarVisible = true
            appState.dismissCartNotification()
          },
          cartBadgeCount = appState.totalCartCount,
        )
      }
    }

    AnimatedVisibility(
      visible = appState.cartNotificationMessage != null && appState.currentTab != BottomNavTab.CART && !appState.isMenuFilterOpen,
      enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
      exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(
          start = 16.dp,
          end = 16.dp,
          bottom = if (isScrollHideTab && !appState.isBottomBarVisible) 16.dp else 84.dp
        ),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .shadow(14.dp, RoundedCornerShape(22.dp))
          .clip(RoundedCornerShape(22.dp))
            .background(BlackPrimary)
            .border(1.dp, androidx.compose.ui.graphics.Color(0xFF2A2826), RoundedCornerShape(22.dp))
            .clickable {
              appState.dismissCartNotification()
              appState.currentTab = BottomNavTab.CART
            }
            .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f),
            ) {
              Box(
                modifier = Modifier
                  .size(38.dp)
                  .clip(CircleShape)
                  .background(DrawerAmber),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.ShoppingCart,
                  contentDescription = null,
                  tint = PureWhite,
                  modifier = Modifier.size(20.dp),
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column {
                Text(
                  text = "Added ${appState.cartNotificationItemName}!",
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Bold,
                  color = PureWhite,
                  maxLines = 1,
                )
                Text(
                  text = "${appState.totalCartCount} item${if (appState.totalCartCount > 1) "s" else ""} in cart · ₹${appState.grandTotal}",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = PureWhite.copy(alpha = 0.8f),
                )
              }
            }

            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(DrawerAmber)
                .padding(horizontal = 14.dp, vertical = 8.dp),
              contentAlignment = Alignment.Center,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = "View Cart",
                  fontSize = 12.sp,
                  fontWeight = FontWeight.ExtraBold,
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
      }

    if (appState.isAiAssistantOpen) {
      val coroutineScope = rememberCoroutineScope()
      val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
      )
      ModalBottomSheet(
        onDismissRequest = { appState.closeAiAssistant() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = WarmCream,
        dragHandle = {
          Box(
            modifier = Modifier
              .padding(top = 10.dp, bottom = 4.dp)
              .width(36.dp)
              .height(4.dp)
              .clip(RoundedCornerShape(2.dp))
              .background(androidx.compose.ui.graphics.Color(0xFFCBD5E1))
          )
        },
      ) {
        AiAssistantScreen(
          appState = appState,
          onClose = { appState.closeAiAssistant() },
          onBack = { appState.closeAiAssistant() },
          onRequestExpand = {
            coroutineScope.launch {
              try {
                sheetState.expand()
              } catch (_: Exception) {}
            }
          },
          modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.92f),
        )
      }
    }

    StudentProfileDrawer(
      isOpen = isProfileDrawerOpen,
      onClose = { isProfileDrawerOpen = false },
      appState = appState,
      userName = userName,
      onNavigateToTab = { tab -> appState.currentTab = tab },
      onLogout = onLogout,
    )
  }
}

