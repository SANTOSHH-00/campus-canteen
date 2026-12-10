// FirebaseModels: Core utility and helper functions
package com.kadalisantosh.quickbite.data.firebase

import com.kadalisantosh.quickbite.data.CampusBlockCanteen
import com.kadalisantosh.quickbite.data.CartItem
import com.kadalisantosh.quickbite.data.CrowdStatus
import com.kadalisantosh.quickbite.data.FoodAddon
import com.kadalisantosh.quickbite.data.FoodCategory
import com.kadalisantosh.quickbite.data.FoodItem
import com.kadalisantosh.quickbite.data.FulfillmentType
import com.kadalisantosh.quickbite.data.NotificationItem
import com.kadalisantosh.quickbite.data.OrderRecord
import com.kadalisantosh.quickbite.data.OrderStatus
import com.kadalisantosh.quickbite.ui.state.UserProfile
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@IgnoreExtraProperties
data class UserDocument(
  @DocumentId val uid: String = "",
  val name: String = "",
  val email: String = "",
  val role: String = "student",
  val registrationNumber: String = "",
  val department: String = "",
  val avatarId: String = "scholar",
  val fcmToken: String = "",
  val phone: String = "",
  val course: String = "",
  val gender: String = "",
  val createdAt: Long = System.currentTimeMillis(),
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
    fun fromUserProfile(uid: String, profile: UserProfile, fcmToken: String = ""): UserDocument {
      return UserDocument(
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
        gender = profile.gender,
      )
    }
  }
}

@IgnoreExtraProperties
data class OwnerDocument(
  @DocumentId val uid: String = "",
  val name: String = "",
  val email: String = "",
  val role: String = "owner",
  @get:PropertyName("canteenAssigned") @set:PropertyName("canteenAssigned") var canteenAssigned: Boolean = false,
  val canteenId: String = "",
  val block: String = "",
  val phone: String = "",
  val fcmToken: String = "",
  val createdAt: Long = System.currentTimeMillis(),
)

@IgnoreExtraProperties
data class CanteenDocument(
  @DocumentId val id: String = "",
  val name: String = "",
  val block: String = "",
  val location: String = "",
  @get:PropertyName("isOpen") @set:PropertyName("isOpen") var isOpen: Boolean = true,
  val closeReason: String = "",
  val floorInfo: String = "",
  val specialty: String = "",
  val avgWaitMinutes: Int = 5,
  val icon: String = "🏢",
  val imageUrl: String = "",
  val timings: String = "7:00 AM – 10:00 PM",
  val ownerName: String = "",
  val packagingCharge: Int = 10,
  val taxRatePercent: Int = 5,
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
      ownerName = ownerName,
      packagingCharge = packagingCharge,
      taxRatePercent = taxRatePercent,
    )
  }

  companion object {
    fun fromCampusBlockCanteen(canteen: CampusBlockCanteen): CanteenDocument {
      return CanteenDocument(
        id = canteen.id,
        name = canteen.name,
        block = canteen.primaryBlocks.joinToString("-"),
        location = canteen.betweenBlocks,
        isOpen = canteen.isOpen,
        closeReason = canteen.closeReason ?: "",
        floorInfo = canteen.floorInfo,
        specialty = canteen.specialty,
        avgWaitMinutes = canteen.avgWaitMinutes,
        icon = canteen.icon,
        imageUrl = canteen.imageUrl ?: "",
        timings = canteen.timings,
        packagingCharge = canteen.packagingCharge,
        taxRatePercent = canteen.taxRatePercent,
      )
    }
  }
}

@IgnoreExtraProperties
data class AddonDocument(
  val name: String = "",
  val price: Int = 0,
)

@IgnoreExtraProperties
data class ItemDocument(
  @DocumentId val id: String = "",
  val canteenId: String = "",
  val name: String = "",
  val description: String = "",
  val price: Int = 0,
  val category: String = "QUICK_ORDER", // QUICK_ORDER, POPULAR, READY_UNDER_10, BEVERAGES, SNACKS
  val imageUrl: String = "",
  val cloudinaryPublicId: String? = null,
  val isCustom: Boolean = false,
  @get:PropertyName("available") @set:PropertyName("available") var available: Boolean = true,
  val stock: Int = 100,
  val preparationTime: String = "5-7 min",
  val prepMinutes: Int = 7,
  val rating: Double = 4.5,
  val ingredients: List<String> = emptyList(),
  val customizationTitle: String = "",
  val customizationOptions: List<String> = emptyList(),
  val addons: List<AddonDocument> = emptyList(),
  val isVeg: Boolean? = null,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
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
    return FoodItem(
      id = id,
      name = name,
      price = price,
      prepTime = preparationTime,
      prepMinutes = prepMinutes,
      rating = rating,
      category = cat,
      imageLabel = name,
      imageUrl = imageUrl,
      description = description,
      ingredients = ingredients,
      customizationTitle = customizationTitle.ifBlank { "Bread Type" },
      customizationOptions = customizationOptions,
      addons = addons.map { FoodAddon(it.name, it.price) },
      isAvailable = available,
      isVeg = actualVeg,
      createdAt = createdAt,
    )
  }

  companion object {
    fun fromFoodItem(foodItem: FoodItem, canteenId: String): ItemDocument {
      return ItemDocument(
        id = foodItem.id,
        canteenId = canteenId,
        name = foodItem.name,
        description = foodItem.description,
        price = foodItem.price,
        category = foodItem.category.name,
        imageUrl = foodItem.imageUrl,
        available = true,
        stock = 100,
        preparationTime = foodItem.prepTime,
        prepMinutes = foodItem.prepMinutes,
        rating = foodItem.rating ?: 4.5,
        ingredients = foodItem.ingredients,
        customizationTitle = foodItem.customizationTitle,
        customizationOptions = foodItem.customizationOptions,
        addons = foodItem.addons.map { AddonDocument(it.name, it.price) },
      )
    }
  }
}

@IgnoreExtraProperties
data class OrderItemDocument(
  val itemId: String = "",
  val name: String = "",
  val price: Int = 0,
  val quantity: Int = 1,
  val prepMinutes: Int = 7,
  val imageUrl: String = "",
  val selectedOption: String? = null,
  val selectedAddons: List<String> = emptyList(),
)

@IgnoreExtraProperties
data class OrderDocument(
  @DocumentId val orderId: String = "",
  val studentId: String = "",
  val studentName: String = "",
  val studentPhone: String = "",
  val studentCourse: String = "",
  val canteenId: String = "",
  val items: List<OrderItemDocument> = emptyList(),
  val totalAmount: Int = 0,
  val status: String = "PREPARING",
  val paymentStatus: String = "PAID",
  val paymentMethod: String = "RAZORPAY",
  val razorpayOrderId: String = "",
  val razorpayPaymentId: String = "",
  val razorpaySignature: String = "",
  val tokenNumber: String = "",
  val pickupPreference: String = "Pickup ASAP",
  val customerPickupTime: String = "",
  val estimatedCompletionTime: String = "",
  val pickupCanteenName: String = "",
  val pickupLocation: String = "",
  val pickupCounter: String = "Counter 1", // Counter 1, Counter 2
  val estimatedReadyTime: String = "",
  val createdAt: Long = 0L,
  val updatedAt: Long = 0L,
  val orderPlacedAt: Long = 0L,
  val confirmedAt: Long = 0L,
  val preparingAt: Long = 0L,
  val readyAt: Long = 0L,
  val completedAt: Long = 0L,
  val acceptedAt: Long = 0L,
  val rejectedAt: Long = 0L,
  val rejectionReason: String = "",
  val refundStatus: String = "",
  val fulfillmentType: String = "TAKEAWAY",
  val packagingCharge: Int = 0,
  val taxAmount: Int = 0,
  val itemsSubtotal: Int = 0,
  val isScheduled: Boolean = false,
  val scheduledPickupTime: String = "",
  val reviewRating: Double = 0.0,
  val reviewComment: String = "",
  val reviewUserName: String = "",
) {
  fun getExactPlacedEpoch(): Long {
    if (orderPlacedAt > 0) return orderPlacedAt
    if (createdAt > 0) return createdAt
    val fromId = com.kadalisantosh.quickbite.data.api.extractEpochFromOrderId(orderId)
    if (fromId > 0) return fromId
    return 0L
  }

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

    val cartItems = items.map { itemDoc ->
      CartItem(
        foodItem = FoodItem(
          id = itemDoc.itemId,
          name = itemDoc.name,
          price = itemDoc.price,
          prepTime = "${itemDoc.prepMinutes} min",
          prepMinutes = if (itemDoc.prepMinutes > 0) itemDoc.prepMinutes else 7,
          category = FoodCategory.QUICK_ORDER,
          imageLabel = itemDoc.name,
          imageUrl = itemDoc.imageUrl,
        ),
        quantity = itemDoc.quantity,
        selectedOption = itemDoc.selectedOption,
      )
    }

    val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
    val placedTimestamp = getExactPlacedEpoch()
    val placedFormatted = if (placedTimestamp > 0) timeFormat.format(Date(placedTimestamp)) else ""
    val confirmedFormatted = if (confirmedAt > 0) timeFormat.format(Date(confirmedAt)) else ""
    val acceptedFormatted = if (acceptedAt > 0) timeFormat.format(Date(acceptedAt)) else confirmedFormatted
    val preparingFormatted = if (preparingAt > 0) timeFormat.format(Date(preparingAt)) else ""
    val readyFormatted = if (readyAt > 0) timeFormat.format(Date(readyAt)) else ""
    val completedFormatted = if (completedAt > 0) timeFormat.format(Date(completedAt)) else ""
    val rejectedFormatted = if (rejectedAt > 0) timeFormat.format(Date(rejectedAt)) else ""

    val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    val orderDateStr = if (placedTimestamp > 0) dateFormat.format(Date(placedTimestamp)) else ""

    return OrderRecord(
      id = orderId,
      tokenNumber = tokenNumber.ifBlank { "042" },
      items = cartItems,
      totalPrice = totalAmount,
      status = parsedStatus,
      orderTime = if (placedFormatted.isNotBlank()) "Today, $placedFormatted" else "Today",
      estimatedReadyTime = estimatedCompletionTime.ifBlank { estimatedReadyTime.ifBlank { "Ready soon" } },
      customerPickupTime = customerPickupTime.ifBlank {
        if (pickupPreference.contains("at ", ignoreCase = true)) pickupPreference.substringAfter("at ").trim()
        else if (pickupPreference.contains("ASAP", ignoreCase = true)) "ASAP" else "ASAP"
      },
      estimatedCompletionTime = estimatedCompletionTime.ifBlank { estimatedReadyTime.ifBlank { "Ready soon" } },
      pickupCanteenName = pickupCanteenName.ifBlank { "Campus Canteen" },
      pickupLocation = pickupLocation.ifBlank { "Counter 1" },
      pickupPreference = pickupPreference,
      pickupCounter = pickupCounter.ifBlank { "Counter 1" },
      canteenId = canteenId.ifBlank { "canteen_33" },
      orderPlacedAt = placedFormatted,
      confirmedAt = confirmedFormatted,
      preparingAt = preparingFormatted,
      readyAt = readyFormatted,
      completedAt = completedFormatted,
      acceptedAt = acceptedFormatted,
      rejectedAt = rejectedFormatted,
      rejectionReason = rejectionReason,
      refundStatus = refundStatus,
      fulfillmentType = if (fulfillmentType.equals("DINE_IN", ignoreCase = true)) FulfillmentType.DINE_IN else FulfillmentType.TAKEAWAY,
      packagingCharge = packagingCharge,
      taxAmount = taxAmount,
      itemsSubtotal = itemsSubtotal,
      isScheduled = isScheduled || (customerPickupTime.isNotBlank() && !customerPickupTime.contains("ASAP", ignoreCase = true)),
      scheduledPickupTime = scheduledPickupTime.ifBlank { customerPickupTime },
      placedEpoch = placedTimestamp,
      orderDate = orderDateStr,
      paymentStatus = paymentStatus.ifBlank { "PAID" },
      paymentMethod = paymentMethod.ifBlank { "RAZORPAY" },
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
      paymentId: String = "",
      razorpayOrderId: String = "",
      razorpaySignature: String = "",
      paymentStatus: String = "",
      paymentMethod: String = "",
    ): OrderDocument {
      val itemDocs = record.items.map { cart ->
        OrderItemDocument(
          itemId = cart.foodItem.id,
          name = cart.foodItem.name,
          price = cart.unitPrice,
          quantity = cart.quantity,
          prepMinutes = if (cart.foodItem.prepMinutes > 0) cart.foodItem.prepMinutes else 7,
          selectedOption = cart.selectedOption,
          selectedAddons = cart.selectedAddons.map { it.name },
        )
      }

      val now = System.currentTimeMillis()
      val placedEpoch = com.kadalisantosh.quickbite.data.api.parseIsoOrMillisToEpoch(record.orderPlacedAt).let {
        if (it > 0) it
        else {
          val fromId = com.kadalisantosh.quickbite.data.api.extractEpochFromOrderId(record.id)
          if (fromId > 0) fromId else now
        }
      }
      val confirmedEpoch = com.kadalisantosh.quickbite.data.api.parseIsoOrMillisToEpoch(record.confirmedAt)
      val preparingEpoch = com.kadalisantosh.quickbite.data.api.parseIsoOrMillisToEpoch(record.preparingAt)
      val readyEpoch = com.kadalisantosh.quickbite.data.api.parseIsoOrMillisToEpoch(record.readyAt)
      val completedEpoch = com.kadalisantosh.quickbite.data.api.parseIsoOrMillisToEpoch(record.completedAt)

      return OrderDocument(
        orderId = record.id,
        studentId = studentId,
        studentName = studentName,
        studentPhone = studentPhone,
        studentCourse = studentCourse,
        canteenId = canteenId,
        items = itemDocs,
        totalAmount = record.totalPrice,
        status = record.status.name,
        paymentStatus = paymentStatus.ifBlank { record.paymentStatus.ifBlank { if (paymentMethod.equals("PAY_AT_PICKUP", ignoreCase = true) || record.paymentMethod.equals("PAY_AT_PICKUP", ignoreCase = true)) "PENDING" else "PAID" } },
        paymentMethod = paymentMethod.ifBlank { record.paymentMethod.ifBlank { "RAZORPAY" } },
        razorpayOrderId = razorpayOrderId,
        razorpayPaymentId = paymentId,
        razorpaySignature = razorpaySignature,
        tokenNumber = record.tokenNumber,
        pickupPreference = record.pickupPreference,
        customerPickupTime = record.customerPickupTime.ifBlank {
          if (record.pickupPreference.contains("at ", ignoreCase = true)) record.pickupPreference.substringAfter("at ").trim() else "ASAP"
        },
        estimatedCompletionTime = record.estimatedCompletionTime.ifBlank { record.estimatedReadyTime },
        fulfillmentType = record.fulfillmentType.name,
        packagingCharge = record.packagingCharge,
        taxAmount = record.taxAmount,
        itemsSubtotal = record.itemsSubtotal,
        isScheduled = record.isScheduled,
        scheduledPickupTime = record.scheduledPickupTime.ifBlank { record.customerPickupTime },
        pickupCanteenName = record.pickupCanteenName,
        pickupLocation = record.pickupLocation,
        pickupCounter = pickupCounter,
        estimatedReadyTime = record.estimatedReadyTime,
        createdAt = placedEpoch,
        updatedAt = now,
        orderPlacedAt = placedEpoch,
        confirmedAt = confirmedEpoch,
        preparingAt = preparingEpoch,
        readyAt = readyEpoch,
        completedAt = completedEpoch,
      )
    }
  }
}

@IgnoreExtraProperties
data class NotificationDocument(
  @DocumentId val notificationId: String = "",
  val userId: String = "",
  val title: String = "",
  val message: String = "",
  val type: String = "ORDER_UPDATE", // ORDER_UPDATE, ALERT, PROMO
  val orderId: String = "",
  val canteenId: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  @get:PropertyName("read") @set:PropertyName("read") var read: Boolean = false,
) {
  fun toNotificationItem(): NotificationItem {
    val diffMinutes = ((System.currentTimeMillis() - createdAt) / 60000).coerceAtLeast(0)
    val timeAgo = when {
      diffMinutes < 1 -> "Just now"
      diffMinutes < 60 -> "${diffMinutes}m ago"
      diffMinutes < 1440 -> "${diffMinutes / 60}h ago"
      else -> "${diffMinutes / 1440}d ago"
    }
    val arrivalTime = if (createdAt > 0) {
      java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(createdAt))
    } else ""
    return NotificationItem(
      id = notificationId,
      title = title,
      message = message,
      timeAgo = timeAgo,
      isUnread = !read,
      timestamp = createdAt,
      arrivalTimeFormatted = arrivalTime,
    )
  }
}
