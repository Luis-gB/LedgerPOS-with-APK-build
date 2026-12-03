package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LocalInventoryDao
import com.example.data.local.LocalInventoryDatabase
import com.example.data.local.LocalInventoryEntity
import com.example.data.local.LocalInventoryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalInventoryDatabaseTest {

    private lateinit var database: LocalInventoryDatabase
    private lateinit var dao: LocalInventoryDao
    private lateinit var repository: LocalInventoryRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, LocalInventoryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.localInventoryDao()
        repository = LocalInventoryRepository(dao)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertAndObserveInventory_returnsSortedProducts() = runTest {
        val espresso = LocalInventoryEntity(
            productName = "Espresso",
            sku = "BEV-101",
            priceCents = 375L,
            currentStockLevel = 25,
            lowStockThreshold = 5,
            category = "Beverages"
        )
        val croissant = LocalInventoryEntity(
            productName = "Almond Croissant",
            sku = "BAK-201",
            priceCents = 475L,
            currentStockLevel = 3,
            lowStockThreshold = 5,
            category = "Bakery"
        )

        repository.upsertItem(espresso)
        repository.upsertItem(croissant)

        val all = repository.observeAllInventory().first()
        assertEquals(2, all.size)
        assertEquals("Almond Croissant", all[0].productName)
        assertEquals("BAK-201", all[0].sku)
        assertEquals(475L, all[0].priceCents)
        assertEquals(3, all[0].currentStockLevel)

        val lowStock = repository.observeLowStockInventory().first()
        assertEquals(1, lowStock.size)
        assertEquals("BAK-201", lowStock[0].sku)
    }

    @Test
    fun decrementAndAdjustStock_enforcesNonNegativeStock() = runTest {
        val id = repository.upsertItem(
            LocalInventoryEntity(
                productName = "Matcha Tonic",
                sku = "BEV-103",
                priceCents = 595L,
                currentStockLevel = 4
            )
        )

        assertTrue(repository.decrementStockIfAvailable("BEV-103", 3))
        assertEquals(1, repository.getBySku("BEV-103")?.currentStockLevel)

        // Cannot decrement more than current stock level
        assertFalse(repository.decrementStockIfAvailable("BEV-103", 2))
        assertEquals(1, repository.getBySku("BEV-103")?.currentStockLevel)

        // Adjust stock upward and downward clamped at 0
        assertTrue(repository.adjustStock(id, 10))
        assertEquals(11, repository.getBySku("BEV-103")?.currentStockLevel)

        assertTrue(repository.adjustStock(id, -50))
        assertEquals(0, repository.getBySku("BEV-103")?.currentStockLevel)
    }

    @Test
    fun searchAndDeleteInventory_worksCorrectly() = runTest {
        val id = repository.upsertItem(
            LocalInventoryEntity(
                productName = "Stoneware Mug",
                sku = "MER-301",
                priceCents = 1800L,
                currentStockLevel = 12
            )
        )

        val searchResults = repository.searchInventory("MER-301").first()
        assertEquals(1, searchResults.size)
        assertNotNull(dao.getById(id))

        repository.deleteItem(id)
        assertNull(dao.getById(id))
    }

    @Test
    fun syncCacheFromCloud_replacesLocalRowsAtomically() = runTest {
        repository.upsertItem(
            LocalInventoryEntity(
                productName = "Old Item",
                sku = "OLD-001",
                priceCents = 100L,
                currentStockLevel = 1
            )
        )

        val cloudProducts = listOf(
            com.example.data.Product(
                id = "c1",
                userId = "u1",
                name = "Pour Over Kettle",
                sku = "EQP-101",
                category = "Equipment",
                priceCents = 6500L,
                stockQuantity = 7L,
                lowStockThreshold = 2L
            )
        )

        repository.syncCacheFromCloud(cloudProducts)
        val synced = repository.observeAllInventory().first()
        assertEquals(1, synced.size)
        assertEquals("EQP-101", synced[0].sku)
        assertEquals(7, synced[0].currentStockLevel)
    }

    @Test
    fun syncCacheFromCloud_preservesUnsyncedItems_andMarkSyncedUpdatesRow() = runTest {
        val localId = repository.upsertItem(
            LocalInventoryEntity(
                productName = "Offline Honey Latte",
                sku = "BEV-999",
                priceCents = 625L,
                currentStockLevel = 8,
                synced = false
            )
        )

        val cloudProducts = listOf(
            com.example.data.Product(
                id = "c2",
                userId = "u1",
                name = "Cold Brew Bottle",
                sku = "BEV-202",
                category = "Beverages",
                priceCents = 500L,
                stockQuantity = 14L,
                lowStockThreshold = 4L
            )
        )

        repository.syncCacheFromCloud(cloudProducts)

        val allAfterSync = repository.observeAllInventory().first()
        assertEquals(2, allAfterSync.size)
        val unsynced = repository.getUnsyncedItems()
        assertEquals(1, unsynced.size)
        assertEquals("BEV-999", unsynced[0].sku)

        repository.markSynced(localId, "cloud_999")
        assertTrue(repository.getUnsyncedItems().isEmpty())
        val updatedLocal = repository.getBySku("BEV-999")
        assertNotNull(updatedLocal)
        assertTrue(updatedLocal!!.synced)
        assertEquals("cloud_999", updatedLocal.cloudId)
    }
}
