// OwnerDashboardViewModel: ViewModel managing UI state and business logic for OwnerDashboard
package com.kadalisantosh.quickbite.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kadalisantosh.quickbite.data.api.MongoRepository
import com.kadalisantosh.quickbite.data.api.toDocument
import com.kadalisantosh.quickbite.data.firebase.CanteenDocument
import com.kadalisantosh.quickbite.data.firebase.FirestoreRepository
import com.kadalisantosh.quickbite.data.firebase.ItemDocument
import com.kadalisantosh.quickbite.data.firebase.ItemRepository
import com.kadalisantosh.quickbite.data.firebase.NotificationDocument
import com.kadalisantosh.quickbite.data.firebase.OrderDocument
import com.kadalisantosh.quickbite.data.firebase.OwnerDocument
import com.kadalisantosh.quickbite.data.firebase.OwnerRepository
import com.kadalisantosh.quickbite.data.session.SessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OwnerDashboardMetrics(
  val pendingOrdersCount: Int = 0,
  val acceptedOrdersCount: Int = 0,
  val newOrdersCount: Int = 0,
  val preparingOrdersCount: Int = 0,
  val readyOrdersCount: Int = 0,
  val todayOrdersCount: Int = 0,
  val todayRevenue: Int = 0,
)

sealed interface DashboardUiState {
  object Loading : DashboardUiState
  data class Ready(
    val owner: OwnerDocument,
    val canteen: CanteenDocument,
    val metrics: OwnerDashboardMetrics,
    val recentOrders: List<OrderDocument>,
    val lowStockItems: List<ItemDocument>,
    val allItems: List<ItemDocument> = emptyList(),
  ) : DashboardUiState
  data class Error(val message: String) : DashboardUiState
}

open class OwnerDashboardViewModel(
  private val firestoreRepo: FirestoreRepository = FirestoreRepository(),
  private val itemRepo: ItemRepository = ItemRepository(),
  private val ownerRepo: OwnerRepository = OwnerRepository(),
  private val mongoRepo: MongoRepository = MongoRepository(),
  initialOwner: OwnerDocument? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow<DashboardUiState>(DashboardUiState.Loading)
  val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

  private val _currentOwner = MutableStateFlow<OwnerDocument?>(initialOwner)
  val currentOwner: StateFlow<OwnerDocument?> = _currentOwner.asStateFlow()

  private val _canteen = MutableStateFlow<CanteenDocument?>(null)
  val canteen: StateFlow<CanteenDocument?> = _canteen.asStateFlow()

  private val _orders = MutableStateFlow<List<OrderDocument>>(emptyList())
  val orders: StateFlow<List<OrderDocument>> = _orders.asStateFlow()

  private val _items = MutableStateFlow<List<ItemDocument>>(emptyList())
  val items: StateFlow<List<ItemDocument>> = _items.asStateFlow()

  init {
    if (initialOwner != null && initialOwner.canteenAssigned && initialOwner.canteenId.isNotBlank()) {
      setupDashboard(initialOwner)
    } else {
      resolveOwnerAndCanteen()
    }
  }

  fun resolveOwnerAndCanteen() {
    viewModelScope.launch {
      _uiState.value = DashboardUiState.Loading

      val current = _currentOwner.value
        ?: OwnerRepository.activeSessionOwner
        ?: SessionManager.getOwnerSession()

      // If no valid session -> strictly deny access
      if (current == null) {
        _uiState.value = DashboardUiState.Error(
          "Access Denied: You must be an authorized canteen owner to access this dashboard."
        )
        return@launch
      }

      val effectiveCanteenId = current.canteenId.ifBlank { "canteen_33" }
      val safeCurrent = current.copy(canteenId = effectiveCanteenId, canteenAssigned = true)

      val profileResult = ownerRepo.getOwnerProfile(current.uid)
      if (profileResult.isSuccess) {
        val ownerDoc = profileResult.getOrThrow()
        val docCanteenId = ownerDoc.canteenId.ifBlank { effectiveCanteenId }
        val effectiveDoc = ownerDoc.copy(canteenId = docCanteenId, canteenAssigned = true)
        _currentOwner.value = effectiveDoc
        setupDashboard(effectiveDoc)
      } else {
        _currentOwner.value = safeCurrent
        setupDashboard(safeCurrent)
      }
    }
  }

  fun setOwner(owner: OwnerDocument) {
    val effectiveCanteenId = owner.canteenId.ifBlank { "canteen_33" }
    val effectiveOwner = owner.copy(canteenId = effectiveCanteenId, canteenAssigned = true)
    _currentOwner.value = effectiveOwner
    setupDashboard(effectiveOwner)
  }

  fun isGuestOrder(order: OrderDocument): Boolean {
    val sId = order.studentId.trim().lowercase()
    val sName = order.studentName.trim().lowercase()
    return sId == "student_guest" ||
        sId.contains("guest") ||
        sName.contains("guest")
  }

  private fun setupDashboard(owner: OwnerDocument) {
    val canteenId = owner.canteenId.ifBlank { "canteen_33" }

    // Immediately provide initial canteen doc structure so the UI can mount safely
    if (_canteen.value == null) {
      _canteen.value = CanteenDocument(
        id = canteenId,
        name = if (owner.block.isNotBlank()) "Campus Canteen ${owner.block}" else "Campus Canteen",
        block = owner.block,
        location = "Block ${owner.block}",
        isOpen = true,
      )
    }
    recomputeUiState()

    viewModelScope.launch {
      val itemsRes = mongoRepo.getCanteenItems(canteenId)
      if (itemsRes.isSuccess) {
        val list = itemsRes.getOrThrow().map { it.toDocument() }
        _items.value = list
        recomputeUiState()
      }
    }

    viewModelScope.launch {
      val ordersRes = mongoRepo.getCanteenOrders(canteenId)
      if (ordersRes.isSuccess) {
        val list = ordersRes.getOrThrow().map { it.toDocument() }.filter { !isGuestOrder(it) }
        _orders.value = list
        recomputeUiState()
      }
    }

    viewModelScope.launch {
      firestoreRepo.observeCanteen(canteenId).catch {}.collect { remoteCanteen ->
        if (remoteCanteen != null) {
          _canteen.value = remoteCanteen
          recomputeUiState()
        }
      }
    }

    viewModelScope.launch {
      firestoreRepo.observeCanteenOrders(canteenId).catch {}.collect { ordersList ->
        _orders.value = ordersList.filter { !isGuestOrder(it) }
        recomputeUiState()
      }
    }

    viewModelScope.launch {
      com.kadalisantosh.quickbite.data.api.WebSocketManager.observeCanteenOrders(canteenId).catch {}.collect { updatedOrder ->
        val updatedDoc = updatedOrder.toDocument()
        val currentList = _orders.value.toMutableList()
        val idx = currentList.indexOfFirst { it.orderId == updatedDoc.orderId }
        if (idx != -1) {
          currentList[idx] = updatedDoc
        } else if (!isGuestOrder(updatedDoc)) {
          currentList.add(0, updatedDoc)
        }
        _orders.value = currentList
        recomputeUiState()
      }
    }

    viewModelScope.launch {
      com.kadalisantosh.quickbite.data.api.WebSocketManager.reconnectEvents.collect {
        val ordersRes = mongoRepo.getCanteenOrders(canteenId)
        if (ordersRes.isSuccess) {
          val list = ordersRes.getOrThrow().map { it.toDocument() }.filter { !isGuestOrder(it) }
          _orders.value = list
          recomputeUiState()
        }
      }
    }

    viewModelScope.launch {
      itemRepo.observeCanteenItems(canteenId).catch {}.collect { itemsList ->
        if (itemsList.isNotEmpty()) {
          _items.value = itemsList
          recomputeUiState()
        }
      }
    }
  }

  private fun recomputeUiState() {
    val owner = _currentOwner.value ?: return
    val canteenDoc = _canteen.value ?: CanteenDocument(
      id = owner.canteenId.ifBlank { "canteen_33" },
      name = if (owner.block.isNotBlank()) "Campus Canteen ${owner.block}" else "Campus Canteen",
      block = owner.block,
      location = "Block ${owner.block}",
      isOpen = true,
    )
    val ordersList = _orders.value.filter { !isGuestOrder(it) }
    val itemsList = _items.value

    // Calculate metrics strictly from non-guest orders
    val pendingCount = ordersList.count { it.status.equals("PENDING", ignoreCase = true) || it.status.equals("NEW", ignoreCase = true) || it.status.equals("WAITING", ignoreCase = true) }
    val acceptedCount = ordersList.count { it.status.equals("ACCEPTED", ignoreCase = true) || it.status.equals("CONFIRMED", ignoreCase = true) }
    val preparingCount = ordersList.count { it.status.equals("PREPARING", ignoreCase = true) }
    val readyCount = ordersList.count { it.status.equals("READY", ignoreCase = true) }

    // Today's orders & revenue calculation
    val todayDateString = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
    val todayOrders = ordersList.filter { order ->
      val orderDateString = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date(order.createdAt))
      orderDateString == todayDateString
    }
    val todayRevenue = todayOrders.sumOf { it.totalAmount }

    val metrics = OwnerDashboardMetrics(
      pendingOrdersCount = pendingCount,
      acceptedOrdersCount = acceptedCount,
      newOrdersCount = pendingCount,
      preparingOrdersCount = preparingCount,
      readyOrdersCount = readyCount,
      todayOrdersCount = todayOrders.size,
      todayRevenue = todayRevenue,
    )

    // Low stock items (stock <= 5 or out of stock)
    val lowStock = itemsList.filter { it.stock <= 5 || !it.available }

    // Recent orders: show recent canteen orders sorted by latest activity
    val recent = ordersList
      .sortedByDescending { it.updatedAt.coerceAtLeast(it.createdAt) }
      .take(10)

    _uiState.value = DashboardUiState.Ready(
      owner = owner,
      canteen = canteenDoc,
      metrics = metrics,
      recentOrders = recent,
      lowStockItems = lowStock,
      allItems = itemsList,
    )
  }

  /**
   * Canteen Open/Close Control:
   * Saves isOpen and closeReason to canteens/{canteenId}.
   */
  fun setCanteenOpenStatus(isOpen: Boolean, closeReason: String = "") {
    val currentCanteen = _canteen.value ?: return
    viewModelScope.launch {
      val result = firestoreRepo.updateCanteenStatus(
        canteenId = currentCanteen.id,
        isOpen = isOpen,
        closeReason = if (isOpen) "" else closeReason,
      )
      if (result.isSuccess) {
        _canteen.value = currentCanteen.copy(
          isOpen = isOpen,
          closeReason = if (isOpen) "" else closeReason,
        )
        recomputeUiState()
      }
    }
  }

  fun updateCanteenProfileImage(imageUrl: String) {
    val currentCanteen = _canteen.value ?: return
    _canteen.value = currentCanteen.copy(imageUrl = imageUrl)
    recomputeUiState()
  }

  fun updateCanteenTimings(timings: String) {
    val currentCanteen = _canteen.value ?: return
    _canteen.value = currentCanteen.copy(timings = timings)
    recomputeUiState()
  }

  /**
   * Update Order Status:
   * NEW -> PREPARING -> READY -> COMPLETED (or CANCELLED)
   */
  fun observeOrder(orderId: String): Flow<OrderDocument?> {
    return firestoreRepo.observeOrder(orderId)
  }

  fun acceptOrder(orderId: String) {
    val pressTime = System.currentTimeMillis()
    viewModelScope.launch {
      firestoreRepo.acceptOrder(orderId)
      _orders.value = _orders.value.map {
        if (it.orderId == orderId) {
          it.copy(
            status = "ACCEPTED",
            updatedAt = pressTime,
            confirmedAt = pressTime,
            acceptedAt = pressTime,
          )
        } else it
      }
      recomputeUiState()
    }
  }

  fun confirmPayment(orderId: String) {
    val pressTime = System.currentTimeMillis()
    viewModelScope.launch {
      firestoreRepo.confirmPayment(orderId)
      _orders.value = _orders.value.map {
        if (it.orderId == orderId) {
          it.copy(
            paymentStatus = "PAID",
            updatedAt = pressTime,
          )
        } else it
      }
      recomputeUiState()
    }
  }

  fun rejectOrder(orderId: String, reason: String) {
    val pressTime = System.currentTimeMillis()
    viewModelScope.launch {
      firestoreRepo.rejectOrder(orderId, reason)
      _orders.value = _orders.value.map {
        if (it.orderId == orderId) {
          it.copy(
            status = "REJECTED",
            updatedAt = pressTime,
            rejectedAt = pressTime,
            rejectionReason = reason,
          )
        } else it
      }
      recomputeUiState()
    }
  }

  fun updateOrderStatus(orderId: String, newStatus: String) {
    val pressTime = System.currentTimeMillis()
    viewModelScope.launch {
      firestoreRepo.updateOrderStatus(orderId, newStatus)
      // Optimistic local update with exact button-press timestamps
      _orders.value = _orders.value.map {
        if (it.orderId == orderId) {
          it.copy(
            status = newStatus,
            updatedAt = pressTime,
            preparingAt = if (newStatus.equals("PREPARING", ignoreCase = true)) pressTime else it.preparingAt,
            readyAt = if (newStatus.equals("READY", ignoreCase = true)) pressTime else it.readyAt,
            completedAt = if (newStatus.equals("COMPLETED", ignoreCase = true) || newStatus.equals("PICKED_UP", ignoreCase = true)) pressTime else it.completedAt,
          )
        } else it
      }
      recomputeUiState()

      // Send status notification to student strictly for PREPARING, READY, COMPLETED, CANCELLED
      try {
        val targetOrder = _orders.value.find { it.orderId == orderId }
        val rawStatus = newStatus.uppercase().trim()
        val shouldNotify = rawStatus in listOf("PREPARING", "READY", "COMPLETED", "PICKED_UP", "DELIVERED", "CANCELLED")
        if (targetOrder != null && targetOrder.studentId.isNotBlank() && shouldNotify) {
          val tokenFormatted = if (targetOrder.tokenNumber.startsWith("#")) targetOrder.tokenNumber else "#${targetOrder.tokenNumber}"
          val counter = targetOrder.pickupCounter.ifBlank { "Counter 1" }
          val (notifTitle, notifMsg) = when (rawStatus) {
            "PREPARING" -> Pair(
              "Order $tokenFormatted: Preparing",
              "Your order is being prepared by the canteen kitchen."
            )
            "READY" -> Pair(
              "Order $tokenFormatted: Ready for Pickup",
              "Your order is ready. Please collect your food at $counter."
            )
            "COMPLETED", "PICKED_UP", "DELIVERED" -> Pair(
              "Order $tokenFormatted: Completed",
              "Your order has been completed. Thank you for dining with QuickBite."
            )
            "CANCELLED" -> Pair(
              "Order $tokenFormatted: Cancelled",
              "Your order has been cancelled by the canteen kitchen."
            )
            else -> Pair("", "")
          }

          if (notifTitle.isNotBlank()) {
            firestoreRepo.sendNotification(
              NotificationDocument(
                userId = targetOrder.studentId,
                title = notifTitle,
                message = notifMsg,
                type = "ORDER_STATUS",
                orderId = orderId,
                canteenId = targetOrder.canteenId,
                createdAt = pressTime,
                read = false,
              )
            )
          }
        }
      } catch (e: Exception) {
        android.util.Log.e("OwnerDashboardVM", "Error sending status notification: ${e.message}", e)
      }
    }
  }

  /**
   * Quick Restock action from the low stock section.
   */
  fun restockItem(item: ItemDocument, addedStock: Int = 20) {
    val owner = _currentOwner.value ?: return
    viewModelScope.launch {
      itemRepo.updateStock(owner.canteenId, item, item.stock + addedStock)
    }
  }

  fun refresh() {
    resolveOwnerAndCanteen()
  }
}
