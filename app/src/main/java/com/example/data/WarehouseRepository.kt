package com.example.data

import kotlinx.coroutines.flow.Flow

class WarehouseRepository(private val dao: WarehouseDao) {
    val products: Flow<List<ProductEntity>> = dao.observeAllProducts()
    val suppliers: Flow<List<SupplierEntity>> = dao.observeAllSuppliers()
    val crates: Flow<List<CrateWithItems>> = dao.observeAllCratesWithItems()

    suspend fun findById(id: Long): ProductEntity? =
        dao.getProductById(id)

    suspend fun findByBarcode(barcode: String): ProductEntity? =
        dao.getProductByBarcode(barcode.trim())

    suspend fun findBySku(sku: String): ProductEntity? =
        dao.getProductBySku(sku.trim())

    suspend fun findCrateByCode(code: String): CrateWithItems? =
        dao.getCrateWithItemsByCode(code.trim().uppercase())

    suspend fun findCrateById(id: Long): CrateWithItems? =
        dao.getCrateWithItemsById(id)

    suspend fun saveProduct(product: ProductEntity): Long {
        val now = System.currentTimeMillis()
        return if (product.id == 0L) {
            dao.insertProduct(
                product.copy(
                    isVerifiedInCurrentRound = true,
                    lastVerifiedAtMillis = now,
                    updatedAtMillis = now
                )
            )
        } else {
            dao.updateProduct(product.copy(updatedAtMillis = now))
            product.id
        }
    }

    suspend fun deleteProduct(product: ProductEntity) {
        dao.deleteProduct(product)
    }

    suspend fun resetVerificationRound() {
        dao.resetVerificationRound()
        dao.resetCratesVerificationRound()
    }

    suspend fun markProductVerified(productId: Long, verified: Boolean = true): ProductEntity? {
        val now = System.currentTimeMillis()
        dao.setProductVerified(productId, verified, now)
        return dao.getProductById(productId)
    }

    suspend fun deleteAllUnverifiedProducts(): Int {
        return dao.deleteAllUnverifiedProducts()
    }

    suspend fun saveCrate(crate: CrateEntity, items: List<CrateItemEntity>): CrateWithItems {
        val savedId = dao.saveCrateWithItems(crate, items)
        return dao.getCrateWithItemsById(savedId) ?: CrateWithItems(crate.copy(id = savedId), items)
    }

    suspend fun deleteCrate(crate: CrateEntity) {
        dao.deleteCrate(crate)
    }

    suspend fun markCrateVerified(crateId: Long, verified: Boolean = true): CrateWithItems? {
        val now = System.currentTimeMillis()
        dao.setCrateVerified(crateId, verified, now)
        return dao.getCrateWithItemsById(crateId)
    }

    suspend fun deleteAllUnverifiedCrates(): Int {
        return dao.deleteAllUnverifiedCrates()
    }

    suspend fun applyStockChange(
        productId: Long,
        type: MovementType,
        inputAmount: Int
    ): Result<ProductEntity> = dao.applyStockChange(
        productId = productId,
        type = type,
        inputAmount = inputAmount
    )

    suspend fun saveSupplier(supplier: SupplierEntity): Long {
        return if (supplier.id == 0L) {
            dao.insertSupplier(supplier)
        } else {
            dao.updateSupplier(supplier)
            supplier.id
        }
    }

    suspend fun deleteSupplier(supplier: SupplierEntity) {
        dao.deleteSupplier(supplier)
    }

    suspend fun seedDemoDataIfRequested(): Int {
        val now = System.currentTimeMillis()

        val demoSuppliers = listOf(
            SupplierEntity(
                name = "华东鲜配供应链",
                contactPerson = "陈志强",
                phone = "138-0218-6642",
                category = "生鲜乳品",
                leadTimeDays = 1,
                note = "每日凌晨 5:00 冷链直送，支持临时补单"
            ),
            SupplierEntity(
                name = "丰年粮油商贸",
                contactPerson = "王秀兰",
                phone = "139-5102-8831",
                category = "粮油副食",
                leadTimeDays = 2,
                note = "整托盘满 20 箱免运费"
            ),
            SupplierEntity(
                name = "畅饮饮料总代",
                contactPerson = "林浩然",
                phone = "136-7745-1908",
                category = "酒水饮料",
                leadTimeDays = 2,
                note = "夏季旺季需提前 48 小时报货"
            ),
            SupplierEntity(
                name = "洁雅日化直供中心",
                contactPerson = "周明月",
                phone = "137-8820-4510",
                category = "日化百货",
                leadTimeDays = 3,
                note = "送货前提前电话确认卸货口"
            )
        )
        demoSuppliers.forEach { dao.insertSupplier(it) }

        val demoProducts = listOf(
            ProductEntity(
                sku = "SKU-1001",
                barcode = "6923644271015",
                name = "纯牛奶利乐砖整箱",
                spec = "250ml×16盒/箱",
                category = "生鲜乳品",
                zoneCode = WarehouseZone.ZONE_A.name,
                binLocation = "A01-01",
                quantity = 64,
                unit = "箱",
                supplierName = "华东鲜配供应链",
                updatedAtMillis = now - 30 * 60 * 1000L,
                isVerifiedInCurrentRound = true,
                lastVerifiedAtMillis = now - 15 * 60 * 1000L
            ),
            ProductEntity(
                sku = "SKU-1002",
                barcode = "6901285991219",
                name = "低温风味酸奶8连杯",
                spec = "100g×8杯/提",
                category = "生鲜乳品",
                zoneCode = WarehouseZone.ZONE_A.name,
                binLocation = "A02-03",
                quantity = 12,
                unit = "提",
                supplierName = "华东鲜配供应链",
                updatedAtMillis = now - 55 * 60 * 1000L,
                isVerifiedInCurrentRound = false
            ),
            ProductEntity(
                sku = "SKU-2001",
                barcode = "6902083881115",
                name = "东北五常长粒香大米",
                spec = "10kg/袋",
                category = "粮油副食",
                zoneCode = WarehouseZone.ZONE_B.name,
                binLocation = "B01-02",
                quantity = 85,
                unit = "袋",
                supplierName = "丰年粮油商贸",
                updatedAtMillis = now - 2 * 3600 * 1000L,
                isVerifiedInCurrentRound = true,
                lastVerifiedAtMillis = now - 10 * 60 * 1000L
            ),
            ProductEntity(
                sku = "SKU-2002",
                barcode = "6920152410023",
                name = "压榨一级花生调和油",
                spec = "5L×4桶/箱",
                category = "粮油副食",
                zoneCode = WarehouseZone.ZONE_B.name,
                binLocation = "B03-01",
                quantity = 14,
                unit = "箱",
                supplierName = "丰年粮油商贸",
                updatedAtMillis = now - 4 * 3600 * 1000L,
                isVerifiedInCurrentRound = false
            ),
            ProductEntity(
                sku = "SKU-3001",
                barcode = "6921168509256",
                name = "天然饮用矿泉水整箱",
                spec = "550ml×24瓶/箱",
                category = "酒水饮料",
                zoneCode = WarehouseZone.ZONE_C.name,
                binLocation = "C01-01",
                quantity = 190,
                unit = "箱",
                supplierName = "畅饮饮料总代",
                updatedAtMillis = now - 3 * 3600 * 1000L,
                isVerifiedInCurrentRound = true,
                lastVerifiedAtMillis = now - 8 * 60 * 1000L
            ),
            ProductEntity(
                sku = "SKU-3002",
                barcode = "6901939621257",
                name = "无糖乌龙茶饮料",
                spec = "500ml×15瓶/箱",
                category = "酒水饮料",
                zoneCode = WarehouseZone.ZONE_C.name,
                binLocation = "C02-04",
                quantity = 18,
                unit = "箱",
                supplierName = "畅饮饮料总代",
                updatedAtMillis = now - 5 * 3600 * 1000L,
                isVerifiedInCurrentRound = false
            ),
            ProductEntity(
                sku = "SKU-4001",
                barcode = "6924743912046",
                name = "原味海盐苏打饼干",
                spec = "400g×12盒/箱",
                category = "休闲零食",
                zoneCode = WarehouseZone.ZONE_D.name,
                binLocation = "D01-05",
                quantity = 42,
                unit = "箱",
                supplierName = "丰年粮油商贸",
                updatedAtMillis = now - 6 * 3600 * 1000L,
                isVerifiedInCurrentRound = true,
                lastVerifiedAtMillis = now - 5 * 60 * 1000L
            ),
            ProductEntity(
                sku = "SKU-5001",
                barcode = "6903148251018",
                name = "三层原生木浆抽纸",
                spec = "100抽×24包/箱",
                category = "日化百货",
                zoneCode = WarehouseZone.ZONE_E.name,
                binLocation = "E02-01",
                quantity = 56,
                unit = "箱",
                supplierName = "洁雅日化直供中心",
                updatedAtMillis = now - 8 * 3600 * 1000L,
                isVerifiedInCurrentRound = true,
                lastVerifiedAtMillis = now - 3 * 60 * 1000L
            )
        )

        var insertedCount = 0
        demoProducts.forEach { prod ->
            val existing = dao.getProductByBarcode(prod.barcode)
            if (existing == null) {
                dao.insertProduct(prod)
                insertedCount++
            }
        }

        // Seed 2 example multi-item dynamic crates if not already present
        if (dao.getCrateWithItemsByCode("BOX-001") == null) {
            dao.saveCrateWithItems(
                crate = CrateEntity(
                    code = "BOX-001",
                    title = "1号零食饮料混装周转箱",
                    zoneCode = WarehouseZone.ZONE_D.name,
                    binLocation = "D01-01",
                    note = "动态活码：换货直接扫码编辑，无需重打贴纸",
                    isVerifiedInCurrentRound = true,
                    lastVerifiedAtMillis = now - 5 * 60 * 1000L
                ),
                items = listOf(
                    CrateItemEntity(crateId = 0, itemName = "原味海盐苏打饼干", spec = "400g/盒", quantity = 6, unit = "盒"),
                    CrateItemEntity(crateId = 0, itemName = "无糖乌龙茶饮料", spec = "500ml/瓶", quantity = 12, unit = "瓶"),
                    CrateItemEntity(crateId = 0, itemName = "天然饮用矿泉水", spec = "550ml/瓶", quantity = 10, unit = "瓶")
                )
            )
        }
        if (dao.getCrateWithItemsByCode("BOX-002") == null) {
            dao.saveCrateWithItems(
                crate = CrateEntity(
                    code = "BOX-002",
                    title = "2号日化粮油拼箱",
                    zoneCode = WarehouseZone.ZONE_E.name,
                    binLocation = "E01-03",
                    note = "下午班待核对周转箱",
                    isVerifiedInCurrentRound = false
                ),
                items = listOf(
                    CrateItemEntity(crateId = 0, itemName = "三层原生木浆抽纸", spec = "100抽/包", quantity = 8, unit = "包"),
                    CrateItemEntity(crateId = 0, itemName = "压榨一级花生调和油", spec = "5L/桶", quantity = 2, unit = "桶")
                )
            )
        }
        return insertedCount
    }
}
