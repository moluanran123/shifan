package com.example.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class WarehouseZone(
    val title: String,
    val shortTitle: String,
    val environment: String,
    val capacityUnits: Int
) {
    ZONE_A("A区·生鲜冷链", "A区", "0°C~4°C 冷藏", 1200),
    ZONE_B("B区·粮油副食", "B区", "常温干燥", 2000),
    ZONE_C("C区·酒水饮料", "C区", "阴凉通风", 2500),
    ZONE_D("D区·休闲零食", "D区", "常温防潮", 1800),
    ZONE_E("E区·日化百货", "E区", "常温重货", 1500);

    companion object {
        fun fromCode(code: String): WarehouseZone =
            entries.firstOrNull { it.name == code } ?: ZONE_B
    }
}

enum class MovementType(val label: String) {
    INBOUND("入库"),
    ADJUST("改数量");

    companion object {
        fun fromCode(code: String): MovementType =
            entries.firstOrNull { it.name == code } ?: INBOUND
    }
}

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sku: String,
    val barcode: String,
    val name: String,
    val spec: String,
    val category: String,
    val zoneCode: String,
    val binLocation: String,
    val quantity: Int,
    val minStock: Int = 0,
    val unit: String,
    val costPrice: Double = 0.0,
    val retailPrice: Double = 0.0,
    val supplierName: String,
    val expiryDateMillis: Long? = null,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val isVerifiedInCurrentRound: Boolean = false,
    val lastVerifiedAtMillis: Long? = null
) {
    val zone: WarehouseZone
        get() = WarehouseZone.fromCode(zoneCode)
}

@Entity(tableName = "stock_movements")
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val productName: String,
    val productSku: String,
    val unit: String,
    val type: String,
    val delta: Int,
    val beforeQuantity: Int,
    val afterQuantity: Int,
    val reason: String,
    val operatorName: String,
    val note: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val contactPerson: String,
    val phone: String,
    val category: String,
    val leadTimeDays: Int,
    val note: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "warehouses")
data class WarehouseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val cols: Int = 6,
    val rows: Int = 5,
    val maxLayers: Int = 4,
    val sortOrder: Int = 0,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "crates",
    indices = [Index(value = ["code"], unique = true)]
)
data class CrateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    val title: String,
    val zoneCode: String,
    val binLocation: String,
    val note: String = "",
    val isVerifiedInCurrentRound: Boolean = true,
    val lastVerifiedAtMillis: Long? = null,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val posX: Int = -1,
    val posY: Int = -1,
    val posZ: Int = -1,
    val warehouseId: Long = 1L
) {
    val zone: WarehouseZone
        get() = WarehouseZone.fromCode(zoneCode)

    val hasAssigned3DPosition: Boolean
        get() = posX >= 0 && posY >= 0 && posZ >= 0
}

@Entity(
    tableName = "crate_items",
    foreignKeys = [
        ForeignKey(
            entity = CrateEntity::class,
            parentColumns = ["id"],
            childColumns = ["crateId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["crateId"])]
)
data class CrateItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val crateId: Long,
    val productId: Long? = null,
    val itemName: String,
    val spec: String = "",
    val quantity: Int = 1,
    val unit: String = "件"
)

data class CrateWithItems(
    @Embedded val crate: CrateEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "crateId"
    )
    val items: List<CrateItemEntity>
) {
    val totalUnits: Int
        get() = items.sumOf { it.quantity }
}
