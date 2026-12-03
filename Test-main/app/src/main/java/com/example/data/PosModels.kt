package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class PaymentMethod(val label: String) {
    CARD("Card"),
    TAP_TO_PAY("Tap to Pay"),
    CASH("Cash"),
    DIGITAL_WALLET("Wallet");

    companion object {
        fun fromRaw(raw: String): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: CARD
    }
}

enum class OrderStatus(val label: String) {
    COMPLETED("Completed"),
    REFUNDED("Refunded");

    companion object {
        fun fromRaw(raw: String): OrderStatus =
            entries.firstOrNull { it.name == raw } ?: COMPLETED
    }
}

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val sku: String = "",
    val category: String = "General",
    val priceCents: Long = 0L,
    val costCents: Long = 0L,
    val stockQuantity: Long = 0L,
    val lowStockThreshold: Long = 5L,
    val active: Boolean = true,
    val barcode: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isLowStock: Boolean
        get() = stockQuantity in 1L..lowStockThreshold

    val isOutOfStock: Boolean
        get() = stockQuantity <= 0L
}

@Keep
@IgnoreExtraProperties
data class PosOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val receiptNumber: String = "",
    val status: String = OrderStatus.COMPLETED.name,
    val paymentMethod: String = PaymentMethod.CARD.name,
    val subtotalCents: Long = 0L,
    val taxCents: Long = 0L,
    val discountCents: Long = 0L,
    val totalCents: Long = 0L,
    val amountTenderedCents: Long = 0L,
    val changeDueCents: Long = 0L,
    val itemCount: Long = 0L,
    val itemsSummary: String = "",
    val customerNote: String? = null,
    val refundReason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun orderStatus(): OrderStatus = OrderStatus.fromRaw(status)
    fun paymentMethodEnum(): PaymentMethod = PaymentMethod.fromRaw(paymentMethod)
}

@Keep
@IgnoreExtraProperties
data class OrderLineItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderId: String = "",
    val productId: String = "",
    val productName: String = "",
    val sku: String = "",
    val unitPriceCents: Long = 0L,
    val quantity: Long = 0L,
    val lineTotalCents: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoreSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val storeName: String = "LedgerPOS Store",
    val taxRateBps: Long = 825L,
    val receiptCounter: Long = 1001L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CartItem(
    val product: Product,
    val quantity: Int
) {
    val lineTotalCents: Long
        get() = product.priceCents * quantity
}

data class CompletedReceipt(
    val order: PosOrder,
    val lineItems: List<OrderLineItem>
)

data class DailySalesRevenue(
    val dateKey: String,
    val label: String,
    val revenueCents: Long,
    val orderCount: Int
)

fun aggregateDailySalesRevenue(orders: List<PosOrder>): List<DailySalesRevenue> {
    val keyFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val labelFormatter = SimpleDateFormat("MMM d", Locale.US)

    val buckets = sortedMapOf<String, Pair<String, MutableList<PosOrder>>>()
    orders.asSequence()
        .filter { it.orderStatus() == OrderStatus.COMPLETED }
        .forEach { order ->
            val date = order.createdAt?.toDate() ?: Date()
            val key = keyFormatter.format(date)
            val label = labelFormatter.format(date)
            val entry = buckets.getOrPut(key) { label to mutableListOf() }
            entry.second.add(order)
        }

    return buckets.entries.map { (key, value) ->
        val (label, dayOrders) = value
        DailySalesRevenue(
            dateKey = key,
            label = label,
            revenueCents = dayOrders.sumOf { it.totalCents },
            orderCount = dayOrders.size
        )
    }
}

fun formatCents(cents: Long): String {
    val formatter = NumberFormat.getCurrencyInstance(Locale.US)
    return formatter.format(cents / 100.0)
}
