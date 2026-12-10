// OwnerReviewsScreen: Jetpack Compose screen for OwnerReviews user interface backed by MongoDB
package com.kadalisantosh.quickbite.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kadalisantosh.quickbite.data.api.CanteenReviewDto
import com.kadalisantosh.quickbite.data.api.MongoRepository
import com.kadalisantosh.quickbite.ui.theme.BorderGray
import com.kadalisantosh.quickbite.ui.theme.DrawerAmber
import com.kadalisantosh.quickbite.ui.theme.DrawerAmberLight
import com.kadalisantosh.quickbite.ui.theme.PureWhite
import com.kadalisantosh.quickbite.ui.theme.TextDark
import com.kadalisantosh.quickbite.ui.theme.TextMuted
import com.kadalisantosh.quickbite.ui.theme.WarmCream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val StarGold = Color(0xFFF59E0B)

data class OwnerReviewItem(
  val id: String,
  val orderId: String,
  val studentName: String,
  val items: List<String>,
  val rating: Int,
  val comment: String,
  val dateDisplay: String,
  val verified: Boolean = true,
)

private fun formatReviewDate(isoDate: String?): String {
  if (isoDate.isNullOrBlank()) return "Recent"
  val patterns = listOf(
    "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
    "yyyy-MM-dd'T'HH:mm:ss'Z'",
    "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
  )
  for (pattern in patterns) {
    try {
      val sdf = SimpleDateFormat(pattern, Locale.US)
      if (pattern.endsWith("'Z'")) {
        sdf.timeZone = TimeZone.getTimeZone("UTC")
      }
      val parsed = sdf.parse(isoDate)
      if (parsed != null) {
        val out = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault())
        return out.format(parsed)
      }
    } catch (_: Exception) {
    }
  }
  return isoDate.take(10)
}

private fun CanteenReviewDto.toOwnerReviewItem(): OwnerReviewItem {
  val itemLabels = items.mapNotNull {
    val label = it.name.trim()
    if (label.isNotEmpty()) {
      if (it.quantity > 1) "${it.quantity}x $label" else label
    } else null
  }
  val text = reviewText.ifBlank { comment }.trim()
  return OwnerReviewItem(
    id = id.ifBlank { orderId },
    orderId = orderId,
    studentName = userName.ifBlank { "Student" },
    items = itemLabels.ifEmpty { listOf("Order #${orderId.takeLast(6)}") },
    rating = rating.roundToInt().coerceIn(1, 5),
    comment = text,
    dateDisplay = formatReviewDate(updatedAt ?: createdAt),
    verified = true,
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerReviewsScreen(
  canteenId: String = "",
  canteenName: String = "Campus Canteen",
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedFilter by remember { mutableStateOf("All") }
  var isLoading by remember { mutableStateOf(true) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var reviewsList by remember { mutableStateOf<List<OwnerReviewItem>>(emptyList()) }
  var averageRating by remember { mutableDoubleStateOf(0.0) }
  var totalReviews by remember { mutableIntStateOf(0) }
  var ratingBreakdown by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }

  val coroutineScope = rememberCoroutineScope()

  fun fetchReviews() {
    if (canteenId.isBlank()) {
      isLoading = false
      reviewsList = emptyList()
      averageRating = 0.0
      totalReviews = 0
      ratingBreakdown = emptyMap()
      return
    }
    coroutineScope.launch {
      isLoading = true
      errorMessage = null
      MongoRepository.getCanteenReviews(canteenId)
        .onSuccess { res ->
          reviewsList = res.reviews.map { it.toOwnerReviewItem() }
          averageRating = res.averageRating
          totalReviews = res.totalReviews
          ratingBreakdown = res.ratingBreakdown.mapNotNull { (k, v) ->
            k.toIntOrNull()?.let { it to v }
          }.toMap()
          isLoading = false
        }
        .onFailure { err ->
          errorMessage = err.message ?: "Unable to load reviews."
          isLoading = false
        }
    }
  }

  LaunchedEffect(canteenId) {
    fetchReviews()
  }

  val filterTabs = listOf("All", "5 Stars", "4 Stars", "3 Stars", "2 Stars", "1 Star")

  val filteredReviews = remember(selectedFilter, reviewsList) {
    when (selectedFilter) {
      "5 Stars" -> reviewsList.filter { it.rating == 5 }
      "4 Stars" -> reviewsList.filter { it.rating == 4 }
      "3 Stars" -> reviewsList.filter { it.rating == 3 }
      "2 Stars" -> reviewsList.filter { it.rating == 2 }
      "1 Star" -> reviewsList.filter { it.rating == 1 }
      else -> reviewsList
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(WarmCream)
      .statusBarsPadding()
      .navigationBarsPadding()
      .testTag("owner_reviews_screen"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(PureWhite)
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("owner_reviews_back_button")) {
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
          text = "Current Reviews",
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = TextDark,
        )
        Text(
          text = canteenName,
          fontSize = 12.sp,
          color = TextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      IconButton(onClick = { fetchReviews() }) {
        Icon(
          imageVector = Icons.Default.Refresh,
          contentDescription = "Refresh Reviews",
          tint = TextDark,
          modifier = Modifier.size(20.dp),
        )
      }
    }

    HorizontalDivider(thickness = 0.8.dp, color = BorderGray.copy(alpha = 0.6f))

    if (isLoading) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .weight(1f),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator(color = DrawerAmber)
      }
    } else {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .weight(1f)
          .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        item {
          Spacer(Modifier.height(10.dp))
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, BorderGray.copy(alpha = 0.7f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(104.dp),
              ) {
                Text(
                  text = if (totalReviews > 0) String.format(Locale.US, "%.1f", averageRating) else "0.0",
                  fontSize = 36.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = TextDark,
                )
                Row {
                  val filledStars = averageRating.roundToInt().coerceIn(0, 5)
                  repeat(5) { idx ->
                    Icon(
                      imageVector = if (idx < filledStars) Icons.Filled.Star else Icons.Outlined.Star,
                      contentDescription = null,
                      tint = if (idx < filledStars) StarGold else Color(0xFFD1D5DB),
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                  text = "$totalReviews review${if (totalReviews == 1) "" else "s"}",
                  fontSize = 11.5.sp,
                  color = TextMuted,
                )
              }

              Spacer(Modifier.width(16.dp))

              Column(modifier = Modifier.weight(1f)) {
                val denom = totalReviews.coerceAtLeast(1).toFloat()
                (5 downTo 1).forEach { star ->
                  val count = ratingBreakdown[star] ?: reviewsList.count { it.rating == star }
                  RatingBarRow(
                    stars = "${star}★",
                    progress = if (totalReviews > 0) (count / denom).coerceIn(0f, 1f) else 0f,
                    count = count.toString(),
                  )
                }
              }
            }
          }
        }

        if (errorMessage != null) {
          item {
            Card(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
              border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
            ) {
              Text(
                text = errorMessage ?: "Failed to load reviews",
                color = Color(0xFFB91C1C),
                fontSize = 13.sp,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }

        item {
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            items(filterTabs) { tab ->
              val isSelected = tab == selectedFilter
              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(20.dp))
                  .background(if (isSelected) DrawerAmber else PureWhite)
                  .border(1.dp, if (isSelected) DrawerAmber else BorderGray, RoundedCornerShape(20.dp))
                  .clickable { selectedFilter = tab }
                  .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = tab,
                  fontSize = 12.5.sp,
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                  color = if (isSelected) PureWhite else TextDark,
                )
              }
            }
          }
        }

        if (filteredReviews.isEmpty()) {
          item {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .padding(40.dp),
              contentAlignment = Alignment.Center,
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                  imageVector = Icons.Outlined.RateReview,
                  contentDescription = null,
                  tint = TextMuted,
                  modifier = Modifier.size(42.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                  text = if (reviewsList.isEmpty()) "No reviews submitted for $canteenName yet" else "No reviews in this category",
                  fontSize = 14.sp,
                  color = TextMuted,
                )
              }
            }
          }
        } else {
          items(filteredReviews, key = { it.id }) { review ->
            Card(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = PureWhite),
              border = BorderStroke(1.dp, BorderGray.copy(alpha = 0.6f)),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
            ) {
              Column(modifier = Modifier.padding(14.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                      modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(DrawerAmberLight),
                      contentAlignment = Alignment.Center,
                    ) {
                      Text(
                        text = review.studentName.take(1).uppercase(),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = DrawerAmber,
                      )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                      Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                          text = review.studentName,
                          fontSize = 14.sp,
                          fontWeight = FontWeight.Bold,
                          color = TextDark,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        if (review.verified) {
                          Spacer(Modifier.width(4.dp))
                          Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Verified Student",
                            tint = Color(0xFF16A34A),
                            modifier = Modifier.size(13.dp),
                          )
                        }
                      }
                      Text(
                        text = review.dateDisplay,
                        fontSize = 11.sp,
                        color = TextMuted,
                      )
                    }
                  }
                  Row {
                    repeat(5) { i ->
                      Icon(
                        imageVector = if (i < review.rating) Icons.Filled.Star else Icons.Outlined.Star,
                        contentDescription = null,
                        tint = if (i < review.rating) StarGold else Color(0xFFD1D5DB),
                        modifier = Modifier.size(14.dp),
                      )
                    }
                  }
                }

                Spacer(Modifier.height(8.dp))

                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  review.items.forEach { dish ->
                    Box(
                      modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFF3F4F6))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                      Text(
                        text = dish,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextDark,
                      )
                    }
                  }
                }

                if (review.comment.isNotBlank()) {
                  Spacer(Modifier.height(8.dp))
                  Text(
                    text = review.comment,
                    fontSize = 13.5.sp,
                    color = TextDark,
                    lineHeight = 18.sp,
                  )
                }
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

@Composable
private fun RatingBarRow(stars: String, progress: Float, count: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.padding(vertical = 1.5.dp),
  ) {
    Text(
      text = stars,
      fontSize = 11.sp,
      fontWeight = FontWeight.Medium,
      color = TextMuted,
      modifier = Modifier.width(22.dp),
    )
    Spacer(Modifier.width(6.dp))
    LinearProgressIndicator(
      progress = { progress },
      modifier = Modifier
        .weight(1f)
        .height(6.dp)
        .clip(RoundedCornerShape(3.dp)),
      color = StarGold,
      trackColor = Color(0xFFF3F4F6),
    )
    Spacer(Modifier.width(8.dp))
    Text(
      text = count,
      fontSize = 11.sp,
      color = TextMuted,
      modifier = Modifier.width(24.dp),
    )
  }
}
