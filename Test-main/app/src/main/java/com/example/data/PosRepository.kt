package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToLong

class PosRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun productsCol(userId: String) =
        db.collection("users").document(userId).collection("products")

    private fun ordersCol(userId: String) =
        db.collection("users").document(userId).collection("orders")

    private fun storeSettingsDoc(userId: String) =
        db.collection("users").document(userId).collection("settings").document("store")

    fun observeProducts(userId: String): Flow<List<Product>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/products"
        emitAll(
            productsCol(userId)
                .orderBy("name", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Product::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeOrders(userId: String): Flow<List<PosOrder>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/orders"
        emitAll(
            ordersCol(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PosOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeDailySalesRevenue(userId: String): Flow<List<DailySalesRevenue>> =
        observeOrders(userId).map { orders -> aggregateDailySalesRevenue(orders) }

    suspend fun fetchDailySalesRevenue(userId: String): Result<List<DailySalesRevenue>> {
        val path = "users/$userId/orders"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val snapshot = ordersCol(userId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .get()
                .await()
            val orders = snapshot.toObjects(
                PosOrder::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(aggregateDailySalesRevenue(orders))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    fun observeStoreSettings(userId: String): Flow<StoreSettings?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val docRef = storeSettingsDoc(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            StoreSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun getOrderLineItems(userId: String, orderId: String): Result<List<OrderLineItem>> {
        val path = "users/$userId/orders/$orderId/lineItems"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(orderId.isNotBlank()) { "Order ID must not be blank" }
            val snapshot = ordersCol(userId).document(orderId)
                .collection("lineItems")
                .get()
                .await()
            val items = snapshot.toObjects(
                OrderLineItem::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun ensureStoreSettings(userId: String, defaultStoreName: String): Result<Unit> {
        val docRef = storeSettingsDoc(userId)
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = defaultStoreName.trim().ifBlank { "LedgerPOS Store" }.take(60)
                val payload = mapOf(
                    "userId" to uid,
                    "storeName" to safeName,
                    "taxRateBps" to 825L,
                    "receiptCounter" to 1001L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateStoreSettings(
        userId: String,
        storeName: String,
        taxRateBps: Long
    ): Result<Unit> {
        val docRef = storeSettingsDoc(userId)
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val cleanName = storeName.trim()
            require(cleanName.length in 1..60) { "Store name must be between 1 and 60 characters" }
            require(taxRateBps in 0L..2500L) { "Tax rate must be between 0% and 25%" }
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "storeName" to cleanName,
                        "taxRateBps" to taxRateBps,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "storeName" to cleanName,
                        "taxRateBps" to taxRateBps,
                        "receiptCounter" to 1001L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun upsertProduct(
        userId: String,
        productId: String?,
        name: String,
        sku: String,
        category: String,
        priceCents: Long,
        costCents: Long,
        stockQuantity: Long,
        lowStockThreshold: Long,
        active: Boolean,
        barcode: String?
    ): Result<String> {
        var path = "users/$userId/products"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }

            val cleanName = name.trim()
            val cleanSku = sku.trim().uppercase()
            val cleanCategory = category.trim().ifBlank { "General" }
            val cleanBarcode = barcode?.trim()?.takeIf { it.isNotEmpty() }

            require(cleanName.length in 1..80) { "Product name must be 1–80 characters" }
            require(cleanSku.length in 1..32) { "SKU must be 1–32 characters" }
            require(cleanCategory.length in 1..40) { "Category must be 1–40 characters" }
            require(priceCents in 0L..100_000_000L) { "Price out of valid range" }
            require(costCents in 0L..100_000_000L) { "Cost out of valid range" }
            require(stockQuantity in 0L..1_000_000L) { "Stock quantity must be 0–1,000,000" }
            require(lowStockThreshold in 0L..10_000L) { "Low stock threshold must be 0–10,000" }
            if (cleanBarcode != null) {
                require(cleanBarcode.length <= 64) { "Barcode must be at most 64 characters" }
            }

            if (productId.isNullOrBlank()) {
                val docRef = productsCol(uid).document()
                path = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "sku" to cleanSku,
                    "category" to cleanCategory,
                    "priceCents" to priceCents,
                    "costCents" to costCents,
                    "stockQuantity" to stockQuantity,
                    "lowStockThreshold" to lowStockThreshold,
                    "active" to active,
                    "barcode" to cleanBarcode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = productsCol(uid).document(productId)
                path = docRef.path
                val updates = mutableMapOf<String, Any>(
                    "name" to cleanName,
                    "sku" to cleanSku,
                    "category" to cleanCategory,
                    "priceCents" to priceCents,
                    "costCents" to costCents,
                    "stockQuantity" to stockQuantity,
                    "lowStockThreshold" to lowStockThreshold,
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanBarcode != null) {
                    updates["barcode"] = cleanBarcode
                } else {
                    updates["barcode"] = FieldValue.delete()
                }
                docRef.update(updates).await()
                Result.success(productId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (productId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun adjustStock(userId: String, productId: String, delta: Long): Result<Unit> {
        val docRef = productsCol(userId).document(productId)
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(productId.isNotBlank()) { "Product ID must not be blank" }
            db.runTransaction { tx ->
                val snapshot = tx.get(docRef)
                if (!snapshot.exists()) {
                    throw IllegalStateException("Product no longer exists")
                }
                val currentStock = snapshot.getLong("stockQuantity") ?: 0L
                val updatedStock = (currentStock + delta).coerceIn(0L, 1_000_000L)
                tx.update(
                    docRef,
                    mapOf(
                        "stockQuantity" to updatedStock,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(userId: String, productId: String): Result<Unit> {
        val docRef = productsCol(userId).document(productId)
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(productId.isNotBlank()) { "Product ID must not be blank" }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun seedStarterCatalog(userId: String): Result<Unit> {
        val colPath = "users/$userId/products"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val batch = db.batch()
            val starterItems = listOf(
                Triple("Single Origin Espresso", "BEV-101", Triple("Beverages", 375L, 48L)),
                Triple("Oat Milk Cortado", "BEV-102", Triple("Beverages", 525L, 36L)),
                Triple("Matcha Tonic", "BEV-103", Triple("Beverages", 595L, 22L)),
                Triple("Almond Croissant", "BAK-201", Triple("Bakery", 475L, 14L)),
                Triple("Cardamom Knot", "BAK-202", Triple("Bakery", 450L, 4L)),
                Triple("Stoneware Pour-Over", "MER-301", Triple("Merchandise", 3400L, 9L)),
                Triple("House Blend Beans 12oz", "PAN-401", Triple("Pantry", 1850L, 18L)),
                Triple("Canvas Tote Bag", "MER-302", Triple("Merchandise", 2200L, 0L))
            )
            starterItems.forEach { (name, sku, meta) ->
                val (category, price, stock) = meta
                val docRef = productsCol(uid).document()
                val payload = mapOf(
                    "userId" to uid,
                    "name" to name,
                    "sku" to sku,
                    "category" to category,
                    "priceCents" to price,
                    "costCents" to (price / 3L),
                    "stockQuantity" to stock,
                    "lowStockThreshold" to 5L,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(docRef, payload)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }

    /**
     * Atomically verifies live stock, decrements inventory, increments receipt counter,
     * creates the order ledger document, and records immutable line items in one Firestore transaction.
     */
    suspend fun processPaymentTransaction(
        userId: String,
        cartItems: List<CartItem>,
        paymentMethod: PaymentMethod,
        discountCents: Long,
        amountTenderedCents: Long,
        taxRateBps: Long,
        customerNote: String?
    ): Result<CompletedReceipt> {
        val ordersPath = "users/$userId/orders"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(cartItems.isNotEmpty()) { "Cart cannot be empty" }
            require(taxRateBps in 0L..2500L) { "Invalid tax rate" }

            val cleanNote = customerNote?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
            val orderDocRef = ordersCol(uid).document()
            val settingsRef = storeSettingsDoc(uid)

            val receiptResult = db.runTransaction { tx ->
                // 1. ALL READS FIRST (Firestore transaction requirement)
                val settingsSnap = tx.get(settingsRef)
                val productSnaps = cartItems.map { item ->
                    val ref = productsCol(uid).document(item.product.id)
                    item to tx.get(ref)
                }

                // 2. VALIDATE LIVE STOCK & COMPUTE TOTALS
                val currentCounter = if (settingsSnap.exists()) {
                    (settingsSnap.getLong("receiptCounter") ?: 1001L).coerceAtLeast(1000L)
                } else {
                    1001L
                }
                val activeTaxRateBps = if (settingsSnap.exists()) {
                    (settingsSnap.getLong("taxRateBps") ?: taxRateBps).coerceIn(0L, 2500L)
                } else {
                    taxRateBps
                }

                var subtotalCents = 0L
                var totalUnits = 0L
                val updatedStocks = mutableListOf<Pair<String, Long>>()

                for ((cartItem, snap) in productSnaps) {
                    if (!snap.exists()) {
                        throw IllegalStateException("${cartItem.product.name} is no longer in inventory.")
                    }
                    val liveStock = snap.getLong("stockQuantity") ?: 0L
                    val livePrice = snap.getLong("priceCents") ?: cartItem.product.priceCents
                    val liveActive = snap.getBoolean("active") ?: true
                    if (!liveActive) {
                        throw IllegalStateException("${cartItem.product.name} is archived and cannot be sold.")
                    }
                    if (liveStock < cartItem.quantity) {
                        throw IllegalStateException(
                            "Insufficient stock for ${cartItem.product.name}: $liveStock available, ${cartItem.quantity} requested."
                        )
                    }
                    subtotalCents += livePrice * cartItem.quantity
                    totalUnits += cartItem.quantity
                    updatedStocks += snap.reference.id to (liveStock - cartItem.quantity)
                }

                val safeDiscount = discountCents.coerceIn(0L, subtotalCents)
                val taxableAmount = (subtotalCents - safeDiscount).coerceAtLeast(0L)
                val taxCents = ((taxableAmount * activeTaxRateBps) / 10_000.0).roundToLong()
                val totalCents = taxableAmount + taxCents

                val resolvedTendered = if (paymentMethod == PaymentMethod.CASH) {
                    amountTenderedCents
                } else {
                    totalCents
                }
                if (resolvedTendered < totalCents) {
                    throw IllegalStateException("Amount tendered is less than order total.")
                }
                val changeDueCents = (resolvedTendered - totalCents).coerceAtLeast(0L)
                val receiptNumber = "POS-$currentCounter"

                val summaryPreview = cartItems.take(3).joinToString(", ") {
                    "${it.quantity}x ${it.product.name}"
                }.let { preview ->
                    if (cartItems.size > 3) "$preview +${cartItems.size - 3} more" else preview
                }.take(300)

                // 3. ALL WRITES AFTER READS
                for ((prodId, newStock) in updatedStocks) {
                    tx.update(
                        productsCol(uid).document(prodId),
                        mapOf(
                            "stockQuantity" to newStock,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (settingsSnap.exists()) {
                    tx.update(
                        settingsRef,
                        mapOf(
                            "receiptCounter" to (currentCounter + 1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        settingsRef,
                        mapOf(
                            "userId" to uid,
                            "storeName" to "LedgerPOS Store",
                            "taxRateBps" to activeTaxRateBps,
                            "receiptCounter" to (currentCounter + 1L),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val orderPayload = mapOf(
                    "userId" to uid,
                    "receiptNumber" to receiptNumber,
                    "status" to OrderStatus.COMPLETED.name,
                    "paymentMethod" to paymentMethod.name,
                    "subtotalCents" to subtotalCents,
                    "taxCents" to taxCents,
                    "discountCents" to safeDiscount,
                    "totalCents" to totalCents,
                    "amountTenderedCents" to resolvedTendered,
                    "changeDueCents" to changeDueCents,
                    "itemCount" to totalUnits,
                    "itemsSummary" to summaryPreview,
                    "customerNote" to cleanNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }

                tx.set(orderDocRef, orderPayload)

                val lineItemModels = mutableListOf<OrderLineItem>()
                cartItems.forEachIndexed { idx, cartItem ->
                    val liRef = orderDocRef.collection("lineItems").document("item_${idx + 1}")
                    val liveSnap = productSnaps[idx].second
                    val livePrice = liveSnap.getLong("priceCents") ?: cartItem.product.priceCents
                    val lineTotal = livePrice * cartItem.quantity
                    val liPayload = mapOf(
                        "userId" to uid,
                        "orderId" to orderDocRef.id,
                        "productId" to cartItem.product.id,
                        "productName" to cartItem.product.name.take(80),
                        "sku" to cartItem.product.sku.take(32),
                        "unitPriceCents" to livePrice,
                        "quantity" to cartItem.quantity.toLong(),
                        "lineTotalCents" to lineTotal,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    tx.set(liRef, liPayload)
                    lineItemModels += OrderLineItem(
                        id = liRef.id,
                        userId = uid,
                        orderId = orderDocRef.id,
                        productId = cartItem.product.id,
                        productName = cartItem.product.name,
                        sku = cartItem.product.sku,
                        unitPriceCents = livePrice,
                        quantity = cartItem.quantity.toLong(),
                        lineTotalCents = lineTotal
                    )
                }

                val orderModel = PosOrder(
                    id = orderDocRef.id,
                    userId = uid,
                    receiptNumber = receiptNumber,
                    status = OrderStatus.COMPLETED.name,
                    paymentMethod = paymentMethod.name,
                    subtotalCents = subtotalCents,
                    taxCents = taxCents,
                    discountCents = safeDiscount,
                    totalCents = totalCents,
                    amountTenderedCents = resolvedTendered,
                    changeDueCents = changeDueCents,
                    itemCount = totalUnits,
                    itemsSummary = summaryPreview,
                    customerNote = cleanNote
                )

                CompletedReceipt(order = orderModel, lineItems = lineItemModels)
            }.await()

            Result.success(receiptResult)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ordersPath)
            Result.failure(e)
        }
    }

    /**
     * Atomically marks a COMPLETED order as REFUNDED and restores sold inventory units.
     */
    suspend fun refundOrderTransaction(
        userId: String,
        orderId: String,
        reason: String
    ): Result<Unit> {
        val orderRef = ordersCol(userId).document(orderId)
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val cleanReason = reason.trim().ifBlank { "Customer return" }.take(200)

            val lineItemsSnap = orderRef.collection("lineItems").get().await()
            val lineItems = lineItemsSnap.toObjects(
                OrderLineItem::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )

            db.runTransaction { tx ->
                val orderSnap = tx.get(orderRef)
                if (!orderSnap.exists()) {
                    throw IllegalStateException("Order not found.")
                }
                val currentStatus = orderSnap.getString("status")
                if (currentStatus != OrderStatus.COMPLETED.name) {
                    throw IllegalStateException("Only completed orders can be refunded.")
                }

                val productReads = lineItems.map { li ->
                    li to tx.get(productsCol(uid).document(li.productId))
                }

                tx.update(
                    orderRef,
                    mapOf(
                        "status" to OrderStatus.REFUNDED.name,
                        "refundReason" to cleanReason,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                for ((li, prodSnap) in productReads) {
                    if (prodSnap.exists()) {
                        val currentStock = prodSnap.getLong("stockQuantity") ?: 0L
                        val restored = (currentStock + li.quantity).coerceAtMost(1_000_000L)
                        tx.update(
                            prodSnap.reference,
                            mapOf(
                                "stockQuantity" to restored,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                null
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, orderRef.path)
            Result.failure(e)
        }
    }
}
