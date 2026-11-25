package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AllInbox
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material.icons.outlined.AllInbox
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Warehouse
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppTab
import com.example.ui.ScanMode
import com.example.ui.WarehouseViewModel
import com.example.ui.components.A4PrintSheet
import com.example.ui.components.CrateEditorSheet
import com.example.ui.components.CrateQrLabelSheet
import com.example.ui.components.ProductDetailSheet
import com.example.ui.components.ProductEditorSheet
import com.example.ui.components.QrLabelSheet
import com.example.ui.components.StockMovementSheet
import com.example.ui.components.SupplierEditorSheet
import com.example.ui.screens.CratesScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.ZonesAndSuppliersScreen
import com.example.ui.theme.SupermarketWmsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SupermarketWmsTheme {
                SupermarketWmsApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupermarketWmsApp(
    viewModel: WarehouseViewModel = viewModel()
) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val isScannerOpen by viewModel.isScannerOpen.collectAsStateWithLifecycle()
    val scanMode by viewModel.scanMode.collectAsStateWithLifecycle()
    val scanOutcome by viewModel.scanOutcome.collectAsStateWithLifecycle()

    val allProducts by viewModel.allProducts.collectAsStateWithLifecycle()
    val filteredProducts by viewModel.filteredProducts.collectAsStateWithLifecycle()
    val allSuppliers by viewModel.allSuppliers.collectAsStateWithLifecycle()
    val allCrates by viewModel.allCrates.collectAsStateWithLifecycle()
    val stats by viewModel.dashboardStats.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val inventoryFilter by viewModel.inventoryFilter.collectAsStateWithLifecycle()
    val selectedZone by viewModel.selectedZoneFilter.collectAsStateWithLifecycle()
    val inventorySort by viewModel.inventorySort.collectAsStateWithLifecycle()

    val editingProduct by viewModel.editingProduct.collectAsStateWithLifecycle()
    val addProductPrefill by viewModel.addProductPrefill.collectAsStateWithLifecycle()
    val detailProduct by viewModel.detailProduct.collectAsStateWithLifecycle()
    val qrLabelProduct by viewModel.qrLabelProduct.collectAsStateWithLifecycle()
    val editingCrate by viewModel.editingCrate.collectAsStateWithLifecycle()
    val addCratePrefillCode by viewModel.addCratePrefillCode.collectAsStateWithLifecycle()
    val qrLabelCrate by viewModel.qrLabelCrate.collectAsStateWithLifecycle()
    val isA4PrintSheetOpen by viewModel.isA4PrintSheetOpen.collectAsStateWithLifecycle()
    val a4PrintPreselectedProduct by viewModel.a4PrintPreselectedProduct.collectAsStateWithLifecycle()
    val a4PrintPreselectedCrate by viewModel.a4PrintPreselectedCrate.collectAsStateWithLifecycle()
    val a4PrintStartWithCrates by viewModel.a4PrintStartWithCrates.collectAsStateWithLifecycle()
    val stockActionRequest by viewModel.stockActionRequest.collectAsStateWithLifecycle()
    val editingSupplier by viewModel.editingSupplier.collectAsStateWithLifecycle()
    val isAddSupplierOpen by viewModel.isAddSupplierOpen.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = !isScannerOpen && selectedTab != AppTab.DASHBOARD) {
        viewModel.selectTab(AppTab.DASHBOARD)
    }

    if (isScannerOpen) {
        ScannerScreen(
            scanMode = scanMode,
            verifiedCount = stats.verifiedSkuCount,
            totalCount = stats.totalSkuCount,
            scanOutcome = scanOutcome,
            onModeChange = viewModel::setScanMode,
            onCodeScanned = viewModel::handleScannedCode,
            onClearOutcome = viewModel::clearScanOutcome,
            onRegisterNewProduct = viewModel::startRegisterFromScan,
            onEditProduct = viewModel::openEditProduct,
            onQuickStockAction = { type, product -> viewModel.openStockAction(type, product) },
            onOpenQrLabel = viewModel::openQrLabel,
            onEditCrate = viewModel::openEditCrate,
            onCreateCrate = { code -> viewModel.openCreateCrate(code) },
            onOpenCrateQr = viewModel::openCrateQrLabel,
            onClose = viewModel::closeScanner
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    AppTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = tabIcon(tab, selected),
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = when (selectedTab) {
                                    AppTab.DASHBOARD -> stringResource(R.string.app_name)
                                    AppTab.INVENTORY -> "商品库存台账"
                                    AppTab.CRATES -> "动态混装货箱"
                                    AppTab.ZONES_SUPPLIERS -> "库区与供应商"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        },
                        actions = {
                            IconButton(
                                onClick = { viewModel.openA4PrintSheet() },
                                modifier = Modifier.testTag("topbar_a4_print_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Print,
                                    contentDescription = "A4 批量打印标签",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { viewModel.openScanner(ScanMode.CHECK_IN) },
                                modifier = Modifier.testTag("topbar_scan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.QrCodeScanner,
                                    contentDescription = "进仓扫码盘点",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { viewModel.openAddProduct() },
                                modifier = Modifier.testTag("topbar_add_product_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = stringResource(R.string.action_add_product),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                },
                floatingActionButton = {
                    when (selectedTab) {
                        AppTab.INVENTORY -> {
                            ExtendedFloatingActionButton(
                                onClick = { viewModel.openAddProduct() },
                                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                text = { Text("新增商品") },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("fab_add_product")
                            )
                        }
                        AppTab.DASHBOARD -> {
                            ExtendedFloatingActionButton(
                                onClick = { viewModel.openScanner(ScanMode.CHECK_IN) },
                                icon = { Icon(Icons.Filled.QrCodeScanner, contentDescription = null) },
                                text = { Text("进仓扫箱码") },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("fab_scanner")
                            )
                        }
                        AppTab.CRATES -> {
                            ExtendedFloatingActionButton(
                                onClick = { viewModel.openCreateCrate() },
                                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                text = { Text("新建混装箱") },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("fab_add_crate")
                            )
                        }
                        else -> Unit
                    }
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            AppTab.entries.forEach { tab ->
                                val selected = selectedTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_bar_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 860.dp)
                    ) {
                        when (selectedTab) {
                            AppTab.DASHBOARD -> DashboardScreen(
                                stats = stats,
                                crateCount = allCrates.size,
                                onOpenScanner = viewModel::openScanner,
                                onStartNewVerificationRound = viewModel::startNewVerificationRoundAndScan,
                                onOpenAddProduct = { viewModel.openAddProduct() },
                                onOpenCrates = { viewModel.selectTab(AppTab.CRATES) },
                                onOpenA4Print = { viewModel.openA4PrintSheet() },
                                onOpenStockAction = { type -> viewModel.openStockAction(type) },
                                onJumpToInventory = viewModel::jumpToInventory,
                                onSeedDemoData = viewModel::seedDemoData
                            )

                            AppTab.INVENTORY -> InventoryScreen(
                                products = filteredProducts,
                                totalProductsCount = allProducts.size,
                                unverifiedCount = stats.unverifiedSkuCount,
                                searchQuery = searchQuery,
                                selectedFilter = inventoryFilter,
                                selectedZone = selectedZone,
                                selectedSort = inventorySort,
                                onSearchChange = viewModel::updateSearchQuery,
                                onFilterChange = viewModel::updateInventoryFilter,
                                onZoneChange = viewModel::updateZoneFilter,
                                onSortChange = viewModel::updateInventorySort,
                                onOpenScanner = viewModel::openScanner,
                                onOpenAddProduct = { viewModel.openAddProduct() },
                                onSeedDemoData = viewModel::seedDemoData,
                                onProductClick = { prod -> viewModel.openProductDetail(prod.id) },
                                onQuickStockAction = { type, prod -> viewModel.openStockAction(type, prod) },
                                onToggleVerified = viewModel::toggleProductVerified,
                                onClearUnverified = viewModel::clearAllUnverifiedProducts,
                                onOpenQrLabel = viewModel::openQrLabel
                            )

                            AppTab.CRATES -> CratesScreen(
                                crates = allCrates,
                                onCreateCrate = { viewModel.openCreateCrate() },
                                onCreateBlankCrates = viewModel::createBlankReusableCrates,
                                onEditCrate = viewModel::openEditCrate,
                                onOpenCrateQr = viewModel::openCrateQrLabel,
                                onToggleCrateVerified = viewModel::toggleCrateVerified,
                                onOpenA4PrintCrates = {
                                    viewModel.openA4PrintSheet(startWithCrates = true)
                                },
                                onOpenScanner = { viewModel.openScanner(ScanMode.CHECK_IN) }
                            )

                            AppTab.ZONES_SUPPLIERS -> ZonesAndSuppliersScreen(
                                zoneMetrics = stats.zoneMetrics,
                                suppliers = allSuppliers,
                                products = allProducts,
                                onZoneClick = { zone -> viewModel.jumpToInventory(zone = zone) },
                                onAddSupplier = viewModel::openAddSupplier,
                                onEditSupplier = viewModel::openEditSupplier,
                                onDeleteSupplier = viewModel::deleteSupplier
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Modal Bottom Sheets ---
    if (editingProduct != null || addProductPrefill != null) {
        ProductEditorSheet(
            existingProduct = editingProduct,
            prefill = addProductPrefill,
            suppliers = allSuppliers,
            onScanBarcodeRequested = {
                viewModel.dismissProductEditor()
                viewModel.openScanner(ScanMode.REGISTER_INBOUND)
            },
            onLookupBarcodeOnline = viewModel::lookupBarcodeOnline,
            onDismiss = viewModel::dismissProductEditor,
            onSave = viewModel::saveProduct
        )
    }

    detailProduct?.let { prod ->
        ProductDetailSheet(
            product = prod,
            onDismiss = viewModel::dismissProductDetail,
            onStockAction = { type ->
                viewModel.dismissProductDetail()
                viewModel.openStockAction(type, prod)
            },
            onToggleVerified = { viewModel.toggleProductVerified(prod) },
            onOpenQrLabel = {
                viewModel.dismissProductDetail()
                viewModel.openQrLabel(prod)
            },
            onEdit = {
                viewModel.dismissProductDetail()
                viewModel.openEditProduct(prod)
            },
            onDelete = { viewModel.deleteProduct(prod) }
        )
    }

    qrLabelProduct?.let { prod ->
        QrLabelSheet(
            product = prod,
            onOpenA4Print = { target ->
                viewModel.dismissQrLabel()
                viewModel.openA4PrintSheet(target)
            },
            onDismiss = viewModel::dismissQrLabel,
            onFeedback = viewModel::emitMessage
        )
    }

    if (editingCrate != null || addCratePrefillCode != null) {
        CrateEditorSheet(
            existingCrate = editingCrate,
            prefillCode = addCratePrefillCode,
            catalogProducts = allProducts,
            onDismiss = viewModel::dismissCrateEditor,
            onSave = viewModel::saveCrate,
            onDelete = viewModel::deleteCrate
        )
    }

    qrLabelCrate?.let { crateItem ->
        CrateQrLabelSheet(
            crateWithItems = crateItem,
            onEditCrate = { target ->
                viewModel.dismissCrateQrLabel()
                viewModel.openEditCrate(target)
            },
            onOpenA4Print = { target ->
                viewModel.dismissCrateQrLabel()
                viewModel.openA4PrintSheet(preselectedCrate = target)
            },
            onDismiss = viewModel::dismissCrateQrLabel,
            onFeedback = viewModel::emitMessage
        )
    }

    if (isA4PrintSheetOpen) {
        A4PrintSheet(
            products = allProducts,
            crates = allCrates,
            preselectedProduct = a4PrintPreselectedProduct,
            preselectedCrate = a4PrintPreselectedCrate,
            startWithCrates = a4PrintStartWithCrates,
            onCreateBlankCrates = viewModel::createBlankReusableCrates,
            onDismiss = viewModel::dismissA4PrintSheet,
            onFeedback = viewModel::emitMessage
        )
    }

    stockActionRequest?.let { (type, preselected) ->
        StockMovementSheet(
            type = type,
            products = allProducts,
            preselectedProduct = preselected,
            onDismiss = viewModel::dismissStockAction,
            onConfirm = { productId, amount ->
                viewModel.submitStockMovement(
                    productId = productId,
                    type = type,
                    amount = amount
                )
            }
        )
    }

    if (isAddSupplierOpen) {
        SupplierEditorSheet(
            existingSupplier = editingSupplier,
            onDismiss = viewModel::dismissSupplierEditor,
            onSave = viewModel::saveSupplier
        )
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.DASHBOARD -> if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
    AppTab.INVENTORY -> if (selected) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2
    AppTab.CRATES -> if (selected) Icons.Filled.AllInbox else Icons.Outlined.AllInbox
    AppTab.ZONES_SUPPLIERS -> if (selected) Icons.Filled.Warehouse else Icons.Outlined.Warehouse
}
