package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BarcodeLookupInfo
import com.example.data.BarcodeLookupService
import com.example.data.CrateEntity
import com.example.data.CrateItemEntity
import com.example.data.CrateWithItems
import com.example.data.MovementType
import com.example.data.ProductEntity
import com.example.data.SupplierEntity
import com.example.data.WarehouseDatabase
import com.example.data.WarehouseRepository
import com.example.data.WarehouseZone
import com.example.util.QrCodeHelper
import com.example.util.ScannedCodeResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    DASHBOARD("总览"),
    INVENTORY("库存"),
    CRATES("货箱"),
    ZONES_SUPPLIERS("仓供")
}

enum class ScanMode(val label: String, val hint: String) {
    CHECK_IN("进仓巡检扫箱码", "逐箱扫单品码或混装箱码，自动标「已在仓」并支持随时编辑箱内货品"),
    REGISTER_INBOUND("扫码建档 / 入库", "扫描商品条形码录入新品，或给已有商品快速入库加数")
}

enum class InventoryFilter(val label: String) {
    ALL("全部商品"),
    VERIFIED("本次已在仓"),
    UNVERIFIED("未扫到/可能已出")
}

enum class InventorySort(val label: String) {
    UNVERIFIED_FIRST("未扫到优先"),
    BIN_CODE("货位排序"),
    STOCK_DESC("库存数量")
}

data class ZoneMetric(
    val zone: WarehouseZone,
    val skuCount: Int,
    val totalUnits: Int,
    val verifiedCount: Int
) {
    val unverifiedCount: Int
        get() = (skuCount - verifiedCount).coerceAtLeast(0)

    val utilization: Float
        get() = (totalUnits.toFloat() / zone.capacityUnits.toFloat()).coerceIn(0f, 1f)
}

data class DashboardStats(
    val totalSkuCount: Int = 0,
    val totalUnits: Int = 0,
    val verifiedSkuCount: Int = 0,
    val unverifiedSkuCount: Int = 0,
    val activeZoneCount: Int = 0,
    val zoneMetrics: List<ZoneMetric> = WarehouseZone.entries.map {
        ZoneMetric(it, 0, 0, 0)
    }
)

sealed interface ScanLookupOutcome {
    data class MatchedProduct(
        val product: ProductEntity,
        val fromWarehouseQr: Boolean,
        val scanMode: ScanMode
    ) : ScanLookupOutcome

    data class MatchedCrate(
        val crateWithItems: CrateWithItems
    ) : ScanLookupOutcome

    data class UnregisteredCrateCode(
        val crateCode: String
    ) : ScanLookupOutcome

    data class NewBarcode(
        val barcode: String,
        val suggestedSku: String,
        val isLookingUp: Boolean = false,
        val lookupInfo: BarcodeLookupInfo? = null,
        val lookupAttempted: Boolean = false
    ) : ScanLookupOutcome

    data class UnregisteredCrateQr(
        val qr: ScannedCodeResult.WarehouseQr,
        val suggestedSku: String
    ) : ScanLookupOutcome
}

data class ProductPrefill(
    val barcode: String = "",
    val sku: String = "",
    val name: String = "",
    val spec: String = "",
    val category: String = "",
    val zone: WarehouseZone? = null,
    val binLocation: String = "",
    val unit: String = "箱"
)

class WarehouseViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = WarehouseRepository(
        WarehouseDatabase.getInstance(application).warehouseDao()
    )

    val allProducts: StateFlow<List<ProductEntity>> = repository.products.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allSuppliers: StateFlow<List<SupplierEntity>> = repository.suppliers.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allCrates: StateFlow<List<CrateWithItems>> = repository.crates.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Navigation & UI state
    private val _selectedTab = MutableStateFlow(AppTab.DASHBOARD)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _isScannerOpen = MutableStateFlow(false)
    val isScannerOpen: StateFlow<Boolean> = _isScannerOpen.asStateFlow()

    private val _scanMode = MutableStateFlow(ScanMode.CHECK_IN)
    val scanMode: StateFlow<ScanMode> = _scanMode.asStateFlow()

    private val _scanOutcome = MutableStateFlow<ScanLookupOutcome?>(null)
    val scanOutcome: StateFlow<ScanLookupOutcome?> = _scanOutcome.asStateFlow()

    // Filters
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _inventoryFilter = MutableStateFlow(InventoryFilter.ALL)
    val inventoryFilter: StateFlow<InventoryFilter> = _inventoryFilter.asStateFlow()

    private val _selectedZoneFilter = MutableStateFlow<WarehouseZone?>(null)
    val selectedZoneFilter: StateFlow<WarehouseZone?> = _selectedZoneFilter.asStateFlow()

    private val _inventorySort = MutableStateFlow(InventorySort.UNVERIFIED_FIRST)
    val inventorySort: StateFlow<InventorySort> = _inventorySort.asStateFlow()

    // Active Sheets / Modals
    private val _editingProduct = MutableStateFlow<ProductEntity?>(null)
    val editingProduct: StateFlow<ProductEntity?> = _editingProduct.asStateFlow()

    private val _addProductPrefill = MutableStateFlow<ProductPrefill?>(null)
    val addProductPrefill: StateFlow<ProductPrefill?> = _addProductPrefill.asStateFlow()

    private val _detailProductId = MutableStateFlow<Long?>(null)
    val detailProduct: StateFlow<ProductEntity?> = combine(allProducts, _detailProductId) { list, id ->
        if (id == null) null else list.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _qrLabelProduct = MutableStateFlow<ProductEntity?>(null)
    val qrLabelProduct: StateFlow<ProductEntity?> = _qrLabelProduct.asStateFlow()

    private val _editingCrate = MutableStateFlow<CrateWithItems?>(null)
    val editingCrate: StateFlow<CrateWithItems?> = _editingCrate.asStateFlow()

    private val _addCratePrefillCode = MutableStateFlow<String?>(null)
    val addCratePrefillCode: StateFlow<String?> = _addCratePrefillCode.asStateFlow()

    private val _qrLabelCrate = MutableStateFlow<CrateWithItems?>(null)
    val qrLabelCrate: StateFlow<CrateWithItems?> = _qrLabelCrate.asStateFlow()

    private val _isA4PrintSheetOpen = MutableStateFlow(false)
    val isA4PrintSheetOpen: StateFlow<Boolean> = _isA4PrintSheetOpen.asStateFlow()

    private val _a4PrintPreselectedProduct = MutableStateFlow<ProductEntity?>(null)
    val a4PrintPreselectedProduct: StateFlow<ProductEntity?> = _a4PrintPreselectedProduct.asStateFlow()

    private val _a4PrintPreselectedCrate = MutableStateFlow<CrateWithItems?>(null)
    val a4PrintPreselectedCrate: StateFlow<CrateWithItems?> = _a4PrintPreselectedCrate.asStateFlow()

    private val _a4PrintStartWithCrates = MutableStateFlow(false)
    val a4PrintStartWithCrates: StateFlow<Boolean> = _a4PrintStartWithCrates.asStateFlow()

    private val _stockActionRequest = MutableStateFlow<Pair<MovementType, ProductEntity?>?>(null)
    val stockActionRequest: StateFlow<Pair<MovementType, ProductEntity?>?> = _stockActionRequest.asStateFlow()

    private val _editingSupplier = MutableStateFlow<SupplierEntity?>(null)
    val editingSupplier: StateFlow<SupplierEntity?> = _editingSupplier.asStateFlow()

    private val _isAddSupplierOpen = MutableStateFlow(false)
    val isAddSupplierOpen: StateFlow<Boolean> = _isAddSupplierOpen.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    val filteredProducts: StateFlow<List<ProductEntity>> = combine(
        allProducts,
        _searchQuery,
        _inventoryFilter,
        _selectedZoneFilter,
        _inventorySort
    ) { products, query, filter, zone, sort ->
        val q = query.trim().lowercase()
        products.asSequence()
            .filter { p ->
                if (q.isEmpty()) true else {
                    p.name.lowercase().contains(q) ||
                        p.sku.lowercase().contains(q) ||
                        p.barcode.lowercase().contains(q) ||
                        p.binLocation.lowercase().contains(q) ||
                        p.category.lowercase().contains(q) ||
                        p.supplierName.lowercase().contains(q)
                }
            }
            .filter { p ->
                when (filter) {
                    InventoryFilter.ALL -> true
                    InventoryFilter.VERIFIED -> p.isVerifiedInCurrentRound
                    InventoryFilter.UNVERIFIED -> !p.isVerifiedInCurrentRound
                }
            }
            .filter { p ->
                zone == null || p.zone == zone
            }
            .let { seq ->
                when (sort) {
                    InventorySort.UNVERIFIED_FIRST -> seq.sortedWith(
                        compareBy<ProductEntity> { it.isVerifiedInCurrentRound }
                            .thenBy { it.binLocation }
                    )
                    InventorySort.BIN_CODE -> seq.sortedBy { it.binLocation }
                    InventorySort.STOCK_DESC -> seq.sortedByDescending { it.quantity }
                }
            }
            .toList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dashboardStats: StateFlow<DashboardStats> = allProducts.map { products ->
        val zoneMetrics = WarehouseZone.entries.map { zone ->
            val zoneItems = products.filter { it.zone == zone }
            ZoneMetric(
                zone = zone,
                skuCount = zoneItems.size,
                totalUnits = zoneItems.sumOf { it.quantity },
                verifiedCount = zoneItems.count { it.isVerifiedInCurrentRound }
            )
        }
        val verifiedCount = products.count { it.isVerifiedInCurrentRound }
        DashboardStats(
            totalSkuCount = products.size,
            totalUnits = products.sumOf { it.quantity },
            verifiedSkuCount = verifiedCount,
            unverifiedSkuCount = (products.size - verifiedCount).coerceAtLeast(0),
            activeZoneCount = zoneMetrics.count { it.skuCount > 0 },
            zoneMetrics = zoneMetrics
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardStats())

    // --- Navigation ---
    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun jumpToInventory(
        filter: InventoryFilter = InventoryFilter.ALL,
        zone: WarehouseZone? = null
    ) {
        _inventoryFilter.value = filter
        _selectedZoneFilter.value = zone
        _selectedTab.value = AppTab.INVENTORY
    }

    // --- Filters ---
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateInventoryFilter(filter: InventoryFilter) {
        _inventoryFilter.value = filter
    }

    fun updateZoneFilter(zone: WarehouseZone?) {
        _selectedZoneFilter.value = zone
    }

    fun updateInventorySort(sort: InventorySort) {
        _inventorySort.value = sort
    }

    // --- Shift QR Check-in Round Actions ---
    fun startNewVerificationRoundAndScan() {
        viewModelScope.launch {
            repository.resetVerificationRound()
            emitMessage("已开启新一轮进仓盘点，请依次扫描货箱二维码")
            openScanner(ScanMode.CHECK_IN)
        }
    }

    fun toggleProductVerified(product: ProductEntity) {
        viewModelScope.launch {
            val next = !product.isVerifiedInCurrentRound
            repository.markProductVerified(product.id, next)
            emitMessage(
                if (next) "「${product.name}」已标记为本次在仓"
                else "「${product.name}」已改为未扫到状态"
            )
        }
    }

    fun clearAllUnverifiedProducts() {
        viewModelScope.launch {
            val removed = repository.deleteAllUnverifiedProducts()
            if (removed > 0) {
                emitMessage("已移出 $removed 款本轮未扫到（已出库）的商品")
            } else {
                emitMessage("当前没有未扫到的商品")
            }
        }
    }

    // --- Scanner Actions ---
    fun openScanner(mode: ScanMode = ScanMode.CHECK_IN) {
        _scanMode.value = mode
        _scanOutcome.value = null
        _isScannerOpen.value = true
    }

    fun closeScanner() {
        _isScannerOpen.value = false
        _scanOutcome.value = null
    }

    fun setScanMode(mode: ScanMode) {
        _scanMode.value = mode
    }

    fun clearScanOutcome() {
        _scanOutcome.value = null
    }

    fun handleScannedCode(rawCode: String) {
        val trimmed = rawCode.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val parsed = QrCodeHelper.parseScannedCode(trimmed)
            val currentMode = _scanMode.value
            when (parsed) {
                is ScannedCodeResult.DynamicCrateQr -> {
                    val foundCrate = repository.findCrateByCode(parsed.crateCode)
                    if (foundCrate != null) {
                        val verified = repository.markCrateVerified(foundCrate.crate.id, true) ?: foundCrate
                        _scanOutcome.value = ScanLookupOutcome.MatchedCrate(verified)
                    } else {
                        _scanOutcome.value = ScanLookupOutcome.UnregisteredCrateCode(parsed.crateCode)
                    }
                }
                is ScannedCodeResult.WarehouseQr -> {
                    val found = (parsed.productId?.let { repository.findById(it) })
                        ?: (if (parsed.sku.isNotBlank()) repository.findBySku(parsed.sku) else null)
                        ?: (if (parsed.barcode.isNotBlank()) repository.findByBarcode(parsed.barcode) else null)
                    if (found != null) {
                        val verified = repository.markProductVerified(found.id, true) ?: found.copy(isVerifiedInCurrentRound = true)
                        _scanOutcome.value = ScanLookupOutcome.MatchedProduct(
                            product = verified,
                            fromWarehouseQr = true,
                            scanMode = currentMode
                        )
                    } else {
                        _scanOutcome.value = ScanLookupOutcome.UnregisteredCrateQr(
                            qr = parsed,
                            suggestedSku = parsed.sku.ifBlank { generateNextSku() }
                        )
                    }
                }
                is ScannedCodeResult.ProductBarcode -> {
                    // Check if user manually typed a dynamic crate code like BOX-001
                    val matchedCrate = repository.findCrateByCode(parsed.barcode)
                    if (matchedCrate != null) {
                        val verified = repository.markCrateVerified(matchedCrate.crate.id, true) ?: matchedCrate
                        _scanOutcome.value = ScanLookupOutcome.MatchedCrate(verified)
                        return@launch
                    }
                    val found = repository.findByBarcode(parsed.barcode)
                        ?: repository.findBySku(parsed.barcode)
                    if (found != null) {
                        val verified = repository.markProductVerified(found.id, true) ?: found.copy(isVerifiedInCurrentRound = true)
                        _scanOutcome.value = ScanLookupOutcome.MatchedProduct(
                            product = verified,
                            fromWarehouseQr = false,
                            scanMode = currentMode
                        )
                    } else {
                        val suggestedSku = generateNextSku()
                        _scanOutcome.value = ScanLookupOutcome.NewBarcode(
                            barcode = parsed.barcode,
                            suggestedSku = suggestedSku,
                            isLookingUp = true
                        )
                        val lookupInfo = BarcodeLookupService.lookupBarcode(parsed.barcode).getOrNull()
                        val current = _scanOutcome.value
                        if (current is ScanLookupOutcome.NewBarcode && current.barcode == parsed.barcode) {
                            _scanOutcome.value = current.copy(
                                isLookingUp = false,
                                lookupInfo = lookupInfo,
                                lookupAttempted = true
                            )
                        }
                    }
                }
            }
        }
    }

    fun lookupBarcodeOnline(
        barcode: String,
        onComplete: (BarcodeLookupInfo?) -> Unit
    ) {
        viewModelScope.launch {
            val info = BarcodeLookupService.lookupBarcode(barcode).getOrNull()
            if (info != null) {
                emitMessage("已从免费条码库识别：${info.name}")
            } else {
                emitMessage("免费条码库暂未收录此条码，请手动输入商品名称")
            }
            onComplete(info)
        }
    }

    fun startRegisterFromScan(prefill: ProductPrefill) {
        _scanOutcome.value = null
        _isScannerOpen.value = false
        _editingProduct.value = null
        _addProductPrefill.value = prefill
    }

    // --- Sheet / Dialog Controls ---
    fun openAddProduct(prefill: ProductPrefill = ProductPrefill(sku = generateNextSku())) {
        _editingProduct.value = null
        _addProductPrefill.value = prefill
    }

    fun openEditProduct(product: ProductEntity) {
        _addProductPrefill.value = null
        _editingProduct.value = product
    }

    fun dismissProductEditor() {
        _editingProduct.value = null
        _addProductPrefill.value = null
    }

    fun openProductDetail(productId: Long) {
        _detailProductId.value = productId
    }

    fun dismissProductDetail() {
        _detailProductId.value = null
    }

    fun openQrLabel(product: ProductEntity) {
        _qrLabelProduct.value = product
    }

    fun dismissQrLabel() {
        _qrLabelProduct.value = null
    }

    fun openA4PrintSheet(
        preselectedProduct: ProductEntity? = null,
        preselectedCrate: CrateWithItems? = null,
        startWithCrates: Boolean = preselectedCrate != null
    ) {
        _a4PrintPreselectedProduct.value = preselectedProduct
        _a4PrintPreselectedCrate.value = preselectedCrate
        _a4PrintStartWithCrates.value = startWithCrates
        _isA4PrintSheetOpen.value = true
    }

    fun dismissA4PrintSheet() {
        _isA4PrintSheetOpen.value = false
        _a4PrintPreselectedProduct.value = null
        _a4PrintPreselectedCrate.value = null
        _a4PrintStartWithCrates.value = false
    }

    fun openCreateCrate(prefillCode: String? = null) {
        _editingCrate.value = null
        _addCratePrefillCode.value = prefillCode?.trim()?.uppercase()?.ifBlank { null } ?: generateNextCrateCode()
    }

    fun openEditCrate(crateWithItems: CrateWithItems) {
        _addCratePrefillCode.value = null
        _editingCrate.value = crateWithItems
    }

    fun dismissCrateEditor() {
        _editingCrate.value = null
        _addCratePrefillCode.value = null
    }

    fun openCrateQrLabel(crateWithItems: CrateWithItems) {
        _qrLabelCrate.value = crateWithItems
    }

    fun dismissCrateQrLabel() {
        _qrLabelCrate.value = null
    }

    fun openStockAction(type: MovementType, product: ProductEntity? = null) {
        _stockActionRequest.value = type to product
    }

    fun dismissStockAction() {
        _stockActionRequest.value = null
    }

    fun openAddSupplier() {
        _editingSupplier.value = null
        _isAddSupplierOpen.value = true
    }

    fun openEditSupplier(supplier: SupplierEntity) {
        _editingSupplier.value = supplier
        _isAddSupplierOpen.value = true
    }

    fun dismissSupplierEditor() {
        _editingSupplier.value = null
        _isAddSupplierOpen.value = false
    }

    fun emitMessage(message: String) {
        _snackbarMessage.tryEmit(message)
    }

    // --- Mutations ---
    fun saveProduct(
        product: ProductEntity,
        openQrAfterSave: Boolean = false
    ) {
        viewModelScope.launch {
            val isNew = product.id == 0L
            val savedId = repository.saveProduct(product = product)
            dismissProductEditor()
            val saved = product.copy(id = savedId, isVerifiedInCurrentRound = true)
            emitMessage(if (isNew) "商品「${product.name}」已录入仓库" else "商品「${product.name}」信息已更新")
            if (openQrAfterSave) {
                _qrLabelProduct.value = saved
            }
        }
    }

    fun deleteProduct(product: ProductEntity) {
        viewModelScope.launch {
            repository.deleteProduct(product)
            if (_detailProductId.value == product.id) {
                _detailProductId.value = null
            }
            emitMessage("已从仓库移出「${product.name}」")
        }
    }

    fun submitStockMovement(
        productId: Long,
        type: MovementType,
        amount: Int
    ) {
        viewModelScope.launch {
            val result = repository.applyStockChange(
                productId = productId,
                type = type,
                inputAmount = amount
            )
            result.onSuccess { updated ->
                dismissStockAction()
                val actionText = when (type) {
                    MovementType.INBOUND -> "入库 +$amount ${updated.unit}，当前在仓 ${updated.quantity}"
                    MovementType.ADJUST -> "数量已更新为 ${updated.quantity} ${updated.unit}"
                }
                emitMessage("${updated.name}：$actionText")
            }.onFailure { err ->
                emitMessage(err.message ?: "库存更新失败")
            }
        }
    }

    fun saveSupplier(supplier: SupplierEntity) {
        viewModelScope.launch {
            val isNew = supplier.id == 0L
            repository.saveSupplier(supplier)
            dismissSupplierEditor()
            emitMessage(if (isNew) "供应商「${supplier.name}」已建档" else "供应商信息已更新")
        }
    }

    fun deleteSupplier(supplier: SupplierEntity) {
        viewModelScope.launch {
            repository.deleteSupplier(supplier)
            emitMessage("已删除供应商「${supplier.name}」")
        }
    }

    fun saveCrate(
        crate: CrateEntity,
        items: List<CrateItemEntity>,
        openQrAfterSave: Boolean = false
    ) {
        viewModelScope.launch {
            val isNew = crate.id == 0L
            val saved = repository.saveCrate(crate, items)
            dismissCrateEditor()
            emitMessage(
                if (isNew) "混装货箱 ${saved.crate.code} 已创建"
                else "货箱 ${saved.crate.code} 已更新（含 ${saved.items.size} 种商品）"
            )
            if (openQrAfterSave) {
                _qrLabelCrate.value = saved
            }
        }
    }

    fun deleteCrate(crate: CrateEntity) {
        viewModelScope.launch {
            repository.deleteCrate(crate)
            dismissCrateEditor()
            if (_qrLabelCrate.value?.crate?.id == crate.id) {
                _qrLabelCrate.value = null
            }
            emitMessage("已删除货箱 ${crate.code}")
        }
    }

    fun toggleCrateVerified(crateWithItems: CrateWithItems) {
        viewModelScope.launch {
            val next = !crateWithItems.crate.isVerifiedInCurrentRound
            repository.markCrateVerified(crateWithItems.crate.id, next)
            emitMessage(
                if (next) "货箱 ${crateWithItems.crate.code} 已标记为本次在仓"
                else "货箱 ${crateWithItems.crate.code} 已改为未扫到"
            )
        }
    }

    fun createBlankReusableCrates(count: Int = 6) {
        viewModelScope.launch {
            val existingCodes = allCrates.value.map { it.crate.code.uppercase() }.toMutableSet()
            var seq = 1
            var created = 0
            while (created < count) {
                val candidate = "BOX-${seq.toString().padStart(3, '0')}"
                seq++
                if (candidate !in existingCodes && repository.findCrateByCode(candidate) == null) {
                    existingCodes.add(candidate)
                    repository.saveCrate(
                        crate = CrateEntity(
                            code = candidate,
                            title = "${seq - 1}号可复用混装箱",
                            zoneCode = WarehouseZone.ZONE_B.name,
                            binLocation = "B01-${(seq - 1).toString().padStart(2, '0')}",
                            note = "空白活码：贴箱后扫码即可录入商品"
                        ),
                        items = emptyList()
                    )
                    created++
                }
            }
            emitMessage("已生成 $created 个空白可复用箱码，可直接用 A4 纸打印贴箱")
        }
    }

    fun seedDemoData() {
        viewModelScope.launch {
            val count = repository.seedDemoDataIfRequested()
            if (count > 0) {
                emitMessage("已载入 $count 款示例商品及 2 个混装示例货箱")
            } else {
                emitMessage("示例商品已存在于仓库台账中")
            }
        }
    }

    private fun generateNextSku(): String {
        val nextNum = 1001 + allProducts.value.size
        return "SKU-$nextNum"
    }

    private fun generateNextCrateCode(): String {
        val existing = allCrates.value.map { it.crate.code.uppercase() }.toSet()
        var seq = allCrates.value.size + 1
        while (true) {
            val candidate = "BOX-${seq.toString().padStart(3, '0')}"
            if (candidate !in existing) return candidate
            seq++
        }
    }
}
