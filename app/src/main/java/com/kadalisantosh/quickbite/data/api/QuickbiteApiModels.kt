// QuickbiteApiModels: Core utility and helper functions
package com.kadalisantosh.quickbite.data.api

import com.kadalisantosh.quickbite.data.CampusBlockCanteen
import com.kadalisantosh.quickbite.data.CartItem
import com.kadalisantosh.quickbite.data.CrowdStatus
import com.kadalisantosh.quickbite.data.FoodCategory
import com.kadalisantosh.quickbite.data.FoodItem
import com.kadalisantosh.quickbite.data.FulfillmentType
import com.kadalisantosh.quickbite.data.NotificationItem
import com.kadalisantosh.quickbite.data.OrderRecord
import com.kadalisantosh.quickbite.data.OrderStatus
import com.kadalisantosh.quickbite.data.firebase.InventoryItem
import com.kadalisantosh.quickbite.ui.state.UserProfile
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun extractEpochFromOrderId(orderId: String?): Long {
  if (orderId.isNullOrBlank()) return 0L
  val regex = Regex("""ORD-(\d{10,14})(?:-\d+)?""")
  val match = regex.find(orderId.trim())
  return match?.groupValues?.get(1)?.toLongOrNull() ?: 0L
}

fun formatUtcToLocalTime(timestampStr: String?): String {
  if (timestampStr.isNullOrBlank()) return ""
  val trimmed = timestampStr.trim()

  if (trimmed.contains("T") || trimmed.endsWith("Z", ignoreCase = true)) {
    val epochMillis = parseIsoOrMillisToEpoch(trimmed)
    if (epochMillis > 0) {
      val localFormat = SimpleDateFormat("h:mm a", Locale.getDefault()).apply {
        timeZone = TimeZone.getTimeZone("Asia/Kolkata")
      }
      return localFormat.format(Date(epochMillis))
    }
  }

  if (trimmed.matches(Regex("""^\d{1,2}:\d{2}\s*(?:AM|PM|am|pm)$""", RegexOption.IGNORE_CASE))) {
    return trimmed
  }

  val timeWithSecondsMatch = Regex("""(\d{1,2}:\d{2}):\d{2}\s*(AM|PM|am|pm)""", RegexOption.IGNORE_CASE).find(trimmed)
  if (timeWithSecondsMatch != null) {
    val h = timeWithSecondsMatch.groupValues[1]
    val ampm = timeWithSecondsMatch.groupValues[2].uppercase()
    return "$h $ampm"
  }

  val simpleTimeMatch = Regex("""(\d{1,2}:\d{2}\s*(?:AM|PM|am|pm))""", RegexOption.IGNORE_CASE).find(trimmed)
  if (simpleTimeMatch != null) {
    return simpleTimeMatch.groupValues[1]
  }

  return try {
    val epochMillis = parseIsoOrMillisToEpoch(trimmed)
    if (epochMillis > 0) {
      val localFormat = SimpleDateFormat("h:mm a", Locale.getDefault()).apply {
        timeZone = TimeZone.getTimeZone("Asia/Kolkata")
      }
      return localFormat.format(Date(epochMillis))
    }
    ""
  } catch (e: Exception) {
    ""
  }
}

fun parseIsoOrMillisToEpoch(timestampStr: String?): Long {
  if (timestampStr.isNullOrBlank()) return 0L
  val trimmed = timestampStr.trim()

  val asLong = trimmed.toLongOrNull()
  if (asLong != null && asLong > 0) return asLong

  if (trimmed.startsWith("ORD-", ignoreCase = true)) {
    val fromId = extractEpochFromOrderId(trimmed)
    if (fromId > 0) return fromId
  }

  val timeOnly = trimmed.removePrefix("Today,").removePrefix("today,").trim()
  if (timeOnly.matches(Regex("""\d{1,2}:\d{2}\s*(?:AM|PM|am|pm)""", RegexOption.IGNORE_CASE))) {
    try {
      val parsedTime = SimpleDateFormat("h:mm a", Locale.US).parse(timeOnly)
      if (parsedTime != null) {
        val cal = Calendar.getInstance()
        val timeCal = Calendar.getInstance().apply { time = parsedTime }
        cal.set(Calendar.HOUR_OF_DAY, timeCal.get(Calendar.HOUR_OF_DAY))
        cal.set(Calendar.MINUTE, timeCal.get(Calendar.MINUTE))
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
      }
    } catch (_: Exception) {}
  }

  try {
    return Instant.parse(trimmed).toEpochMilli()
  } catch (_: Exception) {}
  try {
    return OffsetDateTime.parse(trimmed).toInstant().toEpochMilli()
  } catch (_: Exception) {}

  val isoPatterns = listOf(
    "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
    "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
    "yyyy-MM-dd'T'HH:mm:ss.SSS",
    "yyyy-MM-dd'T'HH:mm:ss'Z'",
    "yyyy-MM-dd'T'HH:mm:ssXXX",
    "yyyy-MM-dd'T'HH:mm:ss",
    "yyyy-MM-dd HH:mm:ss"
  )
  for (pattern in isoPatterns) {
    try {
      val sdf = SimpleDateFormat(pattern, Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }
      val parsed = sdf.parse(trimmed)
      if (parsed != null) return parsed.time
    } catch (_: Exception) {}
  }
  return 0L
}

@JsonClass(generateAdapter = true)
data class StatusHistoryDto(
  @Json(name = "status") val status: String = "",
  @Json(name = "previousStatus") val previousStatus: String? = null,
  @Json(name = "timestamp") val timestamp: String = "",
  @Json(name = "timestampLocal") val timestampLocal: String? = null,
  @Json(name = "changedBy") val changedBy: String? = null,
  @Json(name = "changedByRole") val changedByRole: String? = null,
)

@JsonClass(generateAdapter = true)
data class MongoUserDto(
  @Json(name = "uid") val uid: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "email") val email: String = "",
  @Json(name = "role") val role: String = "student",
  @Json(name = "registrationNumber") val registrationNumber: String = "",
  @Json(name = "department") val department: String = "",
  @Json(name = "avatarId") val avatarId: String = "scholar",
  @Json(name = "fcmToken") val fcmToken: String = "",
  @Json(name = "phone") val phone: String = "",
  @Json(name = "course") val course: String = "",
  @Json(name = "gender") val gender: String = "",
) {
  fun toUserProfile(): UserProfile {
    return UserProfile(
      name = name.ifBlank { "Campus Student" },
      registrationNumber = registrationNumber,
      department = department,
      email = email,
      avatarId = avatarId,
      phone = phone,
      course = course,
      gender = gender,
    )
  }

  companion object {
    fun fromUserProfile(uid: String, profile: UserProfile, fcmToken: String = ""): MongoUserDto {
      return MongoUserDto(
        uid = uid,
        name = profile.name,
        email = profile.email,
        role = "student",
        registrationNumber = profile.registrationNumber,
        department = profile.department,
        avatarId = profile.avatarId,
        fcmToken = fcmToken,
        phone = profile.phone,
        course = profile.course,
      )
    }
  }
}

@JsonClass(generateAdapter = true)
data class MongoOwnerDto(
  @Json(name = "uid") val uid: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "email") val email: String = "",
  @Json(name = "role") val role: String = "owner",
  @Json(name = "canteenAssigned") val canteenAssigned: Boolean = false,
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "block") val block: String = "",
  @Json(name = "phone") val phone: String = "",
  @Json(name = "fcmToken") val fcmToken: String = "",
)

@JsonClass(generateAdapter = true)
data class MongoCanteenDto(
  @Json(name = "id") val id: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "block") val block: String = "",
  @Json(name = "location") val location: String = "",
  @Json(name = "isOpen") val isOpen: Boolean = true,
  @Json(name = "closeReason") val closeReason: String = "",
  @Json(name = "floorInfo") val floorInfo: String = "",
  @Json(name = "specialty") val specialty: String = "",
  @Json(name = "avgWaitMinutes") val avgWaitMinutes: Int = 5,
  @Json(name = "icon") val icon: String = "🏢",
  @Json(name = "imageUrl") val imageUrl: String = "",
  @Json(name = "timings") val timings: String = "7:00 AM – 10:00 PM",
  @Json(name = "packagingCharge") val packagingCharge: Int = 10,
  @Json(name = "taxRate") val taxRate: Double = 0.05,
) {
  fun toCampusBlockCanteen(items: List<FoodItem> = emptyList()): CampusBlockCanteen {
    val (quick, popular, readyIn10) = com.kadalisantosh.quickbite.data.partitionCanteenItems(items)

    val primaryBlocks = block.split(",", "&", "-", " ")
      .mapNotNull { it.trim().filter { char -> char.isDigit() }.toIntOrNull() }
      .ifEmpty { listOf(26, 27) }

    val effectiveIcon = if (icon.isNotBlank() && !icon.contains("?")) icon else if (name.contains("Library", ignoreCase = true) || block.contains("36")) "📚" else "🏢"

    return CampusBlockCanteen(
      id = id,
      name = name,
      betweenBlocks = location.ifBlank { "Block $block" },
      floorInfo = floorInfo.ifBlank { "5th Floor" },
      primaryBlocks = primaryBlocks,
      specialty = specialty.ifBlank { "" },
      crowdStatus = when {
        avgWaitMinutes <= 5 -> CrowdStatus.LOW
        avgWaitMinutes <= 10 -> CrowdStatus.MODERATE
        else -> CrowdStatus.BUSY
      },
      avgWaitMinutes = avgWaitMinutes,
      icon = effectiveIcon,
      rawItems = items,
      quickOrderItems = quick,
      popularItems = popular,
      readyIn10Items = readyIn10,
      isOpen = isOpen,
      closeReason = closeReason.ifBlank { null },
      imageUrl = imageUrl.ifBlank { null },
      timings = timings.ifBlank { "7:00 AM – 10:00 PM" },
      packagingCharge = if (packagingCharge >= 0) packagingCharge else 10,
      taxRatePercent = (taxRate * 100).toInt().coerceIn(0, 28),
    )
  }
}

@JsonClass(generateAdapter = true)
data class MongoAddonDto(
  @Json(name = "name") val name: String = "",
  @Json(name = "price") val price: Int = 0,
)

@JsonClass(generateAdapter = true)
data class MongoItemDto(
  @Json(name = "id") val id: String = "",
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "description") val description: String = "",
  @Json(name = "price") val price: Int = 0,
  @Json(name = "category") val category: String = "QUICK_ORDER",
  @Json(name = "imageUrl") val imageUrl: String = "",
  @Json(name = "cloudinaryPublicId") val cloudinaryPublicId: String? = null,
  @Json(name = "isCustom") val isCustom: Boolean = false,
  @Json(name = "available") val available: Boolean = true,
  @Json(name = "stock") val stock: Int = 100,
  @Json(name = "preparationTime") val preparationTime: String = "5-7 min",
  @Json(name = "prepMinutes") val prepMinutes: Int = 7,
  @Json(name = "rating") val rating: Double = 4.5,
  @Json(name = "reviewCount") val reviewCount: Int = 0,
  @Json(name = "ingredients") val ingredients: List<String> = emptyList(),
  @Json(name = "customizationTitle") val customizationTitle: String = "",
  @Json(name = "customizationOptions") val customizationOptions: List<String> = emptyList(),
  @Json(name = "addons") val addons: List<MongoAddonDto> = emptyList(),
  @Json(name = "isVeg") val isVeg: Boolean? = null,
  @Json(name = "createdAt") val createdAt: String? = null,
) {
  fun toFoodItem(): FoodItem {
    val normalized = category.trim().uppercase().replace(" ", "_")
    val cat = try {
      FoodCategory.valueOf(normalized)
    } catch (e: Exception) {
      FoodCategory.QUICK_ORDER
    }
    val actualVeg = isVeg ?: run {
      val nonVeg = listOf("chicken", "egg", "fish", "mutton", "meat", "pork", "beef", "prawn", "seafood", "wings", "nugget")
      !nonVeg.any { name.contains(it, ignoreCase = true) || description.contains(it, ignoreCase = true) }
    }
    val createdEpoch = try {
      if (!createdAt.isNullOrBlank()) {
        java.time.Instant.parse(createdAt).toEpochMilli()
      } else 0L
    } catch (_: Exception) { 0L }
    return FoodItem(
      id = id,
      name = name,
      price = price,
      prepTime = preparationTime,
      prepMinutes = prepMinutes,
      rating = rating,
      reviewCount = reviewCount,
      category = cat,
      imageLabel = name,
      imageUrl = imageUrl,
      description = description,
      ingredients = ingredients,
      customizationTitle = customizationTitle.ifBlank { "Bread Type" },
      customizationOptions = customizationOptions,
      addons = addons.map { com.kadalisantosh.quickbite.data.FoodAddon(it.name, it.price) },
      isAvailable = available,
      isVeg = actualVeg,
      createdAt = createdEpoch,
    )
  }
}

@JsonClass(generateAdapter = true)
data class MongoReviewDto(
  @Json(name = "id") val id: String = "",
  @Json(name = "orderId") val orderId: String = "",
  @Json(name = "itemId") val itemId: String = "",
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "userId") val userId: String = "",
  @Json(name = "userName") val userName: String = "",
  @Json(name = "rating") val rating: Double = 5.0,
  @Json(name = "comment") val comment: String = "",
  @Json(name = "createdAt") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ItemReviewsResponseDto(
  @Json(name = "itemId") val itemId: String = "",
  @Json(name = "averageRating") val averageRating: Double = 4.5,
  @Json(name = "totalReviews") val totalReviews: Int = 0,
  @Json(name = "reviews") val reviews: List<MongoReviewDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class CreateReviewRequestDto(
  @Json(name = "rating") val rating: Double,
  @Json(name = "comment") val comment: String,
  @Json(name = "userName") val userName: String,
  @Json(name = "userId") val userId: String = "",
  @Json(name = "canteenId") val canteenId: String = "",
)

@JsonClass(generateAdapter = true)
data class CreateReviewResponseDto(
  @Json(name = "success") val success: Boolean = true,
  @Json(name = "averageRating") val averageRating: Double = 4.5,
  @Json(name = "totalReviews") val totalReviews: Int = 0,
  @Json(name = "review") val review: MongoReviewDto? = null,
)

@JsonClass(generateAdapter = true)
data class GenerateDescriptionRequestDto(
  @Json(name = "name") val name: String,
  @Json(name = "category") val category: String = "",
  @Json(name = "ingredients") val ingredients: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GenerateDescriptionResponseDto(
  @Json(name = "description") val description: String = "",
  @Json(name = "modelUsed") val modelUsed: String = "",
)

@JsonClass(generateAdapter = true)
data class OrderReviewResponseDto(
  @Json(name = "hasReviewed") val hasReviewed: Boolean = false,
  @Json(name = "review") val review: MongoReviewDto? = null,
  @Json(name = "success") val success: Boolean = true,
  @Json(name = "message") val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class SubmitOrderReviewRequestDto(
  @Json(name = "orderId") val orderId: String = "",
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "studentId") val studentId: String = "",
  @Json(name = "userName") val userName: String = "",
  @Json(name = "rating") val rating: Double = 5.0,
  @Json(name = "comment") val comment: String = "",
  @Json(name = "reviewText") val reviewText: String = "",
)

@JsonClass(generateAdapter = true)
data class CanteenReviewItemDto(
  @Json(name = "itemId") val itemId: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "quantity") val quantity: Int = 1,
  @Json(name = "price") val price: Int = 0,
  @Json(name = "imageUrl") val imageUrl: String = "",
)

@JsonClass(generateAdapter = true)
data class CanteenReviewDto(
  @Json(name = "id") val id: String = "",
  @Json(name = "orderId") val orderId: String = "",
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "studentId") val studentId: String = "",
  @Json(name = "userName") val userName: String = "Student",
  @Json(name = "rating") val rating: Double = 5.0,
  @Json(name = "comment") val comment: String = "",
  @Json(name = "reviewText") val reviewText: String = "",
  @Json(name = "items") val items: List<CanteenReviewItemDto> = emptyList(),
  @Json(name = "createdAt") val createdAt: String? = null,
  @Json(name = "updatedAt") val updatedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class CanteenReviewsResponseDto(
  @Json(name = "success") val success: Boolean = true,
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "canteenName") val canteenName: String = "",
  @Json(name = "averageRating") val averageRating: Double = 0.0,
  @Json(name = "totalReviews") val totalReviews: Int = 0,
  @Json(name = "ratingBreakdown") val ratingBreakdown: Map<String, Int> = emptyMap(),
  @Json(name = "reviews") val reviews: List<CanteenReviewDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class RepeatOrderItemDto(
  @Json(name = "id") val id: String = "",
  @Json(name = "itemId") val itemId: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "price") val price: Int = 0,
  @Json(name = "historicalPrice") val historicalPrice: Int = 0,
  @Json(name = "quantity") val quantity: Int = 1,
  @Json(name = "prepMinutes") val prepMinutes: Int = 7,
  @Json(name = "imageUrl") val imageUrl: String = "",
  @Json(name = "category") val category: String = "QUICK_ORDER",
  @Json(name = "description") val description: String = "",
  @Json(name = "isAvailable") val isAvailable: Boolean = true,
  @Json(name = "selectedOption") val selectedOption: String? = null,
  @Json(name = "selectedAddons") val selectedAddons: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class RepeatUnavailableItemDto(
  @Json(name = "itemId") val itemId: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "reason") val reason: String = "",
)

@JsonClass(generateAdapter = true)
data class RepeatPriceChangedItemDto(
  @Json(name = "itemId") val itemId: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "oldPrice") val oldPrice: Int = 0,
  @Json(name = "newPrice") val newPrice: Int = 0,
)

@JsonClass(generateAdapter = true)
data class RepeatCanteenDto(
  @Json(name = "id") val id: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "isOpen") val isOpen: Boolean = true,
  @Json(name = "closeReason") val closeReason: String? = null,
  @Json(name = "betweenBlocks") val betweenBlocks: String? = null,
  @Json(name = "floorInfo") val floorInfo: String? = null,
  @Json(name = "location") val location: String? = null,
)

@JsonClass(generateAdapter = true)
data class RepeatOrderCheckResponseDto(
  @Json(name = "success") val success: Boolean = true,
  @Json(name = "canteenClosed") val canteenClosed: Boolean = false,
  @Json(name = "message") val message: String? = null,
  @Json(name = "canteen") val canteen: RepeatCanteenDto? = null,
  @Json(name = "allAvailable") val allAvailable: Boolean = false,
  @Json(name = "noneAvailable") val noneAvailable: Boolean = false,
  @Json(name = "availableItems") val availableItems: List<RepeatOrderItemDto> = emptyList(),
  @Json(name = "unavailableItems") val unavailableItems: List<RepeatUnavailableItemDto> = emptyList(),
  @Json(name = "priceChangedItems") val priceChangedItems: List<RepeatPriceChangedItemDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class MongoOrderItemDto(
  @Json(name = "itemId") val itemId: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "price") val price: Int = 0,
  @Json(name = "quantity") val quantity: Int = 1,
  @Json(name = "prepMinutes") val prepMinutes: Int = 7,
  @Json(name = "imageUrl") val imageUrl: String? = null,
  @Json(name = "selectedOption") val selectedOption: String? = null,
  @Json(name = "selectedAddons") val selectedAddons: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class MongoOrderDto(
  @Json(name = "orderId") val orderId: String = "",
  @Json(name = "studentId") val studentId: String = "",
  @Json(name = "studentName") val studentName: String = "",
  @Json(name = "studentPhone") val studentPhone: String = "",
  @Json(name = "studentCourse") val studentCourse: String = "",
  @Json(name = "studentRollNumber") val studentRollNumber: String? = null,
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "items") val items: List<MongoOrderItemDto> = emptyList(),
  @Json(name = "totalAmount") val totalAmount: Int = 0,
  @Json(name = "status") val status: String = "PREPARING",
  @Json(name = "paymentStatus") val paymentStatus: String = "PAID",
  @Json(name = "paymentMethod") val paymentMethod: String? = "RAZORPAY",
  @Json(name = "razorpayOrderId") val razorpayOrderId: String? = null,
  @Json(name = "razorpayPaymentId") val razorpayPaymentId: String? = null,
  @Json(name = "razorpaySignature") val razorpaySignature: String? = null,
  @Json(name = "tokenNumber") val tokenNumber: String = "",
  @Json(name = "pickupPreference") val pickupPreference: String = "Pickup ASAP",
  @Json(name = "pickupCanteenName") val pickupCanteenName: String = "",
  @Json(name = "pickupLocation") val pickupLocation: String = "",
  @Json(name = "pickupCounter") val pickupCounter: String = "Counter 1",
  @Json(name = "estimatedReadyTime") val estimatedReadyTime: String = "",
  @Json(name = "customerPickupTime") val customerPickupTime: String? = null,
  @Json(name = "estimatedCompletionTime") val estimatedCompletionTime: String? = null,
  @Json(name = "orderDate") val orderDate: String? = null,
  @Json(name = "orderTime") val orderTime: String? = null,
  @Json(name = "orderPlacedAtLocal") val orderPlacedAtLocal: String? = null,
  @Json(name = "confirmedAtLocal") val confirmedAtLocal: String? = null,
  @Json(name = "preparingAtLocal") val preparingAtLocal: String? = null,
  @Json(name = "readyAtLocal") val readyAtLocal: String? = null,
  @Json(name = "pickedUpAtLocal") val pickedUpAtLocal: String? = null,
  @Json(name = "completedAtLocal") val completedAtLocal: String? = null,
  @Json(name = "cancelledAtLocal") val cancelledAtLocal: String? = null,
  @Json(name = "orderPlacedAt") val orderPlacedAt: String? = null,
  @Json(name = "confirmedAt") val confirmedAt: String? = null,
  @Json(name = "preparingAt") val preparingAt: String? = null,
  @Json(name = "readyAt") val readyAt: String? = null,
  @Json(name = "pickedUpAt") val pickedUpAt: String? = null,
  @Json(name = "completedAt") val completedAt: String? = null,
  @Json(name = "cancelledAt") val cancelledAt: String? = null,
  @Json(name = "createdAt") val createdAt: String? = null,
  @Json(name = "qrDataUrl") val qrDataUrl: String? = null,
  @Json(name = "verificationToken") val verificationToken: String? = null,
  @Json(name = "barcodeFormat") val barcodeFormat: String? = "CODE128",
  @Json(name = "barcodeStatus") val barcodeStatus: String? = "ACTIVE",
  @Json(name = "barcodeDataUrl") val barcodeDataUrl: String? = null,
  @Json(name = "collectedAt") val collectedAt: String? = null,
  @Json(name = "collectedBy") val collectedBy: String? = null,
  @Json(name = "verificationExpiresAt") val verificationExpiresAt: String? = null,
  @Json(name = "rejectionReason") val rejectionReason: String? = null,
  @Json(name = "rejectedAt") val rejectedAt: String? = null,
  @Json(name = "acceptedAt") val acceptedAt: String? = null,
  @Json(name = "refundStatus") val refundStatus: String? = null,
  @Json(name = "fulfillmentType") val fulfillmentType: String? = "TAKEAWAY",
  @Json(name = "itemsSubtotal") val itemsSubtotal: Int = 0,
  @Json(name = "packagingCharge") val packagingCharge: Int = 0,
  @Json(name = "taxAmount") val taxAmount: Int = 0,
  @Json(name = "isScheduled") val isScheduled: Boolean = false,
  @Json(name = "scheduledPickupTime") val scheduledPickupTime: String? = null,
  @Json(name = "statusHistory") val statusHistory: List<StatusHistoryDto> = emptyList(),
  @Json(name = "review") val review: MongoReviewDto? = null,
) {
  fun toOrderRecord(): OrderRecord {
    val parsedStatus = when (status.uppercase().trim()) {
      "PENDING", "WAITING", "ORDER_PLACED" -> OrderStatus.PENDING
      "NEW" -> OrderStatus.PENDING
      "ACCEPTED", "CONFIRMED" -> OrderStatus.ACCEPTED
      "PREPARING" -> OrderStatus.PREPARING
      "READY" -> OrderStatus.READY
      "COMPLETED", "PICKED_UP", "COLLECTED" -> OrderStatus.COMPLETED
      "CANCELLED" -> OrderStatus.CANCELLED
      "REJECTED" -> OrderStatus.REJECTED
      else -> OrderStatus.PENDING
    }

    val cartItems = items.map { itemDto ->
      CartItem(
        foodItem = FoodItem(
          id = itemDto.itemId,
          name = itemDto.name,
          price = itemDto.price,
          prepTime = "${itemDto.prepMinutes} min",
          prepMinutes = if (itemDto.prepMinutes > 0) itemDto.prepMinutes else 7,
          category = FoodCategory.QUICK_ORDER,
          imageLabel = itemDto.name,
          imageUrl = itemDto.imageUrl ?: "",
        ),
        quantity = itemDto.quantity,
        selectedOption = itemDto.selectedOption,
      )
    }

    val placedLocalTime = orderPlacedAtLocal?.ifBlank { null }
      ?: orderTime?.ifBlank { null }
      ?: formatUtcToLocalTime(orderPlacedAt ?: createdAt).ifBlank {
        val fallbackEpoch = extractEpochFromOrderId(orderId)
        if (fallbackEpoch > 0) SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(fallbackEpoch)) else ""
      }
    val confirmedLocalTime = confirmedAtLocal?.ifBlank { null }
      ?: formatUtcToLocalTime(confirmedAt)
    val acceptedLocalTime = acceptedAt?.ifBlank { null }
      ?: statusHistory.find { it.status.equals("ACCEPTED", ignoreCase = true) }?.let {
        it.timestampLocal?.ifBlank { null } ?: formatUtcToLocalTime(it.timestamp)
      } ?: confirmedLocalTime
    val preparingLocalTime = preparingAtLocal?.ifBlank { null }
      ?: formatUtcToLocalTime(preparingAt).ifBlank {
        statusHistory.find { it.status.equals("PREPARING", ignoreCase = true) }?.let {
          it.timestampLocal?.ifBlank { null } ?: formatUtcToLocalTime(it.timestamp)
        } ?: ""
      }
    val readyLocalTime = readyAtLocal?.ifBlank { null }
      ?: formatUtcToLocalTime(readyAt).ifBlank {
        statusHistory.find { it.status.equals("READY", ignoreCase = true) }?.let {
          it.timestampLocal?.ifBlank { null } ?: formatUtcToLocalTime(it.timestamp)
        } ?: ""
      }
    val completedLocalTime = completedAtLocal?.ifBlank { null }
      ?: formatUtcToLocalTime(completedAt).ifBlank {
        statusHistory.find { it.status.equals("COMPLETED", ignoreCase = true) }?.let {
          it.timestampLocal?.ifBlank { null } ?: formatUtcToLocalTime(it.timestamp)
        } ?: ""
      }

    val displayOrderTime = if (placedLocalTime.isNotBlank()) "Today, $placedLocalTime" else "Today"

    val effectiveCustomerPickup = customerPickupTime?.ifBlank { null }
      ?: if (pickupPreference.contains("at ", ignoreCase = true)) pickupPreference.substringAfter("at ").trim()
      else if (pickupPreference.contains("ASAP", ignoreCase = true)) "ASAP" else "ASAP"
    val effectiveCompletion = estimatedCompletionTime?.ifBlank { null }
      ?: estimatedReadyTime.ifBlank { "Ready soon" }

    val placedEpoch = parseIsoOrMillisToEpoch(orderPlacedAt ?: createdAt).let {
      if (it > 0) it else extractEpochFromOrderId(orderId)
    }
    val effectiveOrderDate = orderDate?.ifBlank { null }
      ?: if (placedEpoch > 0) SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(placedEpoch)) else ""

    val parsedFulfillment = if (fulfillmentType?.equals("DINE_IN", ignoreCase = true) == true) {
      FulfillmentType.DINE_IN
    } else {
      FulfillmentType.TAKEAWAY
    }

    return OrderRecord(
      id = orderId,
      tokenNumber = tokenNumber.ifBlank { "042" },
      items = cartItems,
      totalPrice = totalAmount,
      status = parsedStatus,
      orderTime = displayOrderTime,
      estimatedReadyTime = effectiveCompletion,
      customerPickupTime = effectiveCustomerPickup,
      estimatedCompletionTime = effectiveCompletion,
      pickupCanteenName = pickupCanteenName.ifBlank { "Campus Canteen" },
      pickupLocation = pickupLocation.ifBlank { "Counter 1" },
      pickupPreference = pickupPreference,
      pickupCounter = pickupCounter.ifBlank { "Counter 1" },
      canteenId = canteenId.ifBlank { "canteen_33" },
      orderPlacedAt = placedLocalTime,
      confirmedAt = confirmedLocalTime,
      preparingAt = preparingLocalTime,
      readyAt = readyLocalTime,
      completedAt = completedLocalTime,
      acceptedAt = acceptedLocalTime,
      rejectedAt = rejectedAt ?: "",
      rejectionReason = rejectionReason ?: "",
      refundStatus = refundStatus ?: "",
      fulfillmentType = parsedFulfillment,
      packagingCharge = packagingCharge,
      taxAmount = taxAmount,
      itemsSubtotal = itemsSubtotal,
      isScheduled = isScheduled || (effectiveCustomerPickup.isNotBlank() && !effectiveCustomerPickup.contains("ASAP", ignoreCase = true)),
      scheduledPickupTime = scheduledPickupTime ?: effectiveCustomerPickup,
      placedEpoch = placedEpoch,
      orderDate = effectiveOrderDate,
    )
  }

  companion object {
    fun fromOrderRecord(
      record: OrderRecord,
      studentId: String,
      studentName: String,
      canteenId: String,
      studentPhone: String = "",
      studentCourse: String = "",
      pickupCounter: String = "Counter 1",
    ): MongoOrderDto {
      val itemDtos = record.items.map { cart ->
        MongoOrderItemDto(
          itemId = cart.foodItem.id,
          name = cart.foodItem.name,
          price = cart.unitPrice,
          quantity = cart.quantity,
          prepMinutes = if (cart.foodItem.prepMinutes > 0) cart.foodItem.prepMinutes else 7,
          selectedOption = cart.selectedOption,
          selectedAddons = cart.selectedAddons.map { it.name },
        )
      }

      return MongoOrderDto(
        orderId = record.id,
        studentId = studentId,
        studentName = studentName,
        studentPhone = studentPhone,
        studentCourse = studentCourse,
        canteenId = canteenId,
        items = itemDtos,
        totalAmount = record.totalPrice,
        status = record.status.name,
        paymentStatus = "PAID",
        tokenNumber = record.tokenNumber,
        pickupPreference = record.pickupPreference,
        customerPickupTime = record.customerPickupTime.ifBlank {
          if (record.pickupPreference.contains("at ", ignoreCase = true)) record.pickupPreference.substringAfter("at ").trim() else "ASAP"
        },
        estimatedCompletionTime = record.estimatedCompletionTime.ifBlank { record.estimatedReadyTime },
        pickupCanteenName = record.pickupCanteenName,
        pickupLocation = record.pickupLocation,
        pickupCounter = pickupCounter,
        estimatedReadyTime = record.estimatedReadyTime,
      )
    }
  }
}

@JsonClass(generateAdapter = true)
data class MongoInventoryDto(
  @Json(name = "_id") val id: String? = null,
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "icon") val icon: String = "📦",
  @Json(name = "quantity") val quantity: Double = 0.0,
  @Json(name = "unit") val unit: String = "pcs",
  @Json(name = "lowStockThreshold") val lowStockThreshold: Double = 5.0,
) {
  fun toInventoryItem(): InventoryItem {
    return InventoryItem(
      id = id ?: "",
      canteenId = canteenId,
      name = name,
      icon = icon,
      quantity = quantity,
      unit = unit,
      lowStockThreshold = lowStockThreshold,
    )
  }
}

@JsonClass(generateAdapter = true)
data class MongoNotificationDto(
  @Json(name = "notificationId") val notificationId: String = "",
  @Json(name = "userId") val userId: String = "",
  @Json(name = "title") val title: String = "",
  @Json(name = "message") val message: String = "",
  @Json(name = "type") val type: String = "ORDER_UPDATE",
  @Json(name = "orderId") val orderId: String = "",
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "read") val read: Boolean = false,
) {
  fun toNotificationItem(): NotificationItem {
    val now = System.currentTimeMillis()
    val arrivalTime = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(now))
    return NotificationItem(
      id = notificationId,
      title = title,
      message = message,
      timeAgo = "Just now",
      isUnread = !read,
      timestamp = now,
      arrivalTimeFormatted = arrivalTime,
    )
  }
}

@JsonClass(generateAdapter = true)
data class StatusUpdateDto(
  @Json(name = "status") val status: String? = null,
  @Json(name = "isOpen") val isOpen: Boolean? = null,
  @Json(name = "closeReason") val closeReason: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProfileUpdateDto(
  @Json(name = "imageUrl") val imageUrl: String? = null,
  @Json(name = "timings") val timings: String? = null,
  @Json(name = "isOpen") val isOpen: Boolean? = null,
  @Json(name = "closeReason") val closeReason: String? = null,
)

@JsonClass(generateAdapter = true)
data class StockUpdateDto(
  @Json(name = "available") val available: Boolean,
  @Json(name = "stock") val stock: Int,
)

@JsonClass(generateAdapter = true)
data class AvailabilityUpdateDto(
  @Json(name = "available") val available: Boolean,
  @Json(name = "canteenId") val canteenId: String? = null,
)

@JsonClass(generateAdapter = true)
data class InventoryQuantityDto(
  @Json(name = "quantity") val quantity: Double,
)

@JsonClass(generateAdapter = true)
data class FcmTokenDto(
  @Json(name = "fcmToken") val fcmToken: String,
)

@JsonClass(generateAdapter = true)
data class LoginRequestDto(
  @Json(name = "email") val email: String,
  @Json(name = "password") val password: String,
)

@JsonClass(generateAdapter = true)
data class RegisterRequestDto(
  @Json(name = "name") val name: String,
  @Json(name = "email") val email: String,
  @Json(name = "password") val password: String,
  @Json(name = "registrationNumber") val registrationNumber: String = "",
  @Json(name = "department") val department: String = "",
  @Json(name = "avatarId") val avatarId: String = "scholar",
  @Json(name = "phone") val phone: String = "",
  @Json(name = "course") val course: String = "",
  @Json(name = "gender") val gender: String = "",
)

@JsonClass(generateAdapter = true)
data class LoginResponseDto(
  @Json(name = "success") val success: Boolean = true,
  @Json(name = "token") val token: String = "",
  @Json(name = "user") val user: MongoUserDto? = null,
  @Json(name = "error") val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class ForgotPasswordRequestDto(
  @Json(name = "email") val email: String,
)

@JsonClass(generateAdapter = true)
data class ResetPasswordRequestDto(
  @Json(name = "token") val token: String,
  @Json(name = "email") val email: String,
  @Json(name = "newPassword") val newPassword: String,
)

@JsonClass(generateAdapter = true)
data class SimpleMessageResponseDto(
  @Json(name = "success") val success: Boolean = true,
  @Json(name = "message") val message: String? = null,
  @Json(name = "token") val token: String? = null,
  @Json(name = "resetUrl") val resetUrl: String? = null,
  @Json(name = "error") val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class OwnerLoginRequestDto(
  @Json(name = "email") val email: String,
  @Json(name = "password") val password: String,
)

@JsonClass(generateAdapter = true)
data class OwnerLoginResponseDto(
  @Json(name = "success") val success: Boolean = true,
  @Json(name = "message") val message: String? = null,
  @Json(name = "email") val email: String? = null,
  @Json(name = "owner") val owner: MongoOwnerDto? = null,
  @Json(name = "otp") val otp: String? = null,
  @Json(name = "error") val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class OwnerVerifyOtpRequestDto(
  @Json(name = "email") val email: String,
  @Json(name = "otp") val otp: String,
)

@JsonClass(generateAdapter = true)
data class OwnerAuthSuccessResponseDto(
  @Json(name = "success") val success: Boolean = true,
  @Json(name = "message") val message: String? = null,
  @Json(name = "token") val token: String = "",
  @Json(name = "owner") val owner: MongoOwnerDto? = null,
  @Json(name = "error") val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class OwnerResendOtpRequestDto(
  @Json(name = "email") val email: String,
)

@JsonClass(generateAdapter = true)
data class ImageUploadResponseDto(
  @Json(name = "success") val success: Boolean = true,
  @Json(name = "imageUrl") val imageUrl: String = "",
  @Json(name = "cloudinaryPublicId") val cloudinaryPublicId: String? = null,
  @Json(name = "error") val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class CanteenQueueDto(
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "queueCount") val queueCount: Int = 0,
  @Json(name = "avgWaitMinutes") val avgWaitMinutes: Int = 5,
  @Json(name = "activeOrdersCount") val activeOrdersCount: Int = 0,
)

@JsonClass(generateAdapter = true)
data class CartQueueItemRequestDto(
  @Json(name = "itemId") val itemId: String,
  @Json(name = "name") val name: String,
  @Json(name = "quantity") val quantity: Int = 1,
)

@JsonClass(generateAdapter = true)
data class CartQueueRequestDto(
  @Json(name = "canteenId") val canteenId: String,
  @Json(name = "items") val items: List<CartQueueItemRequestDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class CartItemQueueInfoDto(
  @Json(name = "itemId") val itemId: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "quantity") val quantity: Int = 1,
  @Json(name = "queuePosition") val queuePosition: Int = 1,
  @Json(name = "similarOrdersAhead") val similarOrdersAhead: Int = 0,
  @Json(name = "similarItemsAhead") val similarItemsAhead: Int = 0,
  @Json(name = "estWaitMinutes") val estWaitMinutes: Int = 5,
  @Json(name = "estimatedReadyTime") val estimatedReadyTime: String = "",
)

@JsonClass(generateAdapter = true)
data class CartQueueResponseDto(
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "primaryItemName") val primaryItemName: String = "",
  @Json(name = "queuePosition") val queuePosition: Int = 1,
  @Json(name = "queueNumber") val queueNumber: Int = 1,
  @Json(name = "ordersAhead") val ordersAhead: Int = 0,
  @Json(name = "similarOrdersAhead") val similarOrdersAhead: Int = 0,
  @Json(name = "similarItemsAhead") val similarItemsAhead: Int = 0,
  @Json(name = "distinctCustomersAhead") val distinctCustomersAhead: Int = 0,
  @Json(name = "totalRemainingAheadMinutes") val totalRemainingAheadMinutes: Int = 0,
  @Json(name = "cartPrepMinutes") val cartPrepMinutes: Int = 0,
  @Json(name = "estWaitMinutes") val estWaitMinutes: Int = 5,
  @Json(name = "estimatedCompletionTime") val estimatedCompletionTime: String = "",
  @Json(name = "estimatedCompletionAt") val estimatedCompletionAt: String? = null,
  @Json(name = "currentServerTime") val currentServerTime: String? = null,
  @Json(name = "headline") val headline: String = "",
  @Json(name = "workloadSummary") val workloadSummary: String = "",
  @Json(name = "itemsQueue") val itemsQueue: List<CartItemQueueInfoDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class OrderQueuePositionDto(
  @Json(name = "orderId") val orderId: String = "",
  @Json(name = "tokenNumber") val tokenNumber: String = "",
  @Json(name = "status") val status: String = "",
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "queuePosition") val queuePosition: Int = 1,
  @Json(name = "queueNumber") val queueNumber: Int = 1,
  @Json(name = "ordersAhead") val ordersAhead: Int = 0,
  @Json(name = "similarOrdersAhead") val similarOrdersAhead: Int = 0,
  @Json(name = "similarItemsAhead") val similarItemsAhead: Int = 0,
  @Json(name = "distinctCustomersAhead") val distinctCustomersAhead: Int = 0,
  @Json(name = "totalRemainingAheadMinutes") val totalRemainingAheadMinutes: Int = 0,
  @Json(name = "currentOrderPrepMinutes") val currentOrderPrepMinutes: Int = 0,
  @Json(name = "primaryItemName") val primaryItemName: String = "",
  @Json(name = "itemSummary") val itemSummary: String = "",
  @Json(name = "workloadSummary") val workloadSummary: String = "",
  @Json(name = "estWaitMinutes") val estWaitMinutes: Int = 5,
  @Json(name = "estimatedCompletionTime") val estimatedCompletionTime: String = "",
  @Json(name = "estimatedCompletionAt") val estimatedCompletionAt: String? = null,
  @Json(name = "currentServerTime") val currentServerTime: String? = null,
  @Json(name = "customerPickupTime") val customerPickupTime: String? = null,
  @Json(name = "message") val message: String = "",
  @Json(name = "orderDate") val orderDate: String? = null,
  @Json(name = "orderTime") val orderTime: String? = null,
  @Json(name = "orderPlacedAtLocal") val orderPlacedAtLocal: String? = null,
  @Json(name = "confirmedAtLocal") val confirmedAtLocal: String? = null,
  @Json(name = "preparingAtLocal") val preparingAtLocal: String? = null,
  @Json(name = "readyAtLocal") val readyAtLocal: String? = null,
  @Json(name = "completedAtLocal") val completedAtLocal: String? = null,
  @Json(name = "cancelledAtLocal") val cancelledAtLocal: String? = null,
  @Json(name = "orderPlacedAt") val orderPlacedAt: String? = null,
  @Json(name = "confirmedAt") val confirmedAt: String? = null,
  @Json(name = "preparingAt") val preparingAt: String? = null,
  @Json(name = "readyAt") val readyAt: String? = null,
  @Json(name = "completedAt") val completedAt: String? = null,
  @Json(name = "cancelledAt") val cancelledAt: String? = null,
  @Json(name = "statusHistory") val statusHistory: List<StatusHistoryDto> = emptyList(),
  @Json(name = "review") val review: MongoReviewDto? = null,
)

@JsonClass(generateAdapter = true)
data class UserFavoritesResponseDto(
  @Json(name = "favorites") val favorites: List<String> = emptyList(),
)


@JsonClass(generateAdapter = true)
data class OrderQrResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "code") val code: String? = null,
  @Json(name = "message") val message: String? = null,
  @Json(name = "orderId") val orderId: String? = null,
  @Json(name = "tokenNumber") val tokenNumber: String? = null,
  @Json(name = "canteenId") val canteenId: String? = null,
  @Json(name = "pickupCanteenName") val pickupCanteenName: String? = null,
  @Json(name = "pickupCounter") val pickupCounter: String? = null,
  @Json(name = "status") val status: String? = null,
  @Json(name = "qrDataUrl") val qrDataUrl: String? = null,
  @Json(name = "rawToken") val rawToken: String? = null,
  @Json(name = "expiresAt") val expiresAt: String? = null,
  @Json(name = "validityMinutes") val validityMinutes: Int? = null,
  @Json(name = "error") val error: String? = null,
  @Json(name = "pickedUpAt") val pickedUpAt: String? = null,
  @Json(name = "pickedUpAtLocal") val pickedUpAtLocal: String? = null,
)

@JsonClass(generateAdapter = true)
data class VerifyQrRequestDto(
  @Json(name = "token") val token: String,
)

@JsonClass(generateAdapter = true)
data class VerifyQrResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "code") val code: String? = null,
  @Json(name = "message") val message: String? = null,
  @Json(name = "order") val order: MongoOrderDto? = null,
  @Json(name = "verification") val verification: Map<String, @JvmSuppressWildcards Any?>? = null,
  @Json(name = "error") val error: String? = null,
  @Json(name = "currentStatus") val currentStatus: String? = null,
)


@JsonClass(generateAdapter = true)
data class OrderBarcodeResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "code") val code: String? = null,
  @Json(name = "message") val message: String? = null,
  @Json(name = "orderId") val orderId: String? = null,
  @Json(name = "tokenNumber") val tokenNumber: String? = null,
  @Json(name = "verificationToken") val verificationToken: String? = null,
  @Json(name = "barcodeFormat") val barcodeFormat: String? = "CODE128",
  @Json(name = "barcodeStatus") val barcodeStatus: String? = "ACTIVE",
  @Json(name = "barcodeDataUrl") val barcodeDataUrl: String? = null,
  @Json(name = "status") val status: String? = null,
  @Json(name = "orderDate") val orderDate: String? = null,
  @Json(name = "orderTime") val orderTime: String? = null,
  @Json(name = "orderPlacedAtLocal") val orderPlacedAtLocal: String? = null,
  @Json(name = "items") val items: List<MongoOrderItemDto> = emptyList(),
  @Json(name = "totalAmount") val totalAmount: Double = 0.0,
  @Json(name = "canteenId") val canteenId: String? = null,
  @Json(name = "pickupCanteenName") val pickupCanteenName: String? = null,
  @Json(name = "pickupCounter") val pickupCounter: String? = null,
  @Json(name = "instruction") val instruction: String? = "Show this barcode to the canteen owner when collecting your order.",
  @Json(name = "collectedAt") val collectedAt: String? = null,
  @Json(name = "collectedAtLocal") val collectedAtLocal: String? = null,
  @Json(name = "collectedBy") val collectedBy: String? = null,
  @Json(name = "error") val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class VerifyBarcodeRequestDto(
  @Json(name = "token") val token: String,
)

@JsonClass(generateAdapter = true)
data class VerifyBarcodeResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "code") val code: String? = null,
  @Json(name = "message") val message: String? = null,
  @Json(name = "statusMessage") val statusMessage: String? = null,
  @Json(name = "eligibleForPickup") val eligibleForPickup: Boolean = false,
  @Json(name = "order") val order: MongoOrderDto? = null,
  @Json(name = "error") val error: String? = null,
  @Json(name = "currentStatus") val currentStatus: String? = null,
  @Json(name = "collectedAt") val collectedAt: String? = null,
  @Json(name = "collectedAtLocal") val collectedAtLocal: String? = null,
  @Json(name = "collectedBy") val collectedBy: String? = null,
)

@JsonClass(generateAdapter = true)
data class ConfirmPickupRequestDto(
  @Json(name = "token") val token: String? = null,
  @Json(name = "orderId") val orderId: String? = null,
)

@JsonClass(generateAdapter = true)
data class ConfirmPickupResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "code") val code: String? = null,
  @Json(name = "message") val message: String? = null,
  @Json(name = "order") val order: MongoOrderDto? = null,
  @Json(name = "error") val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiChatMessageDto(
  @Json(name = "role") val role: String,
  @Json(name = "content") val content: String,
)

@JsonClass(generateAdapter = true)
data class AiCartItemInputDto(
  @Json(name = "itemId") val itemId: String,
  @Json(name = "name") val name: String,
  @Json(name = "price") val price: Double,
  @Json(name = "quantity") val quantity: Int,
)

@JsonClass(generateAdapter = true)
data class AiChatRequestDto(
  @Json(name = "message") val message: String,
  @Json(name = "canteenId") val canteenId: String? = null,
  @Json(name = "conversationHistory") val conversationHistory: List<AiChatMessageDto>? = null,
  @Json(name = "studentId") val studentId: String? = null,
  @Json(name = "cartItems") val cartItems: List<AiCartItemInputDto>? = null,
  @Json(name = "cartCanteenId") val cartCanteenId: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiRecommendedItemDto(
  @Json(name = "id") val id: String = "",
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "canteenName") val canteenName: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "price") val price: Double = 0.0,
  @Json(name = "category") val category: String = "",
  @Json(name = "imageUrl") val imageUrl: String = "",
  @Json(name = "prepTime") val prepTime: String = "",
  @Json(name = "rating") val rating: Double = 4.5,
  @Json(name = "available") val available: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class AiOrderItemDto(
  @Json(name = "itemId") val itemId: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "quantity") val quantity: Int = 1,
  @Json(name = "price") val price: Double = 0.0,
)

@JsonClass(generateAdapter = true)
data class AiTrackedOrderDto(
  @Json(name = "orderId") val orderId: String = "",
  @Json(name = "tokenNumber") val tokenNumber: String = "",
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "canteenName") val canteenName: String = "",
  @Json(name = "status") val status: String = "",
  @Json(name = "paymentStatus") val paymentStatus: String = "PAID",
  @Json(name = "paymentMethod") val paymentMethod: String? = "RAZORPAY",
  @Json(name = "razorpayOrderId") val razorpayOrderId: String? = null,
  @Json(name = "razorpayPaymentId") val razorpayPaymentId: String? = null,
  @Json(name = "razorpaySignature") val razorpaySignature: String? = null,
  @Json(name = "totalAmount") val totalAmount: Double = 0.0,
  @Json(name = "orderDate") val orderDate: String = "",
  @Json(name = "estimatedReadyTime") val estimatedReadyTime: String = "",
  @Json(name = "estimatedPrepMinutes") val estimatedPrepMinutes: Int? = null,
  @Json(name = "pickupLocation") val pickupLocation: String = "",
  @Json(name = "itemsSummary") val itemsSummary: String = "",
  @Json(name = "items") val items: List<AiOrderItemDto> = emptyList(),
  @Json(name = "statusExplanation") val statusExplanation: String = "",
)

@JsonClass(generateAdapter = true)
data class AiCartItemDto(
  @Json(name = "itemId") val itemId: String = "",
  @Json(name = "id") val id: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "price") val price: Double = 0.0,
  @Json(name = "quantity") val quantity: Int = 1,
  @Json(name = "subtotal") val subtotal: Double = 0.0,
  @Json(name = "imageUrl") val imageUrl: String = "",
  @Json(name = "available") val available: Boolean = true,
  @Json(name = "prepTime") val prepTime: String = "",
  @Json(name = "canteenId") val canteenId: String = "",
)

@JsonClass(generateAdapter = true)
data class AiCartStateDto(
  @Json(name = "isEmpty") val isEmpty: Boolean = true,
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "canteenName") val canteenName: String = "",
  @Json(name = "itemCount") val itemCount: Int = 0,
  @Json(name = "items") val items: List<AiCartItemDto> = emptyList(),
  @Json(name = "itemsSubtotal") val itemsSubtotal: Double = 0.0,
  @Json(name = "packagingCharge") val packagingCharge: Double = 0.0,
  @Json(name = "taxAmount") val taxAmount: Double = 0.0,
  @Json(name = "totalAmount") val totalAmount: Double = 0.0,
)

@JsonClass(generateAdapter = true)
data class AiCheckoutSummaryDto(
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "canteenName") val canteenName: String = "",
  @Json(name = "fulfillmentType") val fulfillmentType: String = "TAKEAWAY",
  @Json(name = "pickupTime") val pickupTime: String = "ASAP",
  @Json(name = "items") val items: List<AiCartItemDto> = emptyList(),
  @Json(name = "itemsSubtotal") val itemsSubtotal: Double = 0.0,
  @Json(name = "packagingCharge") val packagingCharge: Double = 0.0,
  @Json(name = "taxAmount") val taxAmount: Double = 0.0,
  @Json(name = "totalAmount") val totalAmount: Double = 0.0,
)

@JsonClass(generateAdapter = true)
data class AiCartActionRequestDto(
  @Json(name = "action") val action: String,
  @Json(name = "dishNameOrId") val dishNameOrId: String? = null,
  @Json(name = "quantity") val quantity: Int? = null,
  @Json(name = "canteenId") val canteenId: String? = null,
  @Json(name = "fulfillmentType") val fulfillmentType: String? = null,
  @Json(name = "cartItems") val cartItems: List<AiCartItemInputDto>? = null,
  @Json(name = "cartCanteenId") val cartCanteenId: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiCartActionResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "message") val message: String? = null,
  @Json(name = "error") val error: String? = null,
  @Json(name = "isEmpty") val isEmpty: Boolean = false,
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "canteenName") val canteenName: String = "",
  @Json(name = "itemCount") val itemCount: Int = 0,
  @Json(name = "items") val items: List<AiCartItemDto> = emptyList(),
  @Json(name = "itemsSubtotal") val itemsSubtotal: Double = 0.0,
  @Json(name = "packagingCharge") val packagingCharge: Double = 0.0,
  @Json(name = "taxAmount") val taxAmount: Double = 0.0,
  @Json(name = "totalAmount") val totalAmount: Double = 0.0,
  @Json(name = "checkoutSummary") val checkoutSummary: AiCheckoutSummaryDto? = null,
)

@JsonClass(generateAdapter = true)
data class AiChatResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "messageId") val messageId: String? = null,
  @Json(name = "reply") val reply: String? = null,
  @Json(name = "suggestions") val suggestions: List<String> = emptyList(),
  @Json(name = "recommendedItems") val recommendedItems: List<AiRecommendedItemDto> = emptyList(),
  @Json(name = "hasActiveOrders") val hasActiveOrders: Boolean = false,
  @Json(name = "trackedOrder") val trackedOrder: AiTrackedOrderDto? = null,
  @Json(name = "activeOrders") val activeOrders: List<AiTrackedOrderDto> = emptyList(),
  @Json(name = "cartState") val cartState: AiCartStateDto? = null,
  @Json(name = "checkoutSummary") val checkoutSummary: AiCheckoutSummaryDto? = null,
  @Json(name = "quantityOptions") val quantityOptions: List<String>? = null,
  @Json(name = "error") val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiSuggestionsResponseDto(
  @Json(name = "suggestions") val suggestions: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class AiFeedbackRequestDto(
  @Json(name = "messageId") val messageId: String,
  @Json(name = "userQuestion") val userQuestion: String? = null,
  @Json(name = "assistantResponse") val assistantResponse: String? = null,
  @Json(name = "feedbackType") val feedbackType: String,
  @Json(name = "reason") val reason: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiFeedbackResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "message") val message: String = "",
)

@JsonClass(generateAdapter = true)
data class GoogleAuthRequestDto(
  @Json(name = "email") val email: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "uid") val uid: String = "",
  @Json(name = "registrationNumber") val registrationNumber: String = "",
)

@JsonClass(generateAdapter = true)
data class AiPreferencesDto(
  @Json(name = "dietary") val dietary: String = "unknown",
  @Json(name = "spiceLevel") val spiceLevel: String = "unknown",
  @Json(name = "dislikedItems") val dislikedItems: List<String> = emptyList(),
  @Json(name = "likedCategories") val likedCategories: List<String> = emptyList(),
  @Json(name = "explicitNotes") val explicitNotes: List<String> = emptyList(),
  @Json(name = "preferredCanteenId") val preferredCanteenId: String = "",
  @Json(name = "preferredCanteenName") val preferredCanteenName: String = "",
)

@JsonClass(generateAdapter = true)
data class AiMemoryMessageDto(
  @Json(name = "role") val role: String = "user",
  @Json(name = "content") val content: String = "",
)

@JsonClass(generateAdapter = true)
data class AiInteractionHistoryDto(
  @Json(name = "discussedItems") val discussedItems: List<String> = emptyList(),
  @Json(name = "conversationSummary") val conversationSummary: String = "",
  @Json(name = "recentMessages") val recentMessages: List<AiMemoryMessageDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class AiFrequentItemDto(
  @Json(name = "name") val name: String = "",
  @Json(name = "count") val count: Int = 0,
)

@JsonClass(generateAdapter = true)
data class AiPreferredCanteenDto(
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "canteenName") val canteenName: String = "",
  @Json(name = "count") val count: Int = 0,
)

@JsonClass(generateAdapter = true)
data class AiOrderingContextDto(
  @Json(name = "totalOrdersPlaced") val totalOrdersPlaced: Int = 0,
  @Json(name = "frequentlyOrderedItems") val frequentlyOrderedItems: List<AiFrequentItemDto> = emptyList(),
  @Json(name = "preferredCanteen") val preferredCanteen: AiPreferredCanteenDto? = null,
)

@JsonClass(generateAdapter = true)
data class AiMemoryResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "preferences") val preferences: AiPreferencesDto = AiPreferencesDto(),
  @Json(name = "interactionHistory") val interactionHistory: AiInteractionHistoryDto = AiInteractionHistoryDto(),
  @Json(name = "orderingContext") val orderingContext: AiOrderingContextDto? = null,
)

@JsonClass(generateAdapter = true)
data class AiUpdatePreferencesRequestDto(
  @Json(name = "dietary") val dietary: String? = null,
  @Json(name = "spiceLevel") val spiceLevel: String? = null,
  @Json(name = "removeNote") val removeNote: String? = null,
  @Json(name = "addNote") val addNote: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiClearMemoryResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "scope") val scope: String = "conversation",
  @Json(name = "message") val message: String = "",
)

@JsonClass(generateAdapter = true)
data class ProductSuggestionDto(
  @Json(name = "suggestionId") val suggestionId: String = "",
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "canteenName") val canteenName: String = "",
  @Json(name = "studentId") val studentId: String = "",
  @Json(name = "studentName") val studentName: String = "",
  @Json(name = "studentEmail") val studentEmail: String = "",
  @Json(name = "studentRegistration") val studentRegistration: String = "",
  @Json(name = "ownerId") val ownerId: String? = null,
  @Json(name = "suggestionText") val suggestionText: String = "",
  @Json(name = "status") val status: String = "New",
  @Json(name = "ownerNote") val ownerNote: String = "",
  @Json(name = "createdAt") val createdAt: String = "",
  @Json(name = "updatedAt") val updatedAt: String = "",
)

@JsonClass(generateAdapter = true)
data class CreateSuggestionRequestDto(
  @Json(name = "canteenId") val canteenId: String,
  @Json(name = "canteenName") val canteenName: String = "",
  @Json(name = "suggestionText") val suggestionText: String,
  @Json(name = "studentName") val studentName: String = "",
  @Json(name = "studentId") val studentId: String? = null,
  @Json(name = "studentEmail") val studentEmail: String? = null,
  @Json(name = "studentRegistration") val studentRegistration: String? = null,
)

@JsonClass(generateAdapter = true)
data class CreateSuggestionResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "message") val message: String = "",
  @Json(name = "suggestion") val suggestion: ProductSuggestionDto? = null,
  @Json(name = "error") val error: String? = null,
  @Json(name = "code") val code: String? = null,
  @Json(name = "remainingHours") val remainingHours: Int? = null,
  @Json(name = "nextAllowedAt") val nextAllowedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class SuggestionEligibilityResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "eligible") val eligible: Boolean = true,
  @Json(name = "remainingHours") val remainingHours: Int = 0,
  @Json(name = "nextAllowedAt") val nextAllowedAt: String? = null,
  @Json(name = "message") val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class OwnerSuggestionsResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "count") val count: Int = 0,
  @Json(name = "suggestions") val suggestions: List<ProductSuggestionDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class UpdateSuggestionStatusRequestDto(
  @Json(name = "status") val status: String,
  @Json(name = "ownerNote") val ownerNote: String? = null,
)

@JsonClass(generateAdapter = true)
data class PaymentConfigResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "isEnabled") val isEnabled: Boolean = false,
  @Json(name = "keyId") val keyId: String = "",
  @Json(name = "currency") val currency: String = "INR",
)

@JsonClass(generateAdapter = true)
data class CreatePaymentOrderRequestDto(
  @Json(name = "amount") val amount: Double,
  @Json(name = "canteenId") val canteenId: String = "",
  @Json(name = "orderId") val orderId: String? = null,
  @Json(name = "fulfillmentType") val fulfillmentType: String? = null,
)

@JsonClass(generateAdapter = true)
data class CreatePaymentOrderResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "simulation") val simulation: Boolean = false,
  @Json(name = "razorpayOrderId") val razorpayOrderId: String = "",
  @Json(name = "amount") val amount: Int = 0,
  @Json(name = "currency") val currency: String = "INR",
  @Json(name = "keyId") val keyId: String = "",
  @Json(name = "message") val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class VerifyPaymentRequestDto(
  @Json(name = "razorpay_order_id") val razorpayOrderId: String,
  @Json(name = "razorpay_payment_id") val razorpayPaymentId: String,
  @Json(name = "razorpay_signature") val razorpaySignature: String = "",
  @Json(name = "orderId") val orderId: String? = null,
)

@JsonClass(generateAdapter = true)
data class VerifyPaymentResponseDto(
  @Json(name = "success") val success: Boolean = false,
  @Json(name = "simulation") val simulation: Boolean = false,
  @Json(name = "message") val message: String = "",
  @Json(name = "paymentId") val paymentId: String? = null,
)







