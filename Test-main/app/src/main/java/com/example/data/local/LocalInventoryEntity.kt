package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "local_inventory",
    indices = [Index(value = ["sku"], unique = true)]
)
data class LocalInventoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "product_name")
    val productName: String,
    @ColumnInfo(name = "sku")
    val sku: String,
    @ColumnInfo(name = "price_cents")
    val priceCents: Long,
    @ColumnInfo(name = "current_stock_level")
    val currentStockLevel: Int,
    @ColumnInfo(name = "low_stock_threshold")
    val lowStockThreshold: Int = 5,
    @ColumnInfo(name = "category")
    val category: String = "General",
    @ColumnInfo(name = "cloud_id")
    val cloudId: String? = null,
    @ColumnInfo(name = "synced")
    val synced: Boolean = true,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
) {
    val priceDollars: Double
        get() = priceCents / 100.0
}
