package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProductEntity::class,
        StockMovementEntity::class,
        SupplierEntity::class,
        CrateEntity::class,
        CrateItemEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class WarehouseDatabase : RoomDatabase() {
    abstract fun warehouseDao(): WarehouseDao

    companion object {
        @Volatile
        private var INSTANCE: WarehouseDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE products ADD COLUMN isVerifiedInCurrentRound INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE products ADD COLUMN lastVerifiedAtMillis INTEGER"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `crates` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `code` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `zoneCode` TEXT NOT NULL,
                        `binLocation` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `isVerifiedInCurrentRound` INTEGER NOT NULL,
                        `lastVerifiedAtMillis` INTEGER,
                        `updatedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_crates_code` ON `crates` (`code`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `crate_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `crateId` INTEGER NOT NULL,
                        `productId` INTEGER,
                        `itemName` TEXT NOT NULL,
                        `spec` TEXT NOT NULL,
                        `quantity` INTEGER NOT NULL,
                        `unit` TEXT NOT NULL,
                        FOREIGN KEY(`crateId`) REFERENCES `crates`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_crate_items_crateId` ON `crate_items` (`crateId`)"
                )
            }
        }

        fun getInstance(context: Context): WarehouseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WarehouseDatabase::class.java,
                    "supermarket_wms.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
