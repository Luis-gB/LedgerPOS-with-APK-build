package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalInventoryDao {

    @Query("SELECT * FROM local_inventory ORDER BY product_name ASC")
    fun observeAllInventory(): Flow<List<LocalInventoryEntity>>

    @Query(
        "SELECT * FROM local_inventory " +
            "WHERE current_stock_level <= low_stock_threshold " +
            "ORDER BY current_stock_level ASC, product_name ASC"
    )
    fun observeLowStockInventory(): Flow<List<LocalInventoryEntity>>

    @Query(
        "SELECT * FROM local_inventory " +
            "WHERE product_name LIKE '%' || :query || '%' " +
            "OR sku LIKE '%' || :query || '%' " +
            "ORDER BY product_name ASC"
    )
    fun searchInventory(query: String): Flow<List<LocalInventoryEntity>>

    @Query("SELECT * FROM local_inventory WHERE synced = 0 ORDER BY product_name ASC")
    suspend fun getUnsyncedItems(): List<LocalInventoryEntity>

    @Query("SELECT * FROM local_inventory WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): LocalInventoryEntity?

    @Query("SELECT * FROM local_inventory WHERE sku = :sku LIMIT 1")
    suspend fun getBySku(sku: String): LocalInventoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(item: LocalInventoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<LocalInventoryEntity>)

    @Update
    suspend fun update(item: LocalInventoryEntity)

    @Query(
        "UPDATE local_inventory " +
            "SET current_stock_level = MAX(0, current_stock_level + :delta), updated_at = :updatedAt " +
            "WHERE id = :id"
    )
    suspend fun adjustStockLevel(
        id: Long,
        delta: Int,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Query(
        "UPDATE local_inventory " +
            "SET current_stock_level = current_stock_level - :quantity, updated_at = :updatedAt " +
            "WHERE sku = :sku AND current_stock_level >= :quantity"
    )
    suspend fun decrementStockIfAvailable(
        sku: String,
        quantity: Int,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Query(
        "UPDATE local_inventory " +
            "SET synced = 1, cloud_id = :cloudId, updated_at = :updatedAt " +
            "WHERE id = :id"
    )
    suspend fun markSynced(
        id: Long,
        cloudId: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM local_inventory WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM local_inventory WHERE synced = 1")
    suspend fun deleteSynced()

    @Query("DELETE FROM local_inventory")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(items: List<LocalInventoryEntity>) {
        deleteSynced()
        if (items.isNotEmpty()) {
            insertAll(items)
        }
    }
}
