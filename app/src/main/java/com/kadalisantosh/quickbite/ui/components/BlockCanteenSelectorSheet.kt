// BlockCanteenSelectorSheet: Reusable Jetpack Compose UI component
package com.kadalisantosh.quickbite.ui.components

import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.kadalisantosh.quickbite.data.CampusBlockCanteen
import com.kadalisantosh.quickbite.data.SampleFoodData
import com.kadalisantosh.quickbite.util.CanteenImageHelper

import com.kadalisantosh.quickbite.ui.theme.BlackPrimary
import com.kadalisantosh.quickbite.ui.theme.BorderGray
import com.kadalisantosh.quickbite.ui.theme.DrawerAmber
import com.kadalisantosh.quickbite.ui.theme.DrawerAmberDark
import com.kadalisantosh.quickbite.ui.theme.DrawerAmberLight
import com.kadalisantosh.quickbite.ui.theme.PureWhite
import com.kadalisantosh.quickbite.ui.theme.TextDark
import com.kadalisantosh.quickbite.ui.theme.TextMuted
import com.kadalisantosh.quickbite.ui.theme.WarmCream

private val AmberBrand = DrawerAmber
private val AmberBorder = DrawerAmber
private val AmberBgSoft = DrawerAmberLight
private val CardBg = PureWhite
private val SelectedCardBg = PureWhite
private val BorderMuted = BorderGray.copy(alpha = 0.7f)
private val DarkTitle = BlackPrimary
private val SubtitleGray = TextMuted
private val StatusGreen = Color(0xFF10B981)
private val StatusRed = Color(0xFFEF4444)

/**
 * Campus Canteen Selection Sheet designed exactly per user's reference mockup:
 * - Top drag handle
 * - "Select Canteen" header with circular orange location pin
 * - Rounded cards with orange border + circular orange checkmark for selected canteen
 * - Canteen profile photo (connected to owner uploaded profile picture or initials avatar)
 * - Canteen name, location, and real-time open/closed + timings status
 * - No walk distance text (per user request)
 * - "Use Current Location" feature at bottom
 */
@Composable
fun BlockCanteenSelectorSheet(
  currentCanteen: CampusBlockCanteen,
  currentBlock: Int? = 26,
  allCanteens: List<CampusBlockCanteen> = emptyList(),
  onCanteenSelected: (CampusBlockCanteen, Int?) -> Unit,
  onDismiss: () -> Unit,
  onRefresh: (() -> Unit)? = null,
  isRefreshing: Boolean = false,
) {
  val context = LocalContext.current

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = false,
    ),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = 0.52f))
        .clickable { onDismiss() },
      contentAlignment = Alignment.BottomCenter,
    ) {
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .fillMaxHeight(0.88f)
          .clickable(enabled = false) {}, // Prevent dismiss when tapping inside sheet
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = WarmCream,
        shadowElevation = 16.dp,
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        ) {
          Spacer(modifier = Modifier.height(10.dp))
          Box(
            modifier = Modifier
              .align(Alignment.CenterHorizontally)
              .width(42.dp)
              .height(4.5.dp)
              .clip(RoundedCornerShape(3.dp))
              .background(BorderGray.copy(alpha = 0.9f)),
          )

          Spacer(modifier = Modifier.height(16.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(AmberBgSoft),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.LocationOn,
                contentDescription = "Select Canteen",
                tint = AmberBrand,
                modifier = Modifier.size(23.dp),
              )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Select Canteen",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = DarkTitle,
              )
              Text(
                text = "Choose a canteen near your class/lab",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Normal,
                color = SubtitleGray,
              )
            }

            if (onRefresh != null) {
              IconButton(
                onClick = onRefresh,
                modifier = Modifier.size(36.dp),
              ) {
                if (isRefreshing) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = AmberBrand,
                  )
                } else {
                  Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh Canteens",
                    tint = DarkTitle,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(16.dp))

          Column(
            modifier = Modifier
              .weight(1f)
              .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(11.dp),
          ) {
            allCanteens.forEach { canteen ->
              val isSelected = (canteen.id == currentCanteen.id)

              CanteenCardItem(
                canteen = canteen,
                isSelected = isSelected,
                onClick = {
                  onCanteenSelected(canteen, canteen.primaryBlocks.firstOrNull())
                  onDismiss()
                },
              )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(PureWhite)
                .border(
                  width = 1.dp,
                  color = BorderGray.copy(alpha = 0.7f),
                  shape = RoundedCornerShape(18.dp),
                )
                .clickable {
                  Toast.makeText(context, "Location features will be enabled in a future update", Toast.LENGTH_SHORT).show()
                }
                .padding(vertical = 14.dp, horizontal = 16.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(38.dp)
                  .clip(CircleShape)
                  .background(AmberBgSoft),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.NearMe,
                  contentDescription = "Current Location",
                  tint = AmberBrand,
                  modifier = Modifier.size(20.dp),
                )
              }

              Spacer(modifier = Modifier.width(12.dp))

              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Use Current Location",
                  fontSize = 14.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = DarkTitle,
                )
                Text(
                  text = "Find canteens near you",
                  fontSize = 12.sp,
                  color = SubtitleGray,
                )
              }

              Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = Color(0xFF9CA3AF),
                modifier = Modifier.size(20.dp),
              )
            }

            Spacer(modifier = Modifier.height(16.dp))
          }
        }
      }
    }
  }
}

/**
 * Individual Canteen Item Card matching reference design:
 * - Square image / monogram avatar
 * - Bold name, location
 * - Real-time open/closed + timings status
 * - Selected orange outline border + checkmark badge
 * - No walk distance text
 */
@Composable
private fun CanteenCardItem(
  canteen: CampusBlockCanteen,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  val cardBackground = if (isSelected) Color(0xFFFFFBEB) else PureWhite
  val borderColor = if (isSelected) DrawerAmber else BorderGray.copy(alpha = 0.65f)
  val borderWidth = if (isSelected) 1.8.dp else 1.dp

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .shadow(
        elevation = if (isSelected) 5.dp else 1.5.dp,
        shape = RoundedCornerShape(20.dp),
        spotColor = if (isSelected) DrawerAmber.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.06f),
      )
      .clip(RoundedCornerShape(20.dp))
      .background(cardBackground)
      .border(
        width = borderWidth,
        color = borderColor,
        shape = RoundedCornerShape(20.dp),
      )
      .clickable(onClick = onClick)
      .padding(14.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val context = LocalContext.current
      val imageSource = CanteenImageHelper.resolveCanteenImageSource(context, canteen.id, canteen.imageUrl)

      Box(
        modifier = Modifier
          .size(62.dp)
          .clip(RoundedCornerShape(16.dp))
          .background(
            brush = Brush.linearGradient(
              colors = listOf(Color(0xFF2C2D30), Color(0xFF1C1D20))
            )
          )
          .border(
            width = if (isSelected) 1.8.dp else 1.dp,
            color = if (isSelected) DrawerAmber else BorderGray.copy(alpha = 0.5f),
            shape = RoundedCornerShape(16.dp),
          ),
        contentAlignment = Alignment.Center,
      ) {
        if (imageSource != null) {
          SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
              .data(imageSource)
              .crossfade(false)
              .build(),
            contentDescription = canteen.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .fillMaxSize()
              .clip(RoundedCornerShape(16.dp)),
            error = {
              CanteenMonogram(canteen.name)
            },
          )
        } else {
          CanteenMonogram(canteen.name)
        }
      }

      Spacer(modifier = Modifier.width(14.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = canteen.name,
          fontSize = 15.5.sp,
          fontWeight = FontWeight.Bold,
          color = DarkTitle,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(2.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Default.LocationOn,
            contentDescription = null,
            tint = SubtitleGray,
            modifier = Modifier.size(13.dp),
          )
          Spacer(modifier = Modifier.width(3.dp))
          Text(
            text = canteen.betweenBlocks,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = SubtitleGray,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Refined Open/Closed Status Pill
        val statusBg = if (canteen.isOpen) Color(0xFFECFDF5) else Color(0xFFFEF2F2)
        val statusTextColor = if (canteen.isOpen) Color(0xFF065F46) else Color(0xFF991B1B)
        val dotColor = if (canteen.isOpen) Color(0xFF10B981) else Color(0xFFEF4444)

        val statusText = if (canteen.isOpen) {
          "Open · ${canteen.timings}"
        } else {
          val reason = canteen.closeReason?.ifBlank { null } ?: "Opens 8:00 AM"
          "Closed · $reason"
        }

        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(statusBg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = statusText,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              color = statusTextColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      if (isSelected) {
        Spacer(modifier = Modifier.width(10.dp))
        Box(
          modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(AmberBrand)
            .shadow(2.dp, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Default.Check,
            contentDescription = "Selected",
            tint = PureWhite,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun CanteenMonogram(name: String) {
  val initials = name
    .split(" ")
    .filter { it.isNotBlank() }
    .take(2)
    .mapNotNull { it.firstOrNull()?.uppercaseChar() }
    .joinToString("")
    .ifBlank { "CB" }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = Icons.Default.Restaurant,
      contentDescription = null,
      tint = DrawerAmber.copy(alpha = 0.85f),
      modifier = Modifier.size(18.dp),
    )
    Spacer(modifier = Modifier.height(1.5.dp))
    Text(
      text = initials,
      fontSize = 12.sp,
      fontWeight = FontWeight.ExtraBold,
      color = Color(0xFFF5F0E8),
      letterSpacing = 0.8.sp,
    )
  }
}

