// ItemViewModel: ViewModel managing UI state and business logic for Item
package com.kadalisantosh.quickbite.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kadalisantosh.quickbite.data.firebase.ItemDocument
import com.kadalisantosh.quickbite.data.firebase.ItemRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

sealed interface ItemActionState {
  object Idle : ItemActionState
  object Loading : ItemActionState
  data class Success(val message: String) : ItemActionState
  data class Error(val error: String) : ItemActionState
}

class ItemViewModel(
  private val repository: ItemRepository = ItemRepository(),
  private val canteenId: String = "",
) : ViewModel() {

  private val _allItems = MutableStateFlow<List<ItemDocument>>(emptyList())
  val allItems: StateFlow<List<ItemDocument>> = _allItems.asStateFlow()
  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _selectedCategory = MutableStateFlow("ALL")
  val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

  private val _filteredItems = MutableStateFlow<List<ItemDocument>>(emptyList())
  val filteredItems: StateFlow<List<ItemDocument>> = _filteredItems.asStateFlow()

  private val _actionState = MutableStateFlow<ItemActionState>(ItemActionState.Idle)
  val actionState: StateFlow<ItemActionState> = _actionState.asStateFlow()

  private var activeCanteenId: String = canteenId

  init {
    if (activeCanteenId.isNotBlank()) {
      startObserving(activeCanteenId)
    }

    viewModelScope.launch {
      combine(_allItems, _searchQuery, _selectedCategory) { items, query, category ->
        items.filter { item ->
          val matchesQuery = query.isBlank() ||
            item.name.contains(query, ignoreCase = true) ||
            item.description.contains(query, ignoreCase = true)
          val matchesCategory = category == "ALL" || item.category.equals(category, ignoreCase = true)
          matchesQuery && matchesCategory
        }
      }.collect {
        _filteredItems.value = it
      }
    }
  }

  fun setCanteenId(newCanteenId: String) {
    if (activeCanteenId != newCanteenId) {
      activeCanteenId = newCanteenId
      startObserving(newCanteenId)
    }
  }

  fun startObserving(canteenId: String) {
    activeCanteenId = canteenId
    viewModelScope.launch {
      _actionState.value = ItemActionState.Loading
      repository.observeCanteenItems(canteenId)
        .catch { e ->
          _actionState.value = ItemActionState.Error(e.message ?: "Failed to load menu items")
        }
        .collect { list ->
          _allItems.value = list
          _actionState.value = ItemActionState.Idle
        }
    }
  }

  fun onSearchQueryChanged(query: String) {
    _searchQuery.value = query
  }

  fun onCategorySelected(category: String) {
    _selectedCategory.value = category
  }

  fun saveItem(
    itemId: String = "",
    name: String,
    description: String,
    price: Int,
    stock: Int,
    prepMinutes: Int,
    category: String,
    imageUrl: String = "",
    imageUri: Uri? = null,
    removeImage: Boolean = false,
    ingredients: List<String> = emptyList(),
    customizationTitle: String = "",
    customizationOptions: List<String> = emptyList(),
    addons: List<com.kadalisantosh.quickbite.data.firebase.AddonDocument> = emptyList(),
    onSuccess: () -> Unit = {},
  ) {
    if (name.trim().isBlank()) {
      _actionState.value = ItemActionState.Error("Item name cannot be empty.")
      return
    }
    if (price <= 0) {
      _actionState.value = ItemActionState.Error("Price must be greater than ₹0.")
      return
    }
    if (stock < 0) {
      _actionState.value = ItemActionState.Error("Stock cannot be negative.")
      return
    }
    if (prepMinutes <= 0) {
      _actionState.value = ItemActionState.Error("Preparation time must be at least 1 minute.")
      return
    }

    viewModelScope.launch {
      _actionState.value = ItemActionState.Loading
      try {
        val existingItem = if (itemId.isNotBlank()) _allItems.value.find { it.id == itemId } else null
        var finalImageUrl = if (removeImage && imageUri == null) "" else imageUrl
        var finalCloudinaryPublicId: String? =
          if (removeImage && imageUri == null) null else existingItem?.cloudinaryPublicId
        var isCustom =
          if (removeImage && imageUri == null) false else (existingItem?.isCustom ?: false)
        val generatedId = itemId.ifBlank { "item_${System.currentTimeMillis()}" }

        if (imageUri != null) {
          val uploadResult = repository.uploadImage(activeCanteenId, generatedId, imageUri)
          if (uploadResult.isSuccess) {
            val uploadDto = uploadResult.getOrThrow()
            finalImageUrl = uploadDto.imageUrl
            finalCloudinaryPublicId = uploadDto.cloudinaryPublicId
            isCustom = true
          } else {
            val uploadErr = uploadResult.exceptionOrNull()?.message ?: "Image upload failed"
            _actionState.value = ItemActionState.Error(uploadErr)
            return@launch
          }
        }

        val itemDoc = ItemDocument(
          id = generatedId,
          canteenId = activeCanteenId,
          name = name.trim(),
          description = description.trim(),
          price = price,
          stock = stock,
          available = stock > 0,
          preparationTime = "$prepMinutes min",
          prepMinutes = prepMinutes,
          category = category,
          imageUrl = finalImageUrl,
          cloudinaryPublicId = finalCloudinaryPublicId,
          isCustom = isCustom,
          ingredients = ingredients,
          customizationTitle = customizationTitle,
          customizationOptions = customizationOptions,
          addons = addons,
        )

        val result = if (itemId.isBlank()) {
          repository.addItem(activeCanteenId, itemDoc)
        } else {
          repository.updateItem(activeCanteenId, itemDoc).map { generatedId }
        }

        if (result.isSuccess) {
          // Immediately update local owner state so image changes/removals appear instantaneously
          _allItems.value = if (itemId.isBlank()) {
            val savedId = result.getOrNull() ?: generatedId
            _allItems.value + itemDoc.copy(id = savedId)
          } else {
            val exists = _allItems.value.any { it.id == itemDoc.id }
            if (exists) {
              _allItems.value.map { if (it.id == itemDoc.id) itemDoc else it }
            } else {
              _allItems.value + itemDoc
            }
          }
          _actionState.value = ItemActionState.Success(if (itemId.isBlank()) "Item added successfully" else "Item updated")
          onSuccess()
        } else {
          val err = result.exceptionOrNull()?.message ?: "Failed to save item"
          _actionState.value = ItemActionState.Error(err)
        }
      } catch (e: Exception) {
        _actionState.value = ItemActionState.Error(e.message ?: "Failed to save item")
      }
    }
  }

  fun deleteItem(item: ItemDocument, onSuccess: () -> Unit = {}) {
    viewModelScope.launch {
      _actionState.value = ItemActionState.Loading
      val result = repository.deleteItem(activeCanteenId, item)
      if (result.isSuccess) {
        _actionState.value = ItemActionState.Success("Item deleted")
        onSuccess()
      } else {
        _actionState.value = ItemActionState.Error(result.exceptionOrNull()?.message ?: "Failed to delete item")
      }
    }
  }

  private val pendingAvailabilityUpdates = mutableSetOf<String>()

  fun toggleAvailability(item: ItemDocument, available: Boolean) {
    val itemId = item.id.ifBlank { item.name }

    // Prevent race conditions and repeated conflicting requests
    if (pendingAvailabilityUpdates.contains(itemId)) {
      return
    }
    pendingAvailabilityUpdates.add(itemId)

    val previousState = item.available
    val previousStock = item.stock
    val targetStock = if (available && item.stock <= 0) 20 else item.stock

    _allItems.value = _allItems.value.map {
      if ((it.id.isNotBlank() && it.id == item.id) || it.name == item.name) {
        it.copy(available = available, stock = targetStock)
      } else it
    }

    viewModelScope.launch {
      val result = repository.toggleAvailability(activeCanteenId, item, available)
      pendingAvailabilityUpdates.remove(itemId)

      if (result.isFailure) {
        _allItems.value = _allItems.value.map {
          if ((it.id.isNotBlank() && it.id == item.id) || it.name == item.name) {
            it.copy(available = previousState, stock = previousStock)
          } else it
        }
        _actionState.value = ItemActionState.Error("Unable to save availability for ${item.name}. Reverted.")
      }
    }
  }

  fun updateStock(item: ItemDocument, newStock: Int) {
    viewModelScope.launch {
      repository.updateStock(activeCanteenId, item, newStock)
    }
  }

  fun resetActionState() {
    _actionState.value = ItemActionState.Idle
  }
}
