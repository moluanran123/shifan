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
import com.example.data.WarehouseDatabase
import com.example.data.WarehouseEntity
import com.example.data.WarehouseRepository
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    DASHBOARD("总览"),
    WAREHOUSE_3D("3D仓库"),
    CRATES("货箱"),
    INVENTORY("商品")
}

enum class ScanMode(val label: String, val hint: String) {
    CHECK_IN("扫箱码 / 盘点", "扫贴在箱上的二维码可查看并随时编辑箱内商品，同时自动标「已在仓」"),
    REGISTER_INBOUND("扫商品条码", "扫描商品条形码自动识别名称并快速添加")
}

enum class InventoryFilter(val label: String) {
    ALL("全部"),
    VERIFIED("本次已在仓"),
    UNVERIFIED("未扫到")
}

enum class InventorySort(val label: String) {
    UNVERIFIED_FIRST("未扫到优先"),
    NAME_ASC("商品名称")
}

data class DashboardStats(
    val totalSkuCount: Int = 0,
    val totalUnits: Int = 0,
    val verifiedSkuCount: Int = 0,
    val unverifiedSkuCount: Int = 0,
    val totalCrateCount: Int = 0,
    val verifiedCrateCount: Int = 0,
    val unverifiedCrateCount: Int = 0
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
    val unit: String = ""
)

class WarehouseViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = WarehouseRepository(
        WarehouseDatabase.getInstance(application).warehouseDao()
    )

    init {
        viewModelScope.launch {
            val firstId = repository.ensureDefaultWarehousesAndPositions()
            if (_activeWarehouseId.value <= 0L) {
                _activeWarehouseId.value = firstId
            }
        }
    }

    val allWarehouses: StateFlow<List<WarehouseEntity>> = repository.warehouses.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allProducts: StateFlow<List<ProductEntity>> = repository.products.stateIn(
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

    private val _activeWarehouseId = MutableStateFlow(1L)
    val activeWarehouseId: StateFlow<Long> = _activeWarehouseId.asStateFlow()

    private val _selected3DCrateId = MutableStateFlow<Long?>(null)
    val selected3DCrateId: StateFlow<Long?> = _selected3DCrateId.asStateFlow()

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

    private val _a4PrintStartWithCrates = MutableStateFlow(true)
    val a4PrintStartWithCrates: StateFlow<Boolean> = _a4PrintStartWithCrates.asStateFlow()

    private val _stockActionRequest = MutableStateFlow<Pair<MovementType, ProductEntity?>?>(null)
    val stockActionRequest: StateFlow<Pair<MovementType, ProductEntity?>?> = _stockActionRequest.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    val filteredProducts: StateFlow<List<ProductEntity>> = combine(
        allProducts,
        _searchQuery,
        _inventoryFilter,
        _inventorySort
    ) { products, query, filter, sort ->
        val q = query.trim().lowercase()
        products.asSequence()
            .filter { p ->
                if (q.isEmpty()) true else {
                    p.name.lowercase().contains(q) ||
                        p.barcode.lowercase().contains(q)
                }
            }
            .filter { p ->
                when (filter) {
                    InventoryFilter.ALL -> true
                    InventoryFilter.VERIFIED -> p.isVerifiedInCurrentRound
                    InventoryFilter.UNVERIFIED -> !p.isVerifiedInCurrentRound
                }
            }
            .let { seq ->
                when (sort) {
                    InventorySort.UNVERIFIED_FIRST -> seq.sortedWith(
                        compareBy<ProductEntity> { it.isVerifiedInCurrentRound }
                            .thenBy { it.name }
                    )
                    InventorySort.NAME_ASC -> seq.sortedBy { it.name }
                }
            }
            .toList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dashboardStats: StateFlow<DashboardStats> = combine(allProducts, allCrates) { products, crates ->
        val verifiedProducts = products.count { it.isVerifiedInCurrentRound }
        val verifiedCrates = crates.count { it.crate.isVerifiedInCurrentRound }
        DashboardStats(
            totalSkuCount = products.size,
            totalUnits = products.sumOf { it.quantity },
            verifiedSkuCount = verifiedProducts,
            unverifiedSkuCount = (products.size - verifiedProducts).coerceAtLeast(0),
            totalCrateCount = crates.size,
            verifiedCrateCount = verifiedCrates,
            unverifiedCrateCount = (crates.size - verifiedCrates).coerceAtLeast(0)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardStats())

    // --- Navigation ---
    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun jumpToInventory(filter: InventoryFilter = InventoryFilter.ALL) {
        _inventoryFilter.value = filter
        _selectedTab.value = AppTab.INVENTORY
    }

    // --- Filters ---
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateInventoryFilter(filter: InventoryFilter) {
        _inventoryFilter.value = filter
    }

    fun updateInventorySort(sort: InventorySort) {
        _inventorySort.value = sort
    }

    // --- Shift QR Check-in Round Actions ---
    fun startNewVerificationRoundAndScan() {
        viewModelScope.launch {
            repository.resetVerificationRound()
            emitMessage("已开启新一轮盘点，请依次扫描箱号或商品二维码")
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
                emitMessage("已移出 $removed 款本轮未扫到的商品")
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
                        _scanOutcome.value = ScanLookupOutcome.UnregisteredCrateCode(
                            normalizeBoxCode(parsed.crateCode)
                        )
                    }
                }
                is ScannedCodeResult.WarehouseQr -> {
                    val found = (parsed.productId?.let { repository.findById(it) })
                        ?: (if (parsed.sku.isNotBlank()) repository.findBySku(parsed.sku) else null)
                        ?: (if (parsed.barcode.isNotBlank()) repository.findByBarcode(parsed.barcode) else null)
                    if (found != null) {
                        val verified = repository.markProductVerified(found.id, true)
                            ?: found.copy(isVerifiedInCurrentRound = true)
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
                    val matchedCrate = repository.findCrateByCode(parsed.barcode)
                    if (matchedCrate != null) {
                        val verified = repository.markCrateVerified(matchedCrate.crate.id, true) ?: matchedCrate
                        _scanOutcome.value = ScanLookupOutcome.MatchedCrate(verified)
                        return@launch
                    }
                    // If user manually entered a box number like "6" or "6号箱", prompt to bind crate
                    if (looksLikeBoxNumber(parsed.barcode)) {
                        _scanOutcome.value = ScanLookupOutcome.UnregisteredCrateCode(
                            normalizeBoxCode(parsed.barcode)
                        )
                        return@launch
                    }
                    val found = repository.findByBarcode(parsed.barcode)
                        ?: repository.findBySku(parsed.barcode)
                    if (found != null) {
                        val verified = repository.markProductVerified(found.id, true)
                            ?: found.copy(isVerifiedInCurrentRound = true)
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
                emitMessage("已识别（${info.sourceLabel}）：${info.name}")
            } else {
                emitMessage("暂未收录该条码，可点「中国编码查」核对或手填商品名")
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
        startWithCrates: Boolean = preselectedProduct == null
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
        _a4PrintStartWithCrates.value = true
    }

    fun openCreateCrate(prefillCode: String? = null) {
        _editingCrate.value = null
        val cleaned = prefillCode?.trim()?.ifBlank { null }?.let { normalizeBoxCode(it) }
        _addCratePrefillCode.value = cleaned ?: generateNextCrateCode()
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
            emitMessage(if (isNew) "商品「${product.name}」已添加" else "商品「${product.name}」已更新")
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
            emitMessage("已删除「${product.name}」")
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
                val unitSuffix = updated.unit
                val actionText = when (type) {
                    MovementType.INBOUND -> "已加 $amount$unitSuffix，当前 ${updated.quantity}$unitSuffix"
                    MovementType.ADJUST -> if (updated.quantity > 0) {
                        "数量已更新为 ${updated.quantity}$unitSuffix"
                    } else {
                        "已清除数量"
                    }
                }
                emitMessage("${updated.name}：$actionText")
            }.onFailure { err ->
                emitMessage(err.message ?: "数量更新失败")
            }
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
                if (isNew) "${saved.crate.code} 已创建"
                else "${saved.crate.code} 已保存（含 ${saved.items.size} 种商品）"
            )
            if (openQrAfterSave) {
                _qrLabelCrate.value = saved
            }
        }
    }

    fun selectActiveWarehouse(warehouseId: Long) {
        if (_activeWarehouseId.value != warehouseId) {
            _activeWarehouseId.value = warehouseId
            _selected3DCrateId.value = null
        }
    }

    fun saveWarehouseLayout(
        warehouseId: Long?,
        name: String,
        cols: Int,
        rows: Int,
        maxLayers: Int
    ) {
        viewModelScope.launch {
            val saved = repository.saveWarehouseLayout(
                warehouseId = warehouseId,
                name = name,
                cols = cols,
                rows = rows,
                maxLayers = maxLayers
            )
            _activeWarehouseId.value = saved.id
            emitMessage("已保存「${saved.name}」：${saved.cols}列 × ${saved.rows}排（最高${saved.maxLayers}层）")
        }
    }

    fun deleteWarehouse(warehouseId: Long) {
        viewModelScope.launch {
            val result = repository.deleteWarehouse(warehouseId)
            result.onSuccess { msg ->
                if (_activeWarehouseId.value == warehouseId) {
                    val fallback = allWarehouses.value.firstOrNull { it.id != warehouseId }
                    if (fallback != null) {
                        _activeWarehouseId.value = fallback.id
                    }
                    _selected3DCrateId.value = null
                }
                emitMessage(msg)
            }.onFailure { err ->
                emitMessage(err.message ?: "删除仓库失败")
            }
        }
    }

    fun moveCrateToWarehouse(crateId: Long, targetWarehouseId: Long) {
        viewModelScope.launch {
            val crateCode = allCrates.value.firstOrNull { it.crate.id == crateId }?.crate?.code ?: "该货箱"
            val targetName = allWarehouses.value.firstOrNull { it.id == targetWarehouseId }?.name ?: "目标仓库"
            repository.moveCrateToWarehouse(crateId, targetWarehouseId)
            if (_selected3DCrateId.value == crateId) {
                _selected3DCrateId.value = null
            }
            emitMessage("已将 $crateCode 移至「$targetName」")
        }
    }

    fun select3DCrate(crateId: Long?) {
        _selected3DCrateId.value = crateId
    }

    fun jumpTo3DWarehouse(crateId: Long? = null) {
        if (crateId != null) {
            val crate = allCrates.value.firstOrNull { it.crate.id == crateId }?.crate
            if (crate != null) {
                _activeWarehouseId.value = crate.warehouseId
            }
            _selected3DCrateId.value = crateId
        }
        _selectedTab.value = AppTab.WAREHOUSE_3D
    }

    fun moveCratePosition(crateId: Long, posX: Int, posY: Int, posZ: Int) {
        viewModelScope.launch {
            repository.updateCratePosition(crateId, posX, posY, posZ)
        }
    }

    fun swapCratePositions(first: CrateEntity, second: CrateEntity) {
        viewModelScope.launch {
            repository.swapCratePositions(first, second)
            emitMessage("已互换 ${first.code} 和 ${second.code} 的位置")
        }
    }

    fun deleteCrate(crate: CrateEntity) {
        viewModelScope.launch {
            repository.deleteCrate(crate)
            dismissCrateEditor()
            if (_qrLabelCrate.value?.crate?.id == crate.id) {
                _qrLabelCrate.value = null
            }
            if (_selected3DCrateId.value == crate.id) {
                _selected3DCrateId.value = null
            }
            emitMessage("已删除 ${crate.code}")
        }
    }

    fun toggleCrateVerified(crateWithItems: CrateWithItems) {
        viewModelScope.launch {
            val next = !crateWithItems.crate.isVerifiedInCurrentRound
            repository.markCrateVerified(crateWithItems.crate.id, next)
            emitMessage(
                if (next) "${crateWithItems.crate.code} 已标记为本次在仓"
                else "${crateWithItems.crate.code} 已改为未扫到"
            )
        }
    }

    fun createBlankReusableCrates(count: Int = 6) {
        viewModelScope.launch {
            val targetWarehouseId = _activeWarehouseId.value.takeIf { it > 0L }
                ?: allWarehouses.value.firstOrNull()?.id
                ?: 1L
            val existingCodes = allCrates.value.map { it.crate.code }.toMutableSet()
            var seq = 1
            var created = 0
            while (created < count) {
                val candidate = "${seq}号箱"
                seq++
                if (candidate !in existingCodes && repository.findCrateByCode(candidate) == null) {
                    existingCodes.add(candidate)
                    repository.saveCrate(
                        crate = CrateEntity(
                            code = candidate,
                            title = candidate,
                            zoneCode = com.example.data.WarehouseZone.ZONE_B.name,
                            binLocation = "",
                            note = "",
                            warehouseId = targetWarehouseId
                        ),
                        items = emptyList()
                    )
                    created++
                }
            }
            emitMessage("已生成 $created 个空白箱码，可直接用 A4 纸打印贴箱")
        }
    }

    fun seedDemoData() {
        viewModelScope.launch {
            val count = repository.seedDemoDataIfRequested()
            if (count > 0) {
                emitMessage("已载入示例商品及 1号箱~6号箱（含上下叠压和前后遮挡示例）")
            } else {
                emitMessage("示例数据已存在")
            }
        }
    }

    private fun generateNextSku(): String {
        val nextNum = 1001 + allProducts.value.size
        return "P$nextNum"
    }

    private fun generateNextCrateCode(): String {
        val existing = allCrates.value.map { it.crate.code }.toSet()
        var seq = 1
        while (true) {
            val candidate = "${seq}号箱"
            if (candidate !in existing) return candidate
            seq++
        }
    }

    private fun normalizeBoxCode(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.all { it.isDigit() } && trimmed.isNotEmpty() && trimmed.length <= 4) {
            return "${trimmed.toIntOrNull() ?: trimmed}号箱"
        }
        return trimmed
    }

    private fun looksLikeBoxNumber(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.endsWith("号箱") ||
            (trimmed.all { it.isDigit() } && trimmed.length in 1..4)
    }
}
