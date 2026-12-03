package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.formatCents
import com.example.data.local.LocalInventoryEntity
import com.example.data.local.LocalInventoryRepository
import com.example.ui.screens.SalesCartLine
import com.example.ui.screens.SalesCartState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

class LocalInventoryViewModel(
    private val repository: LocalInventoryRepository,
    private val onSyncToCloud: (suspend (LocalInventoryEntity) -> Result<String>)? = null
) : ViewModel() {

    val products: StateFlow<List<LocalInventoryEntity>> = repository.observeAllInventory()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private val _alertThreshold = MutableStateFlow(5)
    val alertThreshold: StateFlow<Int> = _alertThreshold.asStateFlow()

    private val _cartQuantities = MutableStateFlow<Map<Long, Int>>(emptyMap())

    val cartState: StateFlow<SalesCartState> = combine(
        products,
        _cartQuantities
    ) { items, qtyMap ->
        val byId = items.associateBy { it.id }
        val lines = qtyMap.entries.mapNotNull { (id, qty) ->
            val entity = byId[id] ?: return@mapNotNull null
            val clampedQty = qty.coerceAtMost(entity.currentStockLevel)
            if (clampedQty <= 0) {
                null
            } else {
                SalesCartLine(
                    id = entity.id.toString(),
                    name = entity.productName,
                    sku = entity.sku,
                    unitPriceCents = entity.priceCents,
                    quantity = clampedQty,
                    maxStock = entity.currentStockLevel
                )
            }
        }
        val subtotal = lines.sumOf { it.lineTotalCents }
        val taxRateBps = 825L
        val tax = ((subtotal * taxRateBps) / 10_000.0).roundToLong()
        SalesCartState(
            lines = lines,
            subtotalCents = subtotal,
            discountCents = 0L,
            taxCents = tax,
            totalCents = subtotal + tax,
            itemCount = lines.sumOf { it.quantity },
            taxRateBps = taxRateBps
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SalesCartState()
    )

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    fun clearSyncMessage() {
        _syncMessage.value = null
    }

    fun setAlertThreshold(threshold: Int) {
        _alertThreshold.value = threshold.coerceIn(1, 10_000)
    }

    fun addToCart(item: LocalInventoryEntity) {
        if (item.currentStockLevel <= 0) {
            _syncMessage.value = "${item.productName} is out of stock."
            return
        }
        val current = _cartQuantities.value[item.id] ?: 0
        if (current + 1 > item.currentStockLevel) {
            _syncMessage.value = "Only ${item.currentStockLevel} units of ${item.productName} available."
            return
        }
        _cartQuantities.value = _cartQuantities.value + (item.id to (current + 1))
    }

    fun updateCartQuantity(itemId: Long, newQty: Int, maxStock: Int) {
        if (newQty <= 0) {
            _cartQuantities.value = _cartQuantities.value - itemId
        } else {
            val clamped = newQty.coerceAtMost(maxStock.coerceAtLeast(0))
            if (clamped <= 0) {
                _cartQuantities.value = _cartQuantities.value - itemId
            } else {
                _cartQuantities.value = _cartQuantities.value + (itemId to clamped)
            }
        }
    }

    fun clearCart() {
        _cartQuantities.value = emptyMap()
    }

    fun completeLocalCheckout() {
        val snapshot = cartState.value
        if (snapshot.lines.isEmpty()) return
        viewModelScope.launch {
            var checkedOutUnits = 0
            for (line in snapshot.lines) {
                if (repository.decrementStockIfAvailable(line.sku, line.quantity)) {
                    checkedOutUnits += line.quantity
                }
            }
            _cartQuantities.value = emptyMap()
            _syncMessage.value = "Checked out $checkedOutUnits item(s) • ${formatCents(snapshot.totalCents)}"
        }
    }

    fun addProduct(
        productName: String,
        sku: String,
        priceCents: Long,
        currentStockLevel: Int,
        category: String = "General",
        lowStockThreshold: Int = _alertThreshold.value
    ) {
        viewModelScope.launch {
            repository.upsertItem(
                LocalInventoryEntity(
                    productName = productName.trim(),
                    sku = sku.trim().uppercase(),
                    priceCents = priceCents.coerceAtLeast(0L),
                    currentStockLevel = currentStockLevel.coerceAtLeast(0),
                    lowStockThreshold = lowStockThreshold.coerceIn(1, 10_000),
                    category = category.trim().ifBlank { "General" },
                    synced = false
                )
            )
        }
    }

    fun updateProduct(
        existing: LocalInventoryEntity,
        productName: String,
        sku: String,
        priceCents: Long,
        currentStockLevel: Int,
        lowStockThreshold: Int
    ) {
        viewModelScope.launch {
            repository.upsertItem(
                existing.copy(
                    productName = productName.trim(),
                    sku = sku.trim().uppercase(),
                    priceCents = priceCents.coerceAtLeast(0L),
                    currentStockLevel = currentStockLevel.coerceAtLeast(0),
                    lowStockThreshold = lowStockThreshold.coerceIn(1, 10_000),
                    synced = false,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun adjustStock(id: Long, delta: Int) {
        viewModelScope.launch {
            repository.adjustStock(id, delta)
        }
    }

    fun deleteProduct(id: Long) {
        viewModelScope.launch {
            _cartQuantities.value = _cartQuantities.value - id
            repository.deleteItem(id)
        }
    }

    fun syncUnsyncedToCloud() {
        val uploader = onSyncToCloud ?: return
        viewModelScope.launch {
            _isSyncing.value = true
            val pending = repository.getUnsyncedItems()
            var syncedCount = 0
            var failedCount = 0
            for (item in pending) {
                val res = uploader(item)
                res.onSuccess { cloudId ->
                    repository.markSynced(item.id, cloudId)
                    syncedCount++
                }.onFailure {
                    failedCount++
                }
            }
            _isSyncing.value = false
            _syncMessage.value = when {
                pending.isEmpty() -> "All local items are already synced."
                failedCount == 0 -> "Synced $syncedCount item(s) to live register."
                else -> "Synced $syncedCount item(s); $failedCount failed."
            }
        }
    }
}
