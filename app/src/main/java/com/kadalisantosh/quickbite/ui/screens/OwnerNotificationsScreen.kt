// OwnerNotificationsScreen: Jetpack Compose screen for Owner Notifications user interface
package com.kadalisantosh.quickbite.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kadalisantosh.quickbite.data.firebase.OrderDocument
import com.kadalisantosh.quickbite.ui.theme.BorderGray
import com.kadalisantosh.quickbite.ui.theme.DrawerAmber
import com.kadalisantosh.quickbite.ui.theme.DrawerAmberLight
import com.kadalisantosh.quickbite.ui.theme.PureWhite
import com.kadalisantosh.quickbite.ui.theme.TextDark
import com.kadalisantosh.quickbite.ui.theme.TextMuted
import com.kadalisantosh.quickbite.ui.theme.WarmCream
import com.kadalisantosh.quickbite.ui.viewmodel.OwnerDashboardViewModel

data class OwnerNotificationItem(
  val id: String,
  val title: String,
  val description: String,
  val timeAgo: String,
  val icon: ImageVector,
  val iconTint: Color,
  val iconBg: Color,
  var isRead: Boolean = false,
  val orderId: String? = null,
)

private fun formatTimeAgo(timeMillis: Long): String {
  if (timeMillis <= 0L) return "Just now"
  val diff = System.currentTimeMillis() - timeMillis
  if (diff < 0) return "Just now"
  val seconds = diff / 1000
  val minutes = seconds / 60
  val hours = minutes / 60
  val days = hours / 24

  return when {
    minutes < 1 -> "Just now"
    minutes < 60 -> "${minutes}m ago"
    hours < 24 -> "${hours}h ago"
    days == 1L -> "Yesterday"
    else -> "${days}d ago"
  }
}

@Composable
fun OwnerNotificationsScreen(
  canteenName: String = "Campus Canteen",
  orders: List<OrderDocument> = emptyList(),
  dashboardViewModel: OwnerDashboardViewModel? = null,
  onOrderClick: ((String) -> Unit)? = null,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val vmOrders by dashboardViewModel?.orders?.collectAsState() ?: remember { mutableStateOf(emptyList()) }
  val effectiveOrders = remember(orders, vmOrders) {
    if (orders.isNotEmpty()) orders else vmOrders
  }

  // Derive live, dynamic notifications from actual canteen orders and reviews
  val dynamicItems = remember(effectiveOrders) {
    val list = mutableListOf<OwnerNotificationItem>()

    // 1. High priority: Student Reviews & Ratings
    effectiveOrders.filter { it.reviewRating > 0 || it.reviewComment.isNotBlank() }.forEach { ord ->
      val stars = ord.reviewRating.toInt().coerceIn(1, 5)
      val student = ord.reviewUserName.ifBlank { ord.studentName.ifBlank { "Student" } }
      val commentSnippet = if (ord.reviewComment.isNotBlank()) " \"${ord.reviewComment}\"" else ""
      val token = ord.tokenNumber.ifBlank { ord.orderId.takeLast(4) }
      list.add(
        OwnerNotificationItem(
          id = "rev_${ord.orderId}",
          title = "New $stars★ Review from $student",
          description = "Token #$token:$commentSnippet",
          timeAgo = formatTimeAgo(if (ord.completedAt > 0) ord.completedAt else ord.createdAt),
          icon = Icons.Default.Star,
          iconTint = DrawerAmber,
          iconBg = DrawerAmberLight,
          isRead = false,
          orderId = ord.orderId,
        )
      )
    }

    // 2. Dynamic order status changes
    effectiveOrders.forEach { ord ->
      val norm = ord.status.uppercase().trim()
      val token = ord.tokenNumber.ifBlank { ord.orderId.takeLast(4) }
      val student = ord.studentName.ifBlank { "Student" }
      val count = ord.items.size
      val amount = ord.totalAmount.toInt()

      when {
        norm in listOf("PENDING", "NEW", "WAITING") -> {
          list.add(
            OwnerNotificationItem(
              id = "new_${ord.orderId}",
              title = "New Order #$token Placed",
              description = "$student placed order for $count item(s) (₹$amount). Type: ${ord.fulfillmentType}.",
              timeAgo = formatTimeAgo(if (ord.orderPlacedAt > 0) ord.orderPlacedAt else ord.createdAt),
              icon = Icons.Default.Notifications,
              iconTint = DrawerAmber,
              iconBg = DrawerAmberLight,
              isRead = false,
              orderId = ord.orderId,
            )
          )
        }
        norm == "READY" -> {
          list.add(
            OwnerNotificationItem(
              id = "ready_${ord.orderId}",
              title = "Order #$token Ready for Pickup",
              description = "Food is packed and waiting at ${ord.pickupCounter} for $student.",
              timeAgo = formatTimeAgo(if (ord.readyAt > 0) ord.readyAt else ord.createdAt),
              icon = Icons.Default.CheckCircle,
              iconTint = Color(0xFF16A34A),
              iconBg = Color(0xFFF0FDF4),
              isRead = false,
              orderId = ord.orderId,
            )
          )
        }
        norm in listOf("COMPLETED", "DELIVERED", "PICKED_UP") -> {
          list.add(
            OwnerNotificationItem(
              id = "done_${ord.orderId}",
              title = "Order #$token Collected",
              description = "Token #$token verified and collected by $student at ${ord.pickupCounter}.",
              timeAgo = formatTimeAgo(if (ord.completedAt > 0) ord.completedAt else ord.createdAt),
              icon = Icons.Default.CheckCircle,
              iconTint = Color(0xFF16A34A),
              iconBg = Color(0xFFF0FDF4),
              isRead = true,
              orderId = ord.orderId,
            )
          )
        }
        norm == "REJECTED" -> {
          list.add(
            OwnerNotificationItem(
              id = "rej_${ord.orderId}",
              title = "Order #$token Declined",
              description = "Declined with note: ${ord.rejectionReason.ifBlank { "Kitchen busy" }}.",
              timeAgo = formatTimeAgo(if (ord.rejectedAt > 0) ord.rejectedAt else ord.createdAt),
              icon = Icons.Default.Warning,
              iconTint = Color(0xFFDC2626),
              iconBg = Color(0xFFFEF2F2),
              isRead = true,
              orderId = ord.orderId,
            )
          )
        }
      }
    }

    // Default welcome alert if canteen has no recorded orders yet
    if (list.isEmpty()) {
      list.add(
        OwnerNotificationItem(
          id = "sys_live",
          title = "Kitchen Notification System Active",
          description = "New student orders, pickup token verifications, customer reviews, and kitchen updates will appear here in real time.",
          timeAgo = "Just now",
          icon = Icons.Default.Notifications,
          iconTint = DrawerAmber,
          iconBg = DrawerAmberLight,
          isRead = false,
        )
      )
    }

    list
  }

  val notifications = remember(dynamicItems) {
    mutableStateListOf<OwnerNotificationItem>().apply { addAll(dynamicItems) }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(WarmCream)
      .statusBarsPadding()
      .navigationBarsPadding()
      .testTag("owner_notifications_screen"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(PureWhite)
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("owner_notifications_back_button")) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = "Back",
          tint = TextDark,
          modifier = Modifier.size(22.dp),
        )
      }
      Spacer(Modifier.width(6.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Notifications",
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = TextDark,
        )
        Text(
          text = canteenName,
          fontSize = 12.sp,
          color = TextMuted,
        )
      }
      TextButton(
        onClick = {
          notifications.forEachIndexed { i, item ->
            notifications[i] = item.copy(isRead = true)
          }
        },
      ) {
        Text(
          text = "Mark all read",
          fontSize = 12.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = DrawerAmber,
        )
      }
    }

    HorizontalDivider(thickness = 0.8.dp, color = BorderGray.copy(alpha = 0.6f))

    if (notifications.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .weight(1f)
          .padding(32.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Outlined.Notifications,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(48.dp),
          )
          Spacer(Modifier.height(10.dp))
          Text(
            text = "No notifications yet",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextDark,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = "You will be notified when new orders or alerts arrive.",
            fontSize = 13.sp,
            color = TextMuted,
          )
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .weight(1f)
          .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(notifications, key = { it.id }) { item ->
          Card(
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                val idx = notifications.indexOfFirst { it.id == item.id }
                if (idx >= 0) {
                  notifications[idx] = item.copy(isRead = true)
                }
                if (item.orderId != null && onOrderClick != null) {
                  onOrderClick(item.orderId)
                }
              },
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(
              containerColor = if (item.isRead) PureWhite else Color(0xFFFFFBF5),
            ),
            border = BorderStroke(
              width = 1.dp,
              color = if (item.isRead) BorderGray.copy(alpha = 0.6f) else DrawerAmber.copy(alpha = 0.4f),
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Box(
                modifier = Modifier
                  .size(38.dp)
                  .clip(CircleShape)
                  .background(item.iconBg),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = item.icon,
                  contentDescription = null,
                  tint = item.iconTint,
                  modifier = Modifier.size(20.dp),
                )
              }

              Spacer(Modifier.width(12.dp))

              Column(modifier = Modifier.weight(1f)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = item.title,
                    fontSize = 14.5.sp,
                    fontWeight = if (item.isRead) FontWeight.SemiBold else FontWeight.Bold,
                    color = TextDark,
                  )
                  Text(
                    text = item.timeAgo,
                    fontSize = 11.5.sp,
                    color = TextMuted,
                  )
                }

                Spacer(Modifier.height(4.dp))

                Text(
                  text = item.description,
                  fontSize = 13.sp,
                  color = if (item.isRead) TextMuted else TextDark,
                  lineHeight = 17.sp,
                )
              }
            }
          }
        }

        item {
          Spacer(Modifier.height(24.dp))
        }
      }
    }
  }
}
