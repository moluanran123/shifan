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
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.outlined.AllInbox
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ViewInAr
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
import com.example.ui.screens.CratesScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.Warehouse3DScreen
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
    val allWarehouses by viewModel.allWarehouses.collectAsStateWithLifecycle()
    val activeWarehouseId by viewModel.activeWarehouseId.collectAsStateWithLifecycle()
    val selected3DCrateId by viewModel.selected3DCrateId.collectAsStateWithLifecycle()
    val isScannerOpen by viewModel.isScannerOpen.collectAsStateWithLifecycle()
    val scanMode by viewModel.scanMode.collectAsStateWithLifecycle()
    val scanOutcome by viewModel.scanOutcome.collectAsStateWithLifecycle()

    val allProducts by viewModel.allProducts.collectAsStateWithLifecycle()
    val filteredProducts by viewModel.filteredProducts.collectAsStateWithLifecycle()
    val allCrates by viewModel.allCrates.collectAsStateWithLifecycle()
    val stats by viewModel.dashboardStats.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val inventoryFilter by viewModel.inventoryFilter.collectAsStateWithLifecycle()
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
            verifiedCount = stats.verifiedSkuCount + stats.verifiedCrateCount,
            totalCount = stats.totalSkuCount + stats.totalCrateCount,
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
                                    AppTab.WAREHOUSE_3D -> "3D 仓库视图"
                                    AppTab.CRATES -> "货箱管理"
                                    AppTab.INVENTORY -> "商品列表"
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
                                    contentDescription = "A4 批量打印二维码",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { viewModel.openScanner(ScanMode.CHECK_IN) },
                                modifier = Modifier.testTag("topbar_scan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.QrCodeScanner,
                                    contentDescription = "扫码",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (selectedTab == AppTab.CRATES || selectedTab == AppTab.WAREHOUSE_3D) {
                                        viewModel.openCreateCrate()
                                    } else {
                                        viewModel.openAddProduct()
                                    }
                                },
                                modifier = Modifier.testTag("topbar_add_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = if (selectedTab == AppTab.CRATES || selectedTab == AppTab.WAREHOUSE_3D) "新建货箱" else "新增商品",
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
                                text = { Text("扫箱码") },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("fab_scanner")
                            )
                        }
                        AppTab.CRATES -> {
                            ExtendedFloatingActionButton(
                                onClick = { viewModel.openCreateCrate() },
                                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                text = { Text("新建货箱") },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("fab_add_crate")
                            )
                        }
                        AppTab.WAREHOUSE_3D -> Unit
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
                                crates = allCrates,
                                warehouses = allWarehouses,
                                onOpenScanner = viewModel::openScanner,
                                onStartNewVerificationRound = viewModel::startNewVerificationRoundAndScan,
                                onOpenCreateCrate = { viewModel.openCreateCrate() },
                                onEditCrate = viewModel::openEditCrate,
                                onDeleteCrate = viewModel::deleteCrate,
                                onOpenCrateQr = viewModel::openCrateQrLabel,
                                onLocateIn3D = { crateId -> viewModel.jumpTo3DWarehouse(crateId) },
                                onOpenA4Print = { viewModel.openA4PrintSheet() },
                                onSeedDemoData = viewModel::seedDemoData
                            )

                            AppTab.WAREHOUSE_3D -> Warehouse3DScreen(
                                warehouses = allWarehouses,
                                activeWarehouseId = activeWarehouseId,
                                crates = allCrates,
                                selectedCrateId = selected3DCrateId,
                                onSelectWarehouse = viewModel::selectActiveWarehouse,
                                onSaveWarehouseLayout = viewModel::saveWarehouseLayout,
                                onDeleteWarehouse = viewModel::deleteWarehouse,
                                onSelectCrate = viewModel::select3DCrate,
                                onMoveCratePosition = viewModel::moveCratePosition,
                                onSwapCratePositions = viewModel::swapCratePositions,
                                onMoveCrateToWarehouse = viewModel::moveCrateToWarehouse,
                                onCreateCrate = { viewModel.openCreateCrate() },
                                onEditCrate = viewModel::openEditCrate,
                                onOpenCrateQr = viewModel::openCrateQrLabel,
                                onSeedDemoData = viewModel::seedDemoData
                            )

                            AppTab.CRATES -> CratesScreen(
                                crates = allCrates,
                                warehouses = allWarehouses,
                                onCreateCrate = { viewModel.openCreateCrate() },
                                onCreateBlankCrates = viewModel::createBlankReusableCrates,
                                onEditCrate = viewModel::openEditCrate,
                                onDeleteCrate = viewModel::deleteCrate,
                                onOpenCrateQr = viewModel::openCrateQrLabel,
                                onToggleCrateVerified = viewModel::toggleCrateVerified,
                                onOpenA4PrintCrates = {
                                    viewModel.openA4PrintSheet(startWithCrates = true)
                                },
                                onOpenScanner = { viewModel.openScanner(ScanMode.CHECK_IN) }
                            )

                            AppTab.INVENTORY -> InventoryScreen(
                                products = filteredProducts,
                                totalProductsCount = allProducts.size,
                                unverifiedCount = stats.unverifiedSkuCount,
                                searchQuery = searchQuery,
                                selectedFilter = inventoryFilter,
                                selectedSort = inventorySort,
                                onSearchChange = viewModel::updateSearchQuery,
                                onFilterChange = viewModel::updateInventoryFilter,
                                onSortChange = viewModel::updateInventorySort,
                                onOpenScanner = viewModel::openScanner,
                                onOpenAddProduct = { viewModel.openAddProduct() },
                                onSeedDemoData = viewModel::seedDemoData,
                                onProductClick = { prod -> viewModel.openProductDetail(prod.id) },
                                onEditProduct = viewModel::openEditProduct,
                                onQuickStockAction = { type, prod -> viewModel.openStockAction(type, prod) },
                                onToggleVerified = viewModel::toggleProductVerified,
                                onClearUnverified = viewModel::clearAllUnverifiedProducts,
                                onOpenQrLabel = viewModel::openQrLabel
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
            suppliers = emptyList(),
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
            warehouses = allWarehouses,
            defaultWarehouseId = activeWarehouseId,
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
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.DASHBOARD -> if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
    AppTab.WAREHOUSE_3D -> if (selected) Icons.Filled.ViewInAr else Icons.Outlined.ViewInAr
    AppTab.CRATES -> if (selected) Icons.Filled.AllInbox else Icons.Outlined.AllInbox
    AppTab.INVENTORY -> if (selected) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2
}
