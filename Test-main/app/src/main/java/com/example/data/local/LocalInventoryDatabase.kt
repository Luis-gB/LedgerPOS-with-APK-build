package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [LocalInventoryEntity::class],
    version = 2,
    exportSchema = false
)
abstract class LocalInventoryDatabase : RoomDatabase() {
    abstract fun localInventoryDao(): LocalInventoryDao

    companion object {
        @Volatile
        private var instance: LocalInventoryDatabase? = null

        fun getInstance(context: Context): LocalInventoryDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalInventoryDatabase::class.java,
                    "ledger_pos_local_inventory.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
