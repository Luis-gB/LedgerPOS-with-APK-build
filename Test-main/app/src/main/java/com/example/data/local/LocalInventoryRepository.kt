package com.example.data.local

import com.example.data.Product
import kotlinx.coroutines.flow.Flow

class LocalInventoryRepository(
    private val dao: LocalInventoryDao
) {
    fun observeAllInventory(): Flow<List<LocalInventoryEntity>> = dao.observeAllInventory()

    fun observeLowStockInventory(): Flow<List<LocalInventoryEntity>> = dao.observeLowStockInventory()

    fun searchInventory(query: String): Flow<List<LocalInventoryEntity>> = dao.searchInventory(query)

    suspend fun getBySku(sku: String): LocalInventoryEntity? = dao.getBySku(sku)

    suspend fun getUnsyncedItems(): List<LocalInventoryEntity> = dao.getUnsyncedItems()

    suspend fun upsertItem(item: LocalInventoryEntity): Long = dao.insertOrReplace(item)

    suspend fun adjustStock(id: Long, delta: Int): Boolean = dao.adjustStockLevel(id, delta) > 0

    suspend fun decrementStockIfAvailable(sku: String, quantity: Int): Boolean {
        if (quantity <= 0) return false
        return dao.decrementStockIfAvailable(sku, quantity) > 0
    }

    suspend fun markSynced(id: Long, cloudId: String) = dao.markSynced(id, cloudId)

    suspend fun deleteItem(id: Long) = dao.deleteById(id)

    suspend fun syncCacheFromCloud(products: List<Product>) {
        val unsyncedSkus = dao.getUnsyncedItems().map { it.sku }.toSet()
        val entities = products
            .filter { it.sku !in unsyncedSkus }
            .map { product ->
                LocalInventoryEntity(
                    productName = product.name,
                    sku = product.sku,
                    priceCents = product.priceCents,
                    currentStockLevel = product.stockQuantity.toInt(),
                    lowStockThreshold = product.lowStockThreshold.toInt(),
                    category = product.category,
                    cloudId = product.id,
                    synced = true,
                    updatedAt = System.currentTimeMillis()
                )
            }
        dao.replaceAll(entities)
    }
}
