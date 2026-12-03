package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CartItem
import com.example.data.CompletedReceipt
import com.example.data.DailySalesRevenue
import com.example.data.OrderLineItem
import com.example.data.PaymentMethod
import com.example.data.PosOrder
import com.example.data.PosRepository
import com.example.data.Product
import com.example.data.StoreSettings
import com.example.data.UiState
import com.example.data.aggregateDailySalesRevenue
import com.example.data.local.LocalInventoryRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

data class CartSummary(
    val items: List<CartItem> = emptyList(),
    val subtotalCents: Long = 0L,
    val discountCents: Long = 0L,
    val taxCents: Long = 0L,
    val totalCents: Long = 0L,
    val itemCount: Int = 0,
    val taxRateBps: Long = 825L
)

class PosViewModel(
    private val repository: PosRepository,
    private val currentUserId: String,
    private val localInventoryRepository: LocalInventoryRepository? = null
) : ViewModel() {

    val productsState: StateFlow<UiState<List<Product>>> =
        repository.observeProducts(currentUserId)
            .map<List<Product>, UiState<List<Product>>> { products ->
                localInventoryRepository?.syncCacheFromCloud(products)
                UiState.Success(products)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing products", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load inventory"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val ordersState: StateFlow<UiState<List<PosOrder>>> =
        repository.observeOrders(currentUserId)
            .map<List<PosOrder>, UiState<List<PosOrder>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing orders", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load sales ledger"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val dailySalesRevenueState: StateFlow<UiState<List<DailySalesRevenue>>> =
        ordersState.map { state ->
            when (state) {
                is UiState.Loading -> UiState.Loading
                is UiState.Error -> UiState.Error(state.message)
                is UiState.Success -> UiState.Success(aggregateDailySalesRevenue(state.data))
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val storeSettings: StateFlow<StoreSettings> =
        repository.observeStoreSettings(currentUserId)
            .map { it ?: StoreSettings(userId = currentUserId) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing store settings", firestoreError ?: error)
                emit(StoreSettings(userId = currentUserId))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = StoreSettings(userId = currentUserId)
            )

    private val _cartQuantities = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val _discountCents = MutableStateFlow(0L)

    val cartSummary: StateFlow<CartSummary> = combine(
        productsState,
        _cartQuantities,
        _discountCents,
        storeSettings
    ) { prodState, qtyMap, discount, settings ->
        val products = (prodState as? UiState.Success)?.data ?: emptyList()
        val productMap = products.associateBy { it.id }
        val items = qtyMap.entries.mapNotNull { (prodId, qty) ->
            val product = productMap[prodId] ?: return@mapNotNull null
            val clampedQty = qty.coerceAtMost(product.stockQuantity.toInt())
            if (clampedQty <= 0 || !product.active) null else CartItem(product, clampedQty)
        }
        val subtotal = items.sumOf { it.lineTotalCents }
        val safeDiscount = discount.coerceIn(0L, subtotal)
        val taxable = (subtotal - safeDiscount).coerceAtLeast(0L)
        val tax = ((taxable * settings.taxRateBps) / 10_000.0).roundToLong()
        CartSummary(
            items = items,
            subtotalCents = subtotal,
            discountCents = safeDiscount,
            taxCents = tax,
            totalCents = taxable + tax,
            itemCount = items.sumOf { it.quantity },
            taxRateBps = settings.taxRateBps
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = CartSummary()
    )

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _completedReceipt = MutableStateFlow<CompletedReceipt?>(null)
    val completedReceipt: StateFlow<CompletedReceipt?> = _completedReceipt.asStateFlow()

    private val _selectedOrderLineItems = MutableStateFlow<List<OrderLineItem>>(emptyList())
    val selectedOrderLineItems: StateFlow<List<OrderLineItem>> = _selectedOrderLineItems.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureStoreSettings(currentUserId, "LedgerPOS Store")
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun dismissCompletedReceipt() {
        _completedReceipt.value = null
    }

    fun addToCart(product: Product) {
        if (!product.active || product.stockQuantity <= 0L) {
            _statusMessage.value = "${product.name} is currently out of stock."
            return
        }
        val current = _cartQuantities.value[product.id] ?: 0
        if (current + 1 > product.stockQuantity) {
            _statusMessage.value = "Only ${product.stockQuantity} units of ${product.name} in stock."
            return
        }
        _cartQuantities.value = _cartQuantities.value + (product.id to (current + 1))
    }

    fun updateCartQuantity(productId: String, newQty: Int, maxStock: Long) {
        if (newQty <= 0) {
            _cartQuantities.value = _cartQuantities.value - productId
        } else {
            val clamped = newQty.coerceAtMost(maxStock.toInt().coerceAtLeast(0))
            if (clamped <= 0) {
                _cartQuantities.value = _cartQuantities.value - productId
            } else {
                _cartQuantities.value = _cartQuantities.value + (productId to clamped)
            }
        }
    }

    fun clearCart() {
        _cartQuantities.value = emptyMap()
        _discountCents.value = 0L
    }

    fun setDiscountCents(cents: Long) {
        _discountCents.value = cents.coerceAtLeast(0L)
    }

    fun processPayment(
        paymentMethod: PaymentMethod,
        amountTenderedCents: Long,
        customerNote: String?,
        onDone: () -> Unit = {}
    ) {
        val snapshot = cartSummary.value
        if (snapshot.items.isEmpty()) {
            _statusMessage.value = "Add at least one item before taking payment."
            return
        }
        viewModelScope.launch {
            _isProcessing.value = true
            val result = repository.processPaymentTransaction(
                userId = currentUserId,
                cartItems = snapshot.items,
                paymentMethod = paymentMethod,
                discountCents = snapshot.discountCents,
                amountTenderedCents = amountTenderedCents,
                taxRateBps = snapshot.taxRateBps,
                customerNote = customerNote
            )
            _isProcessing.value = false
            result.onSuccess { receipt ->
                clearCart()
                _completedReceipt.value = receipt
                onDone()
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Payment processing failed."
            }
        }
    }

    fun saveProduct(
        productId: String?,
        name: String,
        sku: String,
        category: String,
        priceCents: Long,
        costCents: Long,
        stockQuantity: Long,
        lowStockThreshold: Long,
        active: Boolean,
        barcode: String?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isProcessing.value = true
            val result = repository.upsertProduct(
                userId = currentUserId,
                productId = productId,
                name = name,
                sku = sku,
                category = category,
                priceCents = priceCents,
                costCents = costCents,
                stockQuantity = stockQuantity,
                lowStockThreshold = lowStockThreshold,
                active = active,
                barcode = barcode
            )
            _isProcessing.value = false
            result.onSuccess {
                _statusMessage.value = if (productId == null) "Product added to inventory." else "Product updated."
                onSuccess()
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not save product."
            }
        }
    }

    fun adjustProductStock(productId: String, delta: Long) {
        viewModelScope.launch {
            val result = repository.adjustStock(currentUserId, productId, delta)
            result.onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to adjust stock."
            }
        }
    }

    fun deleteProduct(productId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isProcessing.value = true
            val result = repository.deleteProduct(currentUserId, productId)
            _isProcessing.value = false
            result.onSuccess {
                _cartQuantities.value = _cartQuantities.value - productId
                _statusMessage.value = "Product removed."
                onSuccess()
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not delete product."
            }
        }
    }

    fun seedStarterCatalog() {
        viewModelScope.launch {
            _isProcessing.value = true
            val result = repository.seedStarterCatalog(currentUserId)
            _isProcessing.value = false
            result.onSuccess {
                _statusMessage.value = "Starter catalog synced to cloud inventory."
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to add starter catalog."
            }
        }
    }

    fun loadOrderLineItems(orderId: String) {
        viewModelScope.launch {
            _selectedOrderLineItems.value = emptyList()
            val result = repository.getOrderLineItems(currentUserId, orderId)
            result.onSuccess { items ->
                _selectedOrderLineItems.value = items
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to load receipt items."
            }
        }
    }

    fun refundOrder(orderId: String, reason: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isProcessing.value = true
            val result = repository.refundOrderTransaction(currentUserId, orderId, reason)
            _isProcessing.value = false
            result.onSuccess {
                _statusMessage.value = "Order refunded and stock restored."
                onSuccess()
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Refund failed."
            }
        }
    }

    fun saveStoreSettings(storeName: String, taxRateBps: Long, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isProcessing.value = true
            val result = repository.updateStoreSettings(currentUserId, storeName, taxRateBps)
            _isProcessing.value = false
            result.onSuccess {
                _statusMessage.value = "Store settings saved."
                onSuccess()
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not update settings."
            }
        }
    }

    private companion object {
        const val TAG = "PosViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
