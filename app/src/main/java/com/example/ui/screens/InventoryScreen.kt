package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MovementType
import com.example.data.ProductEntity
import com.example.data.WarehouseZone
import com.example.ui.InventoryFilter
import com.example.ui.InventorySort
import com.example.ui.ScanMode
import com.example.ui.components.EmptyWarehouseState
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalWmsColors

@Composable
fun InventoryScreen(
    products: List<ProductEntity>,
    totalProductsCount: Int,
    unverifiedCount: Int,
    searchQuery: String,
    selectedFilter: InventoryFilter,
    selectedZone: WarehouseZone?,
    selectedSort: InventorySort,
    onSearchChange: (String) -> Unit,
    onFilterChange: (InventoryFilter) -> Unit,
    onZoneChange: (WarehouseZone?) -> Unit,
    onSortChange: (InventorySort) -> Unit,
    onOpenScanner: (ScanMode) -> Unit,
    onOpenAddProduct: () -> Unit,
    onSeedDemoData: () -> Unit,
    onProductClick: (ProductEntity) -> Unit,
    onQuickStockAction: (MovementType, ProductEntity) -> Unit,
    onToggleVerified: (ProductEntity) -> Unit,
    onClearUnverified: () -> Unit,
    onOpenQrLabel: (ProductEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showClearUnverifiedConfirm by remember { mutableStateOf(false) }
    val wmsColors = LocalWmsColors.current

    Column(modifier = modifier.fillMaxSize()) {
        // Search Bar with Inline Barcode/QR Scanner Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier
                    .weight(1f)
                    .testTag("inventory_search_input"),
                placeholder = { Text("搜品名、条形码、SKU、货位…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.cd_search))
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_clear_search))
                        }
                    } else {
                        IconButton(
                            onClick = { onOpenScanner(ScanMode.CHECK_IN) },
                            modifier = Modifier.testTag("inventory_search_scan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = "扫码查货",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                )
            )

            Box {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp
                ) {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("inventory_sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapVert,
                            contentDescription = "排序方式",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    InventorySort.entries.forEach { sortOption ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = sortOption.label,
                                    fontWeight = if (selectedSort == sortOption) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selectedSort == sortOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                onSortChange(sortOption)
                                sortMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        // Filter Chips Row (Shift Verification Status + Zones)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(InventoryFilter.entries, key = { it.name }) { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter.label) },
                    modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                )
            }
            items(WarehouseZone.entries, key = { it.name }) { zone ->
                FilterChip(
                    selected = selectedZone == zone,
                    onClick = { onZoneChange(if (selectedZone == zone) null else zone) },
                    label = { Text(zone.shortTitle) },
                    modifier = Modifier.testTag("zone_filter_${zone.name.lowercase()}")
                )
            }
        }

        // Optional Unverified Cleanup Strip when viewing Unverified items
        if (selectedFilter == InventoryFilter.UNVERIFIED && unverifiedCount > 0) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp),
                color = wmsColors.warningContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "本轮未扫到 $unverifiedCount 款，可能已被上一班拿走",
                        style = MaterialTheme.typography.labelMedium,
                        color = wmsColors.warning,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { showClearUnverifiedConfirm = true },
                        modifier = Modifier.testTag("clear_unverified_button")
                    ) {
                        Icon(
                            Icons.Filled.DeleteSweep,
                            contentDescription = null,
                            tint = wmsColors.danger,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("确认移出", color = wmsColors.danger, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Summary Count Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "共 ${products.size} 款商品 · ${selectedSort.label}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (selectedZone != null || selectedFilter != InventoryFilter.ALL || searchQuery.isNotEmpty()) {
                TextButton(
                    onClick = {
                        onSearchChange("")
                        onFilterChange(InventoryFilter.ALL)
                        onZoneChange(null)
                    }
                ) {
                    Text("重置筛选")
                }
            }
        }

        if (products.isEmpty()) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    if (totalProductsCount == 0) {
                        EmptyWarehouseState(
                            title = stringResource(R.string.empty_inventory_title),
                            description = stringResource(R.string.empty_inventory_desc),
                            primaryActionLabel = stringResource(R.string.action_add_product),
                            onPrimaryAction = onOpenAddProduct,
                            secondaryActionLabel = stringResource(R.string.action_load_demo),
                            onSecondaryAction = onSeedDemoData
                        )
                    } else if (selectedFilter == InventoryFilter.UNVERIFIED) {
                        EmptyWarehouseState(
                            title = "本轮全部商品均已扫到在仓",
                            description = "仓库账面上的每一款商品在本轮盘点中都已扫码确认，无遗漏！",
                            primaryActionLabel = "查看全部库存",
                            onPrimaryAction = { onFilterChange(InventoryFilter.ALL) }
                        )
                    } else {
                        EmptyWarehouseState(
                            title = "未找到匹配的商品",
                            description = "请尝试修改搜索关键词、重置筛选条件，或直接扫码录入新品。",
                            primaryActionLabel = "扫码录入新品",
                            onPrimaryAction = { onOpenScanner(ScanMode.REGISTER_INBOUND) },
                            secondaryActionLabel = "重置筛选",
                            onSecondaryAction = {
                                onSearchChange("")
                                onFilterChange(InventoryFilter.ALL)
                                onZoneChange(null)
                            }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(products, key = { it.id }) { product ->
                    ProductInventoryCard(
                        product = product,
                        onClick = { onProductClick(product) },
                        onInbound = { onQuickStockAction(MovementType.INBOUND, product) },
                        onAdjust = { onQuickStockAction(MovementType.ADJUST, product) },
                        onToggleVerified = { onToggleVerified(product) },
                        onQrLabel = { onOpenQrLabel(product) }
                    )
                }
            }
        }
    }

    if (showClearUnverifiedConfirm) {
        AlertDialog(
            onDismissRequest = { showClearUnverifiedConfirm = false },
            title = { Text("确认移出未扫到的商品？") },
            text = { Text("将从当前在仓台账中移出全部 $unverifiedCount 款「未扫到」商品（即确认已被上一班领出）。此操作不可撤销。") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearUnverifiedConfirm = false
                        onClearUnverified()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("确认移出")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearUnverifiedConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun ProductInventoryCard(
    product: ProductEntity,
    onClick: () -> Unit,
    onInbound: () -> Unit,
    onAdjust: () -> Unit,
    onToggleVerified: () -> Unit,
    onQrLabel: () -> Unit
) {
    val wmsColors = LocalWmsColors.current
    val accentColor = if (product.isVerifiedInCurrentRound) wmsColors.inbound else wmsColors.warning

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("product_card_${product.sku}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Left Vertical Verification Status Bar
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(accentColor)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header: Product Name + Bin Location
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = product.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${product.spec.ifBlank { "标准规格" }} · ${product.category}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    StatusPill(
                        text = "${product.zone.shortTitle}·${product.binLocation}",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        monospace = true
                    )
                }

                // Middle: SKU/Barcode + Shift Check-in Badge + Quantity
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "SKU ${product.sku}" + if (product.barcode.isNotBlank()) "  |  ${product.barcode}" else "",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onToggleVerified),
                            shape = RoundedCornerShape(8.dp),
                            color = if (product.isVerifiedInCurrentRound) wmsColors.inboundContainer else wmsColors.warningContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (product.isVerifiedInCurrentRound) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = wmsColors.inbound,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = if (product.isVerifiedInCurrentRound) "本次已在仓" else "未扫到 · 点此标在仓",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (product.isVerifiedInCurrentRound) wmsColors.inbound else wmsColors.warning
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${product.quantity}",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = product.unit,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                }

                // Bottom Action Strip: Inbound / Adjust Count / Crate QR Label (NO Outbound)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactCardAction(
                        label = "入库",
                        icon = Icons.Filled.SouthWest,
                        containerColor = wmsColors.inboundContainer,
                        contentColor = wmsColors.inbound,
                        onClick = onInbound,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("card_inbound_${product.sku}")
                    )
                    CompactCardAction(
                        label = "改数量",
                        icon = Icons.Filled.Tune,
                        containerColor = wmsColors.stocktakeContainer,
                        contentColor = wmsColors.stocktake,
                        onClick = onAdjust,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("card_adjust_${product.sku}")
                    )
                    CompactCardAction(
                        label = "货箱码",
                        icon = Icons.Filled.QrCode2,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = onQrLabel,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("card_qr_${product.sku}")
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactCardAction(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}
