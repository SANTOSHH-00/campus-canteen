// Food Item Cards: Jetpack Compose cards displaying food dishes, vegetarian tags, prices, and cart controls
package com.kadalisantosh.quickbite.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp
import kotlin.math.absoluteValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kadalisantosh.quickbite.data.FoodItem
import com.kadalisantosh.quickbite.data.PopularBadge
import com.kadalisantosh.quickbite.ui.theme.BlackPrimary
import com.kadalisantosh.quickbite.ui.theme.BorderGray
import com.kadalisantosh.quickbite.ui.theme.CardSurface
import com.kadalisantosh.quickbite.ui.theme.DeliveryOrange
import com.kadalisantosh.quickbite.ui.theme.DeliveryOrangeLight
import com.kadalisantosh.quickbite.ui.theme.DrawerAmber
import com.kadalisantosh.quickbite.ui.theme.DrawerAmberDark
import com.kadalisantosh.quickbite.ui.theme.PureWhite
import com.kadalisantosh.quickbite.ui.theme.RatingStarYellow
import com.kadalisantosh.quickbite.ui.theme.SoftGray
import com.kadalisantosh.quickbite.ui.theme.TextDark
import com.kadalisantosh.quickbite.ui.theme.TextMuted

@Composable
fun ShimmerPlaceholder(modifier: Modifier = Modifier) {
  val transition = rememberInfiniteTransition(label = "shimmer")
  val translateAnim by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1000f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1100, easing = LinearEasing),
      repeatMode = RepeatMode.Restart
    ),
    label = "shimmerTranslate"
  )
  val brush = Brush.linearGradient(
    colors = listOf(
      Color(0xFFE2E8F0),
      Color(0xFFF8FAFC),
      Color(0xFFE2E8F0),
    ),
    start = Offset(translateAnim - 400f, translateAnim - 400f),
    end = Offset(translateAnim, translateAnim)
  )
  Box(modifier = modifier.background(brush))
}

@Composable
private fun FallbackFoodCardView(itemName: String, compact: Boolean) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
  ) {
    Icon(
      imageVector = Icons.Default.Fastfood,
      contentDescription = null,
      tint = Color(0xFF64748B),
      modifier = Modifier.size(if (compact) 20.dp else 24.dp),
    )
    Spacer(modifier = Modifier.height(3.dp))
    Text(
      text = itemName,
      fontSize = if (compact) 11.sp else 12.sp,
      fontWeight = FontWeight.Bold,
      color = TextDark,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/**
 * Clean styled image container that renders images progressively with shimmer skeleton placeholders,
 * eliminating layout jump and gracefully falling back to clean icons on poor/offline networks.
 */
@Composable
fun FoodImagePlaceholder(
  itemName: String,
  modifier: Modifier = Modifier,
  imageUrl: String = "",
  rating: Double? = null,
  compact: Boolean = false,
) {
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(14.dp))
      .background(Color(0xFFF3ECE4))
      .border(1.dp, BorderGray.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
    contentAlignment = Alignment.Center,
  ) {
    if (imageUrl.isNotBlank()) {
      val context = LocalContext.current
      val imageRequest = remember(imageUrl) {
        coil.request.ImageRequest.Builder(context)
          .data(imageUrl)
          .size(360)
          .precision(coil.size.Precision.INEXACT)
          .crossfade(150)
          .allowHardware(true)
          .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
          .diskCachePolicy(coil.request.CachePolicy.ENABLED)
          .build()
      }

      var isLoaded by remember(imageUrl) { mutableStateOf(false) }

      if (!isLoaded) {
        FallbackFoodCardView(itemName = itemName, compact = compact)
      }

      AsyncImage(
        model = imageRequest,
        contentDescription = itemName,
        contentScale = ContentScale.Crop,
        onSuccess = { isLoaded = true },
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      FallbackFoodCardView(itemName = itemName, compact = compact)
    }

    if (rating != null) {
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(top = 6.dp, end = 6.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(PureWhite)
          .border(1.dp, BorderGray, RoundedCornerShape(10.dp))
          .padding(horizontal = 6.dp, vertical = 2.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Default.Star,
            contentDescription = "Rating Star",
            tint = RatingStarYellow,
            modifier = Modifier.size(12.dp),
          )
          Spacer(modifier = Modifier.width(3.dp))
          Text(
            text = rating.toString(),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextDark,
          )
        }
      }
    }
  }
}

/**
 * Hero Steak-Style Banner Card matching the uploaded banner:
 * - RoundedCornerShape(22.dp)
 * - Deep dark background (Color(0xFF141312))
 * - Script tag: "Premium" (Italic Serif gold text)
 * - Headline: "GOURMET BITES.\nPERFECTED." (Bold uppercase white text)
 * - Subtitle: "Handcrafted cuts, expertly grilled & prepared to perfection."
 * - Amber pill button: "ORDER SPECIAL ➔"
 * - Pagination dots at bottom center: ● ○ ○ ○
 * - Plated food image preview on right side
 */
data class FeaturedSpecialSlide(
  val scriptTag: String,
  val headline: String,
  val subtitle: String,
  val buttonText: String,
  val iconEmoji: String,
  val isSandwich: Boolean = false,
)

/**
 * Hero Steak-Style Banner Carousel matching the uploaded banner:
 * - RoundedCornerShape(22.dp)
 * - Deep dark background (Color(0xFF141312))
 * - Script tag: "Premium" / "Chef's Special" (Italic Serif gold text)
 * - Headline: "GOURMET BITES.\nPERFECTED." (Bold uppercase white text)
 * - Subtitle: "Handcrafted cuts, expertly grilled & prepared to perfection."
 * - Amber pill button: "ORDER SPECIAL ➔"
 * - Dynamic pagination dots at bottom center: ● ○ ○ ○
 * - Auto-advances every 3.5 seconds and swipeable while scrolling
 */
@Composable
fun FeaturedSpecialBannerCard(
  onOrderClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val slides = remember {
    listOf(
      FeaturedSpecialSlide(
        scriptTag = "Premium",
        headline = "GOURMET BITES.\nPERFECTED.",
        subtitle = "Handcrafted cuts, expertly grilled & prepared to perfection.",
        buttonText = "ORDER SPECIAL",
        iconEmoji = "🥩",
        isSandwich = false,
      ),
      FeaturedSpecialSlide(
        scriptTag = "Chef's Special",
        headline = "CAMPUS FEAST.\nCRAFTED FRESH.",
        subtitle = "Authentic spices, hot oven bakes & wholesome chef recipes.",
        buttonText = "EXPLORE MENU",
        iconEmoji = "🍱",
        isSandwich = false,
      ),
      FeaturedSpecialSlide(
        scriptTag = "Top Rated",
        headline = "SIZZLING GRILLS.\nBURSTING FLAVOR.",
        subtitle = "Juicy patties, melted cheddar & seasoned golden crusts.",
        buttonText = "TRY NOW",
        iconEmoji = "🍔",
        isSandwich = false,
      ),
      FeaturedSpecialSlide(
        scriptTag = "Quick Bites",
        headline = "SNACK CRAVINGS.\nREADY IN 5 MIN.",
        subtitle = "Crispy street favorites, masala blends & iced coolers.",
        buttonText = "ORDER SNACKS",
        iconEmoji = "🥟",
        isSandwich = false,
      ),
    )
  }

  val pagerState = rememberPagerState(pageCount = { slides.size })

  LaunchedEffect(pagerState) {
    while (true) {
      delay(3800)
      if (!pagerState.isScrollInProgress) {
        val next = (pagerState.currentPage + 1) % slides.size
        pagerState.animateScrollToPage(
          page = next,
          animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        )
      }
    }
  }

  HorizontalPager(
    state = pagerState,
    pageSpacing = 12.dp,
    beyondViewportPageCount = 1,
    modifier = modifier.fillMaxWidth(),
  ) { pageIndex ->
    val slide = slides[pageIndex]

    Card(
      modifier = Modifier
        .fillMaxWidth()
        .graphicsLayer {
          val pageOffset = ((pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction).absoluteValue
          val pageScale = lerp(0.96f, 1.0f, 1f - pageOffset.coerceIn(0f, 1f))
          val pageAlpha = lerp(0.80f, 1.0f, 1f - pageOffset.coerceIn(0f, 1f))
          scaleX = pageScale
          scaleY = pageScale
          alpha = pageAlpha
        }
        .shadow(10.dp, RoundedCornerShape(22.dp)),
      shape = RoundedCornerShape(22.dp),
      colors = CardDefaults.cardColors(containerColor = Color(0xFF141312)),
      border = BorderStroke(1.dp, Color(0xFF2A2826)),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onOrderClick() }
          .padding(top = 20.dp, start = 20.dp, end = 20.dp, bottom = 16.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(
            modifier = Modifier
              .weight(1.15f)
              .padding(end = 12.dp),
          ) {
            Text(
              text = slide.scriptTag,
              fontSize = 18.sp,
              fontFamily = FontFamily.Serif,
              fontStyle = FontStyle.Italic,
              fontWeight = FontWeight.Normal,
              color = Color(0xFFDDA647),
              letterSpacing = 0.5.sp,
            )

            Spacer(modifier = Modifier.height(3.dp))

            Text(
              text = slide.headline,
              fontSize = 21.sp,
              fontWeight = FontWeight.Black,
              color = PureWhite,
              letterSpacing = 0.3.sp,
              lineHeight = 25.sp,
            )

            Spacer(modifier = Modifier.height(7.dp))

            Text(
              text = slide.subtitle,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              color = PureWhite.copy(alpha = 0.82f),
              lineHeight = 16.sp,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
              modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFFBA7A18))
                .clickable { onOrderClick() }
                .padding(horizontal = 16.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = slide.buttonText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = PureWhite,
                letterSpacing = 0.4.sp,
              )
              Spacer(modifier = Modifier.width(7.dp))
              Box(
                modifier = Modifier
                  .size(19.dp)
                  .clip(CircleShape)
                  .background(PureWhite),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                  contentDescription = null,
                  tint = Color(0xFFBA7A18),
                  modifier = Modifier.size(12.dp),
                )
              }
            }
          }

          Box(
            modifier = Modifier
              .weight(0.88f)
              .height(148.dp)
              .clip(RoundedCornerShape(18.dp))
              .background(Color(0xFF22201E)),
            contentAlignment = Alignment.Center,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(slide.iconEmoji, fontSize = 48.sp)
              Spacer(modifier = Modifier.height(5.dp))
              Text(
                text = slide.scriptTag,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = PureWhite.copy(alpha = 0.75f),
              )
            }
          }
        }

        Row(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(top = 14.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          slides.indices.forEach { index ->
            val isCurrent = (pagerState.currentPage == index)
            Box(
              modifier = Modifier
                .size(width = if (isCurrent) 18.dp else 5.dp, height = 5.dp)
                .clip(if (isCurrent) RoundedCornerShape(3.dp) else CircleShape)
                .background(if (isCurrent) Color(0xFFBA7A18) else PureWhite.copy(alpha = 0.45f)),
            )
          }
        }
      }
    }
  }
}

/**
 * Quick Order Big Card (Side-scrolling Carousel Item):
 * - Large image placeholder area at top with prep badge
 * - Dish name, category/description, price
 * - Circular amber '+' button (identical to popular cards)
 */
@Composable
fun QuickOrderCard(
  foodItem: FoodItem,
  onAddToCart: (FoodItem) -> Unit,
  onCardClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier
      .width(285.dp)
      .height(295.dp)
      .clickable { onCardClick() },
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = PureWhite),
    border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.35f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(160.dp),
      ) {
        FoodImagePlaceholder(
          itemName = foodItem.name,
          imageUrl = foodItem.imageUrl,
          modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
        )

        Box(
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(10.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.AccessTime,
              contentDescription = null,
              tint = PureWhite,
              modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = foodItem.prepTime,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = PureWhite,
            )
          }
        }
      }

      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text(
            text = foodItem.name,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = BlackPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          if (foodItem.displaySubtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(1.dp))
            Text(
              text = foodItem.displaySubtitle,
              fontSize = 11.sp,
              fontWeight = FontWeight.Medium,
              color = DrawerAmberDark,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Spacer(modifier = Modifier.height(2.dp))

          val desc = foodItem.description.ifBlank {
            foodItem.displayIngredients.take(3).joinToString(", ").ifBlank {
              foodItem.category.name.replace('_', ' ')
            }
          }
          Text(
            text = desc,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 15.sp,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            if (foodItem.originalPrice != null && foodItem.originalPrice > foodItem.price) {
              Text(
                text = "₹${foodItem.originalPrice}",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted,
                textDecoration = TextDecoration.LineThrough,
              )
            }
            Text(
              text = "₹${foodItem.price}",
              fontSize = 17.sp,
              fontWeight = FontWeight.Black,
              color = BlackPrimary,
            )
          }

          Box(
            modifier = Modifier
              .size(36.dp)
              .shadow(2.dp, CircleShape)
              .clip(CircleShape)
              .background(DrawerAmber)
              .clickable { onAddToCart(foodItem) },
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.Add,
              contentDescription = "Add to Cart",
              tint = PureWhite,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

/**
 * Popular Right Now Big Card (Full Width with Image Placeholder):
 * - Large image placeholder area at top with Bestseller/Chef's Pick/Popular badge and Star rating
 * - Dish name, description, orders count, price
 * - Circular amber '+' button
 */
@Composable
fun PopularCard(
  foodItem: FoodItem,
  onAddToCart: (FoodItem) -> Unit,
  onCardClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val badge = foodItem.popularBadge
  val badgeBgColor = when (badge) {
    PopularBadge.BESTSELLER -> Color(0xFFBA7A18)
    PopularBadge.CHEFS_PICK -> Color(0xFFC07B12)
    PopularBadge.POPULAR -> Color(0xFFA67119)
  }

  Card(
    modifier = modifier
      .fillMaxWidth()
      .clickable { onCardClick() },
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = PureWhite),
    border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.35f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(220.dp),
      ) {
        FoodImagePlaceholder(
          itemName = foodItem.name,
          imageUrl = foodItem.imageUrl,
          modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
        )

        Box(
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(10.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(badgeBgColor)
            .padding(horizontal = 9.dp, vertical = 4.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = badge.displayName,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Black,
            color = PureWhite,
            letterSpacing = 0.5.sp,
          )
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 12.dp),
      ) {
        Text(
          text = foodItem.name,
          fontSize = 16.5.sp,
          fontWeight = FontWeight.ExtraBold,
          color = BlackPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(3.dp))

        val desc = foodItem.description.ifBlank {
          foodItem.displayIngredients.take(3).joinToString(", ")
        }
        Text(
          text = desc,
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
          color = TextMuted,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          lineHeight = 16.sp,
        )

        Spacer(modifier = Modifier.height(6.dp))

        val rawOrders = foodItem.ordersCount.trim()
        val formattedOrders = when {
          rawOrders.isBlank() -> "1.2k orders"
          rawOrders.endsWith("orders", ignoreCase = true) -> rawOrders
          rawOrders.endsWith("order", ignoreCase = true) -> rawOrders
          else -> "$rawOrders orders"
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Default.Star,
            contentDescription = null,
            tint = RatingStarYellow,
            modifier = Modifier.size(13.dp),
          )
          Spacer(modifier = Modifier.width(3.dp))
          Text(
            text = "${foodItem.rating ?: 4.8}",
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = BlackPrimary,
          )
          Text(
            text = " • $formattedOrders",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = TextMuted,
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            if (foodItem.originalPrice != null && foodItem.originalPrice > foodItem.price) {
              Text(
                text = "₹${foodItem.originalPrice}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextMuted,
                textDecoration = TextDecoration.LineThrough,
              )
            }
            Text(
              text = "₹${foodItem.price}",
              fontSize = 17.5.sp,
              fontWeight = FontWeight.Black,
              color = BlackPrimary,
            )
          }

          Box(
            modifier = Modifier
              .size(36.dp)
              .shadow(2.dp, CircleShape)
              .clip(CircleShape)
              .background(DrawerAmber)
              .clickable { onAddToCart(foodItem) },
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.Add,
              contentDescription = "Add to Cart",
              tint = PureWhite,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}


/**
 * Ready In < 10 Minutes Card (Image 2 - Row 3):
 * - Horizontal compact card for 2-column or list display
 */
@Composable
fun ReadyIn10Card(
  foodItem: FoodItem,
  onAddToCart: (FoodItem) -> Unit,
  onCardClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier
      .fillMaxWidth()
      .height(98.dp)
      .clickable { onCardClick() },
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = CardSurface),
    border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.32f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FoodImagePlaceholder(
        itemName = foodItem.name,
        imageUrl = foodItem.imageUrl,
        compact = false,
        modifier = Modifier
          .size(78.dp)
          .clip(RoundedCornerShape(12.dp)),
      )

      Spacer(modifier = Modifier.width(12.dp))

      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxHeight(),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = foodItem.name,
          fontSize = 14.5.sp,
          fontWeight = FontWeight.ExtraBold,
          color = TextDark,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Default.AccessTime,
            contentDescription = "Time",
            tint = TextMuted,
            modifier = Modifier.size(12.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = foodItem.prepTime,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextMuted,
          )
        }

        Text(
          text = "₹${foodItem.price}",
          fontSize = 15.sp,
          fontWeight = FontWeight.ExtraBold,
          color = BlackPrimary,
        )
      }

      Spacer(modifier = Modifier.width(8.dp))

      Box(
        modifier = Modifier
          .size(34.dp)
          .shadow(1.dp, CircleShape)
          .clip(CircleShape)
          .background(DrawerAmber)
          .clickable { onAddToCart(foodItem) },
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.Add,
          contentDescription = "Add to cart",
          tint = PureWhite,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

/**
 * Modern Redesigned "YOUR USUAL" Card:
 * - Appears only when an item has been ordered >= 3 times
 * - Has a Cross (X) icon to minimize / dismiss
 * - Clean, structured layout with food thumbnail, price, count badge and reorder button
 */
@Composable
fun YourUsualBanner(
  onReorder: () -> Unit,
  onDismiss: () -> Unit,
  usualInfo: com.kadalisantosh.quickbite.ui.state.UsualOrderInfo? = null,
  modifier: Modifier = Modifier,
) {
  val itemName = usualInfo?.itemName ?: "Veg Sandwich + Coffee"
  val orderCount = usualInfo?.count ?: 4
  val price = usualInfo?.price ?: 90

  Card(
    modifier = modifier
      .fillMaxWidth()
      .shadow(3.dp, RoundedCornerShape(18.dp)),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = PureWhite),
    border = BorderStroke(0.5.dp, BorderGray.copy(alpha = 0.35f)),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(PureWhite)
        .padding(horizontal = 15.dp, vertical = 13.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(24.dp)
              .clip(CircleShape)
              .background(Color(0xFFFFF7ED)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.Favorite,
              contentDescription = null,
              tint = DrawerAmber,
              modifier = Modifier.size(13.dp),
            )
          }
          Spacer(modifier = Modifier.width(7.dp))
          Text(
            text = "YOUR USUAL",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = BlackPrimary,
            letterSpacing = 0.5.sp,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(Color(0xFFF3ECE4))
              .padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text(
              text = "Ordered ${orderCount}x this week",
              fontSize = 9.5.sp,
              fontWeight = FontWeight.Bold,
              color = TextDark,
            )
          }
        }

        Box(
          modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(SoftGray)
            .clickable { onDismiss() },
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Dismiss",
            tint = TextMuted,
            modifier = Modifier.size(14.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(11.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          FoodImagePlaceholder(
            itemName = itemName,
            imageUrl = usualInfo?.foodItem?.imageUrl ?: "",
            compact = true,
            modifier = Modifier.size(44.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text(
              text = itemName,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
              color = TextDark,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = "₹$price",
              fontSize = 15.sp,
              fontWeight = FontWeight.ExtraBold,
              color = BlackPrimary,
            )
          }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(BlackPrimary)
            .clickable { onReorder() }
            .padding(horizontal = 15.dp, vertical = 8.5.dp),
          contentAlignment = Alignment.Center,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = null,
              tint = PureWhite,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = "Reorder",
              fontSize = 12.5.sp,
              fontWeight = FontWeight.ExtraBold,
              color = PureWhite,
            )
          }
        }
      }
    }
  }
}
