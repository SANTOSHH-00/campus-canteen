// ProfileScreen: Jetpack Compose screen for Profile user interface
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
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.kadalisantosh.quickbite.data.BottomNavTab
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kadalisantosh.quickbite.ui.components.ModernLogoutDialog
import com.kadalisantosh.quickbite.ui.state.CanteenAppState
import com.kadalisantosh.quickbite.ui.theme.BlackPrimary
import com.kadalisantosh.quickbite.ui.theme.BorderGray
import com.kadalisantosh.quickbite.ui.theme.CardSurface
import com.kadalisantosh.quickbite.ui.theme.DeliveryOrange
import com.kadalisantosh.quickbite.ui.theme.DeliveryOrangeLight
import com.kadalisantosh.quickbite.ui.theme.DrawerAmber
import com.kadalisantosh.quickbite.ui.theme.DrawerAmberDark
import com.kadalisantosh.quickbite.ui.theme.DrawerAmberLight
import com.kadalisantosh.quickbite.ui.theme.PureWhite
import com.kadalisantosh.quickbite.ui.theme.SoftGray
import com.kadalisantosh.quickbite.ui.theme.TextDark
import com.kadalisantosh.quickbite.ui.theme.TextMuted
import com.kadalisantosh.quickbite.ui.theme.TextSecondary
import com.kadalisantosh.quickbite.ui.theme.WarmCream
import kotlinx.coroutines.launch

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.kadalisantosh.quickbite.ui.components.AnimatedStudentAvatar
import com.kadalisantosh.quickbite.ui.components.BlockCanteenSelectorSheet
import com.kadalisantosh.quickbite.ui.state.UserProfile

@Composable
fun ProfileScreen(
  userName: String = "Alex",
  appState: CanteenAppState,
  onLogout: () -> Unit = {},
  onBack: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()
  var showLoginSheet by remember { mutableStateOf(false) }
  var showAvatarPicker by remember { mutableStateOf(false) }
  var showEditProfileDialog by remember { mutableStateOf(false) }
  var showAboutDialog by remember { mutableStateOf(false) }
  var showAddressesDialog by remember { mutableStateOf(false) }
  var showPaymentMethodsDialog by remember { mutableStateOf(false) }
  var showNotificationsDialog by remember { mutableStateOf(false) }
  var showHelpSupportDialog by remember { mutableStateOf(false) }
  var showBreakClockDialog by remember { mutableStateOf(false) }
  var showLogoutConfirmDialog by remember { mutableStateOf(false) }

  val isGuest = appState.isGuest
  val currentUser = appState.currentUser

  val displayName = if (isGuest) "Guest User" else (currentUser?.name?.ifBlank { "Alex Kumar" } ?: "Alex Kumar")
  val displayCourse = if (isGuest) "Exploring Campus Canteens" else (if (currentUser?.course.isNullOrBlank()) "CSE – 3rd Year" else currentUser?.course ?: "CSE – 3rd Year")
  val displayCollege = if (isGuest) "QuickBite Guest Account" else (if (currentUser?.department.isNullOrBlank()) "Lovely Professional University" else currentUser?.department ?: "Lovely Professional University")
  val displayRollNo = if (isGuest) "Not signed in" else (if (currentUser?.registrationNumber.isNullOrBlank()) "220945" else currentUser?.registrationNumber ?: "220945")
  val activeAvatarId = currentUser?.avatarId ?: "alex"

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(WarmCream)
      .statusBarsPadding()
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
      if (onBack != null) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onBack,
            modifier = Modifier
              .size(38.dp)
              .clip(CircleShape)
              .background(DrawerAmberLight),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
              tint = DrawerAmber,
              modifier = Modifier.size(20.dp),
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Text(
            text = "My Profile",
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextDark,
          )
        }
      }

      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = androidx.compose.foundation.BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
          ) {
            // Left: Avatar + Details
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f)
            ) {
              // Theme-matched Profile Icon
              Box(
                modifier = Modifier
                  .size(72.dp)
                  .shadow(4.dp, CircleShape)
                  .clip(CircleShape)
                  .background(DrawerAmberLight)
                  .border(2.5.dp, DrawerAmber, CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.Person,
                  contentDescription = "Profile",
                  tint = DrawerAmber,
                  modifier = Modifier.size(42.dp),
                )
              }

              Spacer(modifier = Modifier.width(14.dp))

              Column {
                Text(
                  text = "Hello,",
                  fontSize = 12.5.sp,
                  fontWeight = FontWeight.Medium,
                  color = DrawerAmberDark,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = displayName,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = TextDark,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(text = "👋", fontSize = 16.sp)
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Course info
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("🎓", fontSize = 12.sp)
                  Spacer(modifier = Modifier.width(5.dp))
                  Text(
                    text = displayCourse,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextDark.copy(alpha = 0.8f),
                  )
                }

                Spacer(modifier = Modifier.height(2.dp))

                // University info
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("🏛️", fontSize = 12.sp)
                  Spacer(modifier = Modifier.width(5.dp))
                  Text(
                    text = displayCollege,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                  )
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Roll number info
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("🪪", fontSize = 12.sp)
                  Spacer(modifier = Modifier.width(5.dp))
                  Text(
                    text = "Roll No: $displayRollNo",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextDark.copy(alpha = 0.8f),
                  )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Compact Break Timing Chip
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(DrawerAmberLight)
                    .border(1.dp, DrawerAmber.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .clickable { showBreakClockDialog = true }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.AccessTime,
                    contentDescription = "Break Time",
                    tint = DrawerAmber,
                    modifier = Modifier.size(13.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = "${appState.breakStartTime} – ${appState.breakEndTime}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = DrawerAmberDark,
                  )
                }
              }
            }

            // Right: Edit Profile Pill Button
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(DrawerAmberLight)
                .border(1.dp, DrawerAmber.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                .clickable { showEditProfileDialog = true }
                .padding(horizontal = 10.dp, vertical = 6.dp),
              contentAlignment = Alignment.Center,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text("✏️", fontSize = 11.sp)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "Edit Profile",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = DrawerAmberDark,
                )
              }
            }
          }

          // Bottom Slogan: "Good food fuels your dreams! 💫"
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 10.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Good food fuels your dreams! 💫",
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = DrawerAmberDark,
              fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
      ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
          ProfileFeatureRow(
            iconBg = DrawerAmberLight,
            iconTint = DrawerAmber,
            iconEmoji = "♡",
            title = "Favorites",
            subtitle = if (appState.favoriteItemIds.isNotEmpty()) "${appState.favoriteItemIds.size} saved dishes" else "Your saved favorite dishes",
            onClick = {
              appState.openFavoritesScreen()
            },
          )

          HorizontalDivider(color = BorderGray.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 4.dp))

          ProfileFeatureRow(
            iconBg = DrawerAmberLight,
            iconTint = DrawerAmber,
            iconEmoji = "📄",
            title = "Order History",
            subtitle = "View your past orders and re-order",
            onClick = {
              appState.currentTab = BottomNavTab.ORDERS
            },
          )

          HorizontalDivider(color = BorderGray.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 4.dp))

          ProfileFeatureRow(
            iconBg = DrawerAmberLight,
            iconTint = DrawerAmber,
            iconEmoji = "📍",
            title = "Saved Addresses",
            subtitle = "Manage your delivery & pickup locations",
            onClick = { showAddressesDialog = true },
          )

          HorizontalDivider(color = BorderGray.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 4.dp))

          ProfileFeatureRow(
            iconBg = DrawerAmberLight,
            iconTint = DrawerAmber,
            iconEmoji = "💳",
            title = "Payment Methods",
            subtitle = "UPI, Cards and more",
            onClick = { showPaymentMethodsDialog = true },
          )

          HorizontalDivider(color = BorderGray.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 4.dp))

          ProfileFeatureRow(
            iconBg = DrawerAmberLight,
            iconTint = DrawerAmber,
            iconEmoji = "🔔",
            title = "Notifications",
            subtitle = "Order updates, offers and alerts",
            onClick = { showNotificationsDialog = true },
          )

          HorizontalDivider(color = BorderGray.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 4.dp))

          ProfileFeatureRow(
            iconBg = DrawerAmberLight,
            iconTint = DrawerAmber,
            iconEmoji = "🎧",
            title = "Help & Support",
            subtitle = "FAQs, contact us",
            onClick = { showHelpSupportDialog = true },
          )

          HorizontalDivider(color = BorderGray.copy(alpha = 0.45f), modifier = Modifier.padding(horizontal = 4.dp))

          ProfileFeatureRow(
            iconBg = DrawerAmberLight,
            iconTint = DrawerAmber,
            iconEmoji = "ℹ️",
            title = "About QuickBite",
            subtitle = "App version, terms & privacy",
            onClick = { showAboutDialog = true },
          )
        }
      }

      Spacer(modifier = Modifier.height(20.dp))

      if (isGuest) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BlackPrimary)
            .clickable { showLoginSheet = true }
            .padding(vertical = 14.dp),
          contentAlignment = Alignment.Center,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Login,
              contentDescription = "Log In",
              tint = PureWhite,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Log In to QuickBite",
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
              color = PureWhite,
            )
          }
        }
      } else {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFFEF2F2))
            .border(1.dp, Color(0xFFFEE2E2), RoundedCornerShape(16.dp))
            .clickable { showLogoutConfirmDialog = true }
            .padding(vertical = 14.dp),
          contentAlignment = Alignment.Center,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Logout,
              contentDescription = "Logout",
              tint = Color(0xFFDC2626),
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Log Out from QuickBite",
              fontSize = 13.5.sp,
              fontWeight = FontWeight.Bold,
              color = Color(0xFFDC2626),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
    }

    // Modern Logout Confirmation Dialog
    if (showLogoutConfirmDialog) {
      ModernLogoutDialog(
        userName = displayName,
        onConfirm = {
          showLogoutConfirmDialog = false
          onLogout()
        },
        onDismiss = { showLogoutConfirmDialog = false },
      )
    }

    SnackbarHost(
      hostState = snackbarHostState,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(bottom = 12.dp),
    )


    // Break Clock Dialog
    if (showBreakClockDialog) {
      com.kadalisantosh.quickbite.ui.components.MinimalBreakClockDialog(
        initialStart = appState.breakStartTime,
        initialEnd = appState.breakEndTime,
        onDismiss = { showBreakClockDialog = false },
        onConfirm = { start, end, minLeft ->
          appState.updateBreakSchedule(start, end, minLeft)
          showBreakClockDialog = false
          coroutineScope.launch {
            snackbarHostState.showSnackbar("Break time updated: $start – $end")
          }
        }
      )
    }

    if (showEditProfileDialog) {
      EditProfileModal(
        initialName = displayName,
        initialCourse = displayCourse,
        initialDepartment = displayCollege,
        initialRollNo = displayRollNo,
        initialPhone = currentUser?.phone ?: "",
        onDismiss = { showEditProfileDialog = false },
        onSave = { name, course, dept, roll, phone ->
          appState.updateStudentProfile(name, course, dept, roll, phone)
          showEditProfileDialog = false
          coroutineScope.launch {
            snackbarHostState.showSnackbar("Profile updated successfully!")
          }
        },
      )
    }

    if (showAboutDialog) {
      AlertDialog(
        onDismissRequest = { showAboutDialog = false },
        title = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🍔", fontSize = 22.sp)
            Spacer(modifier = Modifier.width(8.dp))
            Text("About QuickBite", fontWeight = FontWeight.Bold)
          }
        },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "QuickBite Campus Canteen App",
              fontWeight = FontWeight.ExtraBold,
              fontSize = 15.sp,
              color = Color(0xFF1F2937),
            )
            Text(
              text = "Version: 2.4.0 (Production Build)",
              fontSize = 13.sp,
              color = Color(0xFF4B5563),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "QuickBite simplifies dining across campus blocks with live wait times, instant food pre-orders, and digital tokens for zero wait lines.",
              fontSize = 12.5.sp,
              lineHeight = 18.sp,
              color = Color(0xFF6B7280),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "© 2026 QuickBite Technologies. Built with love for campus students.",
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Medium,
              color = Color(0xFF9CA3AF),
            )
          }
        },
        confirmButton = {
          TextButton(onClick = { showAboutDialog = false }) {
            Text("Close", color = DeliveryOrange, fontWeight = FontWeight.Bold)
          }
        },
        containerColor = PureWhite,
        shape = RoundedCornerShape(20.dp),
      )
    }

    if (showAddressesDialog) {
      SimpleFeatureDialog(
        title = "Saved Locations",
        icon = "📍",
        message = "Active Campus: Lovely Professional University\n• Primary: Block 26 & 27 Canteen Pickup Counter\n• Secondary: Block 36 Central Food Court",
        onDismiss = { showAddressesDialog = false }
      )
    }

    if (showPaymentMethodsDialog) {
      SimpleFeatureDialog(
        title = "Payment Methods",
        icon = "💳",
        message = "Linked Methods:\n• UPI Instant Gateway (Google Pay, PhonePe, Paytm)\n• Campus Card & Net Banking\n• Cash on Counter Token Verification",
        onDismiss = { showPaymentMethodsDialog = false }
      )
    }

    if (showNotificationsDialog) {
      com.kadalisantosh.quickbite.ui.components.ModernNotificationsSheet(
        appState = appState,
        onDismiss = { showNotificationsDialog = false },
        onLoginClick = {
          showNotificationsDialog = false
          showLoginSheet = true
        },
      )
    }

    if (showHelpSupportDialog) {
      SimpleFeatureDialog(
        title = "Help & Support",
        icon = "🎧",
        message = "Need assistance with an order?\n\n• Canteen Helpdesk: Counter 1 & 2\n• Email: support@quickbite.campus\n• WhatsApp Support: +91 98765 43210\nHours: 7:00 AM – 10:00 PM Daily",
        onDismiss = { showHelpSupportDialog = false }
      )
    }

    if (showLoginSheet) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = 0.55f))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = { showLoginSheet = false },
          ),
        contentAlignment = Alignment.BottomCenter,
      ) {
        LoginContent(
          onDismiss = { showLoginSheet = false },
          onLoginSuccess = { profile ->
            appState.loginUser(profile)
            showLoginSheet = false
            coroutineScope.launch {
              snackbarHostState.showSnackbar("Welcome back, ${profile.name}!")
            }
          },
          isSignUpDefault = false,
        )
      }
    }
  }
}

@Composable
private fun ProfileFeatureRow(
  iconBg: Color,
  iconTint: Color,
  iconEmoji: String,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onClick() }
      .padding(vertical = 12.dp, horizontal = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    // Round icon badge
    Box(
      modifier = Modifier
        .size(42.dp)
        .clip(CircleShape)
        .background(iconBg),
      contentAlignment = Alignment.Center,
    ) {
      Text(text = iconEmoji, fontSize = 20.sp)
    }

    Spacer(modifier = Modifier.width(14.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF1F2937),
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        color = Color(0xFF6B7280),
      )
    }

    Icon(
      imageVector = Icons.Default.ChevronRight,
      contentDescription = "Open",
      tint = Color(0xFF9CA3AF),
      modifier = Modifier.size(20.dp),
    )
  }
}

@Composable
private fun SimpleFeatureDialog(
  title: String,
  icon: String,
  message: String,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(icon, fontSize = 22.sp)
        Spacer(modifier = Modifier.width(8.dp))
        Text(title, fontWeight = FontWeight.Bold, color = Color(0xFF1F2937))
      }
    },
    text = {
      Text(
        text = message,
        fontSize = 13.5.sp,
        lineHeight = 20.sp,
        color = Color(0xFF4B5563),
      )
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Done", color = DeliveryOrange, fontWeight = FontWeight.Bold)
      }
    },
    containerColor = PureWhite,
    shape = RoundedCornerShape(20.dp),
  )
}

@Composable
private fun EditProfileModal(
  initialName: String,
  initialCourse: String,
  initialDepartment: String,
  initialRollNo: String,
  initialPhone: String,
  onDismiss: () -> Unit,
  onSave: (name: String, course: String, dept: String, roll: String, phone: String) -> Unit,
) {
  var name by remember { mutableStateOf(initialName) }
  var course by remember { mutableStateOf(initialCourse) }
  var department by remember { mutableStateOf(initialDepartment) }
  var rollNo by remember { mutableStateOf(initialRollNo) }
  var phone by remember { mutableStateOf(initialPhone) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = "Edit Student Profile",
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        color = Color(0xFF1F2937),
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        androidx.compose.material3.OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Full Name") },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
        )

        androidx.compose.material3.OutlinedTextField(
          value = course,
          onValueChange = { course = it },
          label = { Text("Course & Year (e.g. CSE – 3rd Year)") },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
        )

        androidx.compose.material3.OutlinedTextField(
          value = department,
          onValueChange = { department = it },
          label = { Text("University / Department") },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
        )

        androidx.compose.material3.OutlinedTextField(
          value = rollNo,
          onValueChange = { rollNo = it },
          label = { Text("Roll No / Reg Number") },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
        )

        androidx.compose.material3.OutlinedTextField(
          value = phone,
          onValueChange = { phone = it },
          label = { Text("Phone Number") },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
        )
      }
    },
    confirmButton = {
      androidx.compose.material3.Button(
        onClick = {
          if (name.isNotBlank()) {
            onSave(name.trim(), course.trim(), department.trim(), rollNo.trim(), phone.trim())
          }
        },
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = DeliveryOrange),
        shape = RoundedCornerShape(14.dp),
      ) {
        Text("Save Changes", color = PureWhite, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel", color = Color(0xFF6B7280))
      }
    },
    containerColor = PureWhite,
    shape = RoundedCornerShape(22.dp),
  )
}
