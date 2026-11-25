package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WarehouseDao {
    // --- Products ---
    @Query("SELECT * FROM products ORDER BY updatedAtMillis DESC")
    fun observeAllProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE barcode = :barcode LIMIT 1")
    suspend fun getProductByBarcode(barcode: String): ProductEntity?

    @Query("SELECT * FROM products WHERE sku = :sku LIMIT 1")
    suspend fun getProductBySku(sku: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: ProductEntity): Long

    @Update
    suspend fun updateProduct(product: ProductEntity)

    @Delete
    suspend fun deleteProduct(product: ProductEntity)

    // --- Shift QR Check-in / Verification ---
    @Query("UPDATE products SET isVerifiedInCurrentRound = 0")
    suspend fun resetVerificationRound()

    @Query("UPDATE products SET isVerifiedInCurrentRound = :verified, lastVerifiedAtMillis = :timestamp, updatedAtMillis = :timestamp WHERE id = :productId")
    suspend fun setProductVerified(productId: Long, verified: Boolean, timestamp: Long)

    @Query("DELETE FROM products WHERE isVerifiedInCurrentRound = 0")
    suspend fun deleteAllUnverifiedProducts(): Int

    // --- Suppliers ---
    @Query("SELECT * FROM suppliers ORDER BY createdAtMillis DESC")
    fun observeAllSuppliers(): Flow<List<SupplierEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSupplier(supplier: SupplierEntity): Long

    @Update
    suspend fun updateSupplier(supplier: SupplierEntity)

    @Delete
    suspend fun deleteSupplier(supplier: SupplierEntity)

    // --- Dynamic Multi-Item Crates ---
    @Transaction
    @Query("SELECT * FROM crates ORDER BY updatedAtMillis DESC")
    fun observeAllCratesWithItems(): Flow<List<CrateWithItems>>

    @Transaction
    @Query("SELECT * FROM crates WHERE id = :id LIMIT 1")
    suspend fun getCrateWithItemsById(id: Long): CrateWithItems?

    @Transaction
    @Query("SELECT * FROM crates WHERE code = :code LIMIT 1")
    suspend fun getCrateWithItemsByCode(code: String): CrateWithItems?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrate(crate: CrateEntity): Long

    @Update
    suspend fun updateCrate(crate: CrateEntity)

    @Delete
    suspend fun deleteCrate(crate: CrateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrateItems(items: List<CrateItemEntity>)

    @Query("DELETE FROM crate_items WHERE crateId = :crateId")
    suspend fun deleteItemsByCrateId(crateId: Long)

    @Query("UPDATE crates SET isVerifiedInCurrentRound = 0")
    suspend fun resetCratesVerificationRound()

    @Query("UPDATE crates SET isVerifiedInCurrentRound = :verified, lastVerifiedAtMillis = :timestamp, updatedAtMillis = :timestamp WHERE id = :crateId")
    suspend fun setCrateVerified(crateId: Long, verified: Boolean, timestamp: Long)

    @Query("DELETE FROM crates WHERE isVerifiedInCurrentRound = 0")
    suspend fun deleteAllUnverifiedCrates(): Int

    @Transaction
    suspend fun saveCrateWithItems(
        crate: CrateEntity,
        items: List<CrateItemEntity>
    ): Long {
        val now = System.currentTimeMillis()
        val crateId = if (crate.id == 0L) {
            insertCrate(
                crate.copy(
                    isVerifiedInCurrentRound = true,
                    lastVerifiedAtMillis = now,
                    updatedAtMillis = now
                )
            )
        } else {
            updateCrate(crate.copy(updatedAtMillis = now))
            crate.id
        }
        deleteItemsByCrateId(crateId)
        val normalizedItems = items
            .filter { it.itemName.isNotBlank() && it.quantity > 0 }
            .map { it.copy(id = 0L, crateId = crateId) }
        if (normalizedItems.isNotEmpty()) {
            insertCrateItems(normalizedItems)
        }
        return crateId
    }

    // --- Atomic Stock Update (Inbound & Count Adjustment) ---
    @Transaction
    suspend fun applyStockChange(
        productId: Long,
        type: MovementType,
        inputAmount: Int
    ): Result<ProductEntity> {
        val product = getProductById(productId)
            ?: return Result.failure(IllegalArgumentException("未找到对应商品"))

        val before = product.quantity
        val after = when (type) {
            MovementType.INBOUND -> {
                if (inputAmount <= 0) {
                    return Result.failure(IllegalArgumentException("入库数量必须大于 0"))
                }
                before + inputAmount
            }
            MovementType.ADJUST -> {
                if (inputAmount < 0) {
                    return Result.failure(IllegalArgumentException("库存数量不能为负数"))
                }
                inputAmount
            }
        }

        val now = System.currentTimeMillis()
        val updated = product.copy(
            quantity = after,
            isVerifiedInCurrentRound = true,
            lastVerifiedAtMillis = now,
            updatedAtMillis = now
        )
        updateProduct(updated)
        return Result.success(updated)
    }
}
