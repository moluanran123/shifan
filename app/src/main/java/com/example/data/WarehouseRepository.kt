package com.example.data

import kotlinx.coroutines.flow.Flow

class WarehouseRepository(private val dao: WarehouseDao) {
    val products: Flow<List<ProductEntity>> = dao.observeAllProducts()
    val suppliers: Flow<List<SupplierEntity>> = dao.observeAllSuppliers()
    val warehouses: Flow<List<WarehouseEntity>> = dao.observeAllWarehouses()
    val crates: Flow<List<CrateWithItems>> = dao.observeAllCratesWithItems()

    suspend fun ensureDefaultWarehousesAndPositions(): Long {
        var list = dao.getAllWarehousesList()
        val now = System.currentTimeMillis()
        if (list.isEmpty()) {
            dao.insertWarehouse(
                WarehouseEntity(
                    id = 1L,
                    name = "1号仓库",
                    cols = 6,
                    rows = 5,
                    maxLayers = 4,
                    sortOrder = 0,
                    updatedAtMillis = now
                )
            )
            dao.insertWarehouse(
                WarehouseEntity(
                    id = 2L,
                    name = "2号仓库",
                    cols = 5,
                    rows = 4,
                    maxLayers = 4,
                    sortOrder = 1,
                    updatedAtMillis = now
                )
            )
            list = dao.getAllWarehousesList()
        }
        ensureAllCratesHave3DPositions(list)
        return list.firstOrNull()?.id ?: 1L
    }

    suspend fun saveWarehouseLayout(
        warehouseId: Long?,
        name: String,
        cols: Int,
        rows: Int,
        maxLayers: Int
    ): WarehouseEntity {
        val now = System.currentTimeMillis()
        val safeCols = cols.coerceIn(1, 30)
        val safeRows = rows.coerceIn(1, 30)
        val safeLayers = maxLayers.coerceIn(1, 10)
        val cleanName = name.trim().ifBlank { "新仓库" }

        val saved = if (warehouseId == null || warehouseId == 0L) {
            val existing = dao.getAllWarehousesList()
            val entity = WarehouseEntity(
                name = cleanName,
                cols = safeCols,
                rows = safeRows,
                maxLayers = safeLayers,
                sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1,
                updatedAtMillis = now
            )
            val newId = dao.insertWarehouse(entity)
            entity.copy(id = newId)
        } else {
            val existing = dao.getWarehouseById(warehouseId)
            val entity = (existing ?: WarehouseEntity(id = warehouseId, name = cleanName)).copy(
                name = cleanName,
                cols = safeCols,
                rows = safeRows,
                maxLayers = safeLayers,
                updatedAtMillis = now
            )
            if (existing == null) {
                dao.insertWarehouse(entity)
            } else {
                dao.updateWarehouse(entity)
            }
            // Re-fit any crates in this warehouse that now sit outside the reduced bounds
            relocateOutOfBoundsCrates(entity)
            entity
        }
        return saved
    }

    suspend fun deleteWarehouse(warehouseId: Long): Result<String> {
        val all = dao.getAllWarehousesList()
        if (all.size <= 1) {
            return Result.failure(IllegalStateException("至少需要保留一个仓库"))
        }
        val target = all.firstOrNull { it.id == warehouseId }
            ?: return Result.failure(IllegalArgumentException("未找到该仓库"))
        val fallback = all.first { it.id != warehouseId }
        val cratesToMove = dao.getCratesByWarehouse(warehouseId)
        for (crate in cratesToMove) {
            moveCrateToWarehouse(crate.id, fallback.id)
        }
        dao.deleteWarehouse(target)
        return Result.success(
            if (cratesToMove.isEmpty()) "已删除「${target.name}」"
            else "已删除「${target.name}」，原有 ${cratesToMove.size} 个箱子已自动移至「${fallback.name}」"
        )
    }

    suspend fun moveCrateToWarehouse(crateId: Long, targetWarehouseId: Long) {
        val targetWarehouse = dao.getWarehouseById(targetWarehouseId) ?: return
        val slot = findNextFree3DSlot(warehouse = targetWarehouse, excludeCrateId = crateId)
        dao.updateCrateWarehouseAndPosition(
            crateId = crateId,
            warehouseId = targetWarehouse.id,
            posX = slot.first,
            posY = slot.second,
            posZ = slot.third,
            timestamp = System.currentTimeMillis()
        )
    }

    suspend fun findById(id: Long): ProductEntity? =
        dao.getProductById(id)

    suspend fun findByBarcode(barcode: String): ProductEntity? =
        dao.getProductByBarcode(barcode.trim())

    suspend fun findBySku(sku: String): ProductEntity? =
        dao.getProductBySku(sku.trim())

    suspend fun findCrateByCode(code: String): CrateWithItems? {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return null
        return dao.getCrateWithItemsByCode(trimmed)
            ?: dao.getCrateWithItemsByCode(trimmed.uppercase())
            ?: if (trimmed.all(Char::isDigit)) dao.getCrateWithItemsByCode("${trimmed}号箱") else null
    }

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
        val allWarehouses = dao.getAllWarehousesList()
        val resolvedWarehouse = allWarehouses.firstOrNull { it.id == crate.warehouseId }
            ?: allWarehouses.firstOrNull()
            ?: WarehouseEntity(id = 1L, name = "1号仓库", cols = 6, rows = 5, maxLayers = 4)

        val positioned = if (crate.hasAssigned3DPosition &&
            crate.posX < resolvedWarehouse.cols &&
            crate.posY < resolvedWarehouse.rows &&
            crate.posZ < resolvedWarehouse.maxLayers
        ) {
            crate.copy(warehouseId = resolvedWarehouse.id)
        } else {
            val (nx, ny, nz) = findNextFree3DSlot(warehouse = resolvedWarehouse, excludeCrateId = crate.id)
            crate.copy(warehouseId = resolvedWarehouse.id, posX = nx, posY = ny, posZ = nz)
        }
        val savedId = dao.saveCrateWithItems(positioned, items)
        return dao.getCrateWithItemsById(savedId) ?: CrateWithItems(positioned.copy(id = savedId), items)
    }

    private suspend fun ensureAllCratesHave3DPositions(warehouses: List<WarehouseEntity>) {
        val allCrates = dao.getAllCratesList()
        val defaultWarehouse = warehouses.firstOrNull() ?: return
        val warehouseMap = warehouses.associateBy { it.id }

        val occupiedByWarehouse = mutableMapOf<Long, MutableSet<Triple<Int, Int, Int>>>()
        for (c in allCrates) {
            val wh = warehouseMap[c.warehouseId] ?: defaultWarehouse
            if (c.hasAssigned3DPosition && c.warehouseId == wh.id) {
                occupiedByWarehouse.getOrPut(wh.id) { mutableSetOf() }
                    .add(Triple(c.posX, c.posY, c.posZ))
            }
        }

        val now = System.currentTimeMillis()
        for (c in allCrates) {
            val wh = warehouseMap[c.warehouseId] ?: defaultWarehouse
            val needsRepair = !c.hasAssigned3DPosition || c.warehouseId != wh.id
            if (needsRepair) {
                val occupied = occupiedByWarehouse.getOrPut(wh.id) { mutableSetOf() }
                val slot = nextFreeSlotFromOccupied(occupied, wh.cols, wh.rows, wh.maxLayers)
                occupied.add(slot)
                dao.updateCrateWarehouseAndPosition(c.id, wh.id, slot.first, slot.second, slot.third, now)
            }
        }
    }

    private suspend fun relocateOutOfBoundsCrates(warehouse: WarehouseEntity) {
        val crates = dao.getCratesByWarehouse(warehouse.id)
        val inBounds = crates.filter {
            it.posX in 0 until warehouse.cols &&
                it.posY in 0 until warehouse.rows &&
                it.posZ in 0 until warehouse.maxLayers
        }
        val outOfBounds = crates.filterNot { it in inBounds }
        if (outOfBounds.isEmpty()) return

        val occupied = inBounds.map { Triple(it.posX, it.posY, it.posZ) }.toMutableSet()
        val now = System.currentTimeMillis()
        for (crate in outOfBounds) {
            val slot = nextFreeSlotFromOccupied(occupied, warehouse.cols, warehouse.rows, warehouse.maxLayers)
            occupied.add(slot)
            dao.updateCratePosition(crate.id, slot.first, slot.second, slot.third, now)
        }
    }

    suspend fun updateCratePosition(crateId: Long, posX: Int, posY: Int, posZ: Int) {
        dao.updateCratePosition(
            crateId = crateId,
            posX = posX.coerceAtLeast(0),
            posY = posY.coerceAtLeast(0),
            posZ = posZ.coerceAtLeast(0),
            timestamp = System.currentTimeMillis()
        )
    }

    suspend fun swapCratePositions(first: CrateEntity, second: CrateEntity) {
        val now = System.currentTimeMillis()
        dao.swapCratePositions(
            firstId = first.id,
            firstNewX = second.posX.coerceAtLeast(0),
            firstNewY = second.posY.coerceAtLeast(0),
            firstNewZ = second.posZ.coerceAtLeast(0),
            secondId = second.id,
            secondNewX = first.posX.coerceAtLeast(0),
            secondNewY = first.posY.coerceAtLeast(0),
            secondNewZ = first.posZ.coerceAtLeast(0),
            timestamp = now
        )
    }

    private suspend fun findNextFree3DSlot(
        warehouse: WarehouseEntity,
        excludeCrateId: Long = 0L
    ): Triple<Int, Int, Int> {
        val occupied = dao.getCratesByWarehouse(warehouse.id)
            .filter { it.id != excludeCrateId && it.hasAssigned3DPosition }
            .map { Triple(it.posX, it.posY, it.posZ) }
            .toSet()
        return nextFreeSlotFromOccupied(occupied, warehouse.cols, warehouse.rows, warehouse.maxLayers)
    }

    private fun nextFreeSlotFromOccupied(
        occupied: Set<Triple<Int, Int, Int>>,
        cols: Int,
        rows: Int,
        maxLayers: Int
    ): Triple<Int, Int, Int> {
        for (z in 0 until maxLayers) {
            for (y in 0 until rows) {
                for (x in 0 until cols) {
                    val candidate = Triple(x, y, z)
                    if (candidate !in occupied) return candidate
                }
            }
        }
        return Triple(0, 0, maxLayers)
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

        ensureDefaultWarehousesAndPositions()

        // Seed 6 example crates across 1号仓库 (1~4号箱) & 2号仓库 (5~6号箱) showing stacking & occlusion
        val demoCrates = listOf(
            Triple(
                CrateEntity(
                    code = "1号箱",
                    title = "1号箱",
                    zoneCode = WarehouseZone.ZONE_B.name,
                    binLocation = "",
                    isVerifiedInCurrentRound = true,
                    lastVerifiedAtMillis = now - 5 * 60 * 1000L,
                    warehouseId = 1L,
                    posX = 0, posY = 0, posZ = 0
                ),
                listOf(
                    CrateItemEntity(crateId = 0, itemName = "原味海盐苏打饼干", quantity = 6, unit = "盒"),
                    CrateItemEntity(crateId = 0, itemName = "无糖乌龙茶饮料", quantity = 12, unit = "瓶"),
                    CrateItemEntity(crateId = 0, itemName = "天然饮用矿泉水", quantity = 0, unit = "")
                ),
                "1号箱"
            ),
            Triple(
                CrateEntity(
                    code = "2号箱",
                    title = "2号箱",
                    zoneCode = WarehouseZone.ZONE_B.name,
                    binLocation = "",
                    isVerifiedInCurrentRound = true,
                    lastVerifiedAtMillis = now - 4 * 60 * 1000L,
                    warehouseId = 1L,
                    posX = 0, posY = 0, posZ = 1
                ),
                listOf(
                    CrateItemEntity(crateId = 0, itemName = "三层原生木浆抽纸", quantity = 8, unit = "包"),
                    CrateItemEntity(crateId = 0, itemName = "压榨一级花生调和油", quantity = 0, unit = "")
                ),
                "2号箱"
            ),
            Triple(
                CrateEntity(
                    code = "3号箱",
                    title = "3号箱",
                    zoneCode = WarehouseZone.ZONE_B.name,
                    binLocation = "",
                    isVerifiedInCurrentRound = true,
                    lastVerifiedAtMillis = now - 3 * 60 * 1000L,
                    warehouseId = 1L,
                    posX = 1, posY = 0, posZ = 0
                ),
                listOf(
                    CrateItemEntity(crateId = 0, itemName = "东北五常长粒香大米", quantity = 4, unit = "袋")
                ),
                "3号箱"
            ),
            Triple(
                CrateEntity(
                    code = "4号箱",
                    title = "4号箱",
                    zoneCode = WarehouseZone.ZONE_B.name,
                    binLocation = "",
                    isVerifiedInCurrentRound = true,
                    lastVerifiedAtMillis = now - 2 * 60 * 1000L,
                    warehouseId = 1L,
                    posX = 0, posY = 1, posZ = 0
                ),
                listOf(
                    CrateItemEntity(crateId = 0, itemName = "纯牛奶利乐砖整箱", quantity = 3, unit = "箱"),
                    CrateItemEntity(crateId = 0, itemName = "低温风味酸奶8连杯", quantity = 0, unit = "")
                ),
                "4号箱"
            ),
            Triple(
                CrateEntity(
                    code = "5号箱",
                    title = "5号箱",
                    zoneCode = WarehouseZone.ZONE_B.name,
                    binLocation = "",
                    isVerifiedInCurrentRound = false,
                    warehouseId = 2L,
                    posX = 0, posY = 0, posZ = 0
                ),
                listOf(
                    CrateItemEntity(crateId = 0, itemName = "洗衣液家庭装", quantity = 0, unit = ""),
                    CrateItemEntity(crateId = 0, itemName = "洗洁精", quantity = 6, unit = "瓶")
                ),
                "5号箱"
            ),
            Triple(
                CrateEntity(
                    code = "6号箱",
                    title = "6号箱",
                    zoneCode = WarehouseZone.ZONE_B.name,
                    binLocation = "",
                    isVerifiedInCurrentRound = true,
                    lastVerifiedAtMillis = now - 60 * 1000L,
                    warehouseId = 2L,
                    posX = 0, posY = 0, posZ = 1
                ),
                listOf(
                    CrateItemEntity(crateId = 0, itemName = "薯片大礼包", quantity = 10, unit = "袋")
                ),
                "6号箱"
            )
        )

        demoCrates.forEach { (crate, items, code) ->
            if (dao.getCrateWithItemsByCode(code) == null) {
                dao.saveCrateWithItems(crate, items)
                insertedCount++
            }
        }
        return insertedCount
    }
}
