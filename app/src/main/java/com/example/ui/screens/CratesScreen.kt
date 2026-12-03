package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CrateEntity
import com.example.data.CrateWithItems
import com.example.data.WarehouseEntity
import com.example.ui.InventoryFilter
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalWmsColors

@Composable
fun CratesScreen(
    crates: List<CrateWithItems>,
    warehouses: List<WarehouseEntity> = emptyList(),
    onCreateCrate: () -> Unit,
    onCreateBlankCrates: (Int) -> Unit,
    onEditCrate: (CrateWithItems) -> Unit,
    onDeleteCrate: (CrateEntity) -> Unit,
    onOpenCrateQr: (CrateWithItems) -> Unit,
    onToggleCrateVerified: (CrateWithItems) -> Unit,
    onOpenA4PrintCrates: () -> Unit,
    onOpenScanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val wmsColors = LocalWmsColors.current
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(InventoryFilter.ALL) }
    var selectedWarehouseId by remember { mutableStateOf<Long?>(null) }
    var pendingDeleteCrate by remember { mutableStateOf<CrateEntity?>(null) }

    val warehouseNameMap = remember(warehouses) {
        warehouses.associate { it.id to it.name }
    }

    val filtered = remember(crates, searchQuery, filter, selectedWarehouseId) {
        val q = searchQuery.trim().lowercase()
        crates.filter { item ->
            val matchesWarehouse = selectedWarehouseId == null || item.crate.warehouseId == selectedWarehouseId
            val matchesFilter = when (filter) {
                InventoryFilter.ALL -> true
                InventoryFilter.VERIFIED -> item.crate.isVerifiedInCurrentRound
                InventoryFilter.UNVERIFIED -> !item.crate.isVerifiedInCurrentRound
            }
            val matchesQuery = if (q.isEmpty()) true else {
                item.crate.code.lowercase().contains(q) ||
                    item.items.any { it.itemName.lowercase().contains(q) }
            }
            matchesWarehouse && matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Simple dynamic QR explanation banner
        item(key = "crates_info_banner") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Inventory2,
                            contentDescription = null,
                            tint = Color(0xFFB45309)
                        )
                        Text(
                            text = "一箱多品 · 扫码随时改",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "打印出来的二维码只标几号箱，箱里放多少种商品都能扫码随时增删，贴纸永久不用重打。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onCreateCrate,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("crates_create_button")
                        ) {
                            Icon(Icons.Filled.AddBox, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("新建货箱", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onOpenA4PrintCrates,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("crates_a4_print_button")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("A4 打印箱码", maxLines = 1, softWrap = false)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { onCreateBlankCrates(6) },
                            modifier = Modifier.testTag("crates_batch_blank_button")
                        ) {
                            Text("一键生成 6 个空白箱码")
                        }
                        TextButton(onClick = onOpenScanner) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("扫码改箱")
                        }
                    }
                }
            }
        }

        // Search box
        item(key = "crates_search") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("搜几号箱（如 1号箱）或商品名", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "清除搜索")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("crates_search_input")
            )
        }

        // Verification & warehouse filter chips
        item(key = "crates_filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (warehouses.size > 1) {
                    items(warehouses, key = { "crates_wh_${it.id}" }) { wh ->
                        FilterChip(
                            selected = selectedWarehouseId == wh.id,
                            onClick = {
                                selectedWarehouseId = if (selectedWarehouseId == wh.id) null else wh.id
                            },
                            label = { Text(wh.name) }
                        )
                    }
                }
                items(InventoryFilter.entries) { itemFilter ->
                    FilterChip(
                        selected = filter == itemFilter,
                        onClick = { filter = itemFilter },
                        label = { Text(itemFilter.label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "crates_empty") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (crates.isEmpty()) "还没有货箱" else "没有找到匹配的货箱",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "点上方「新建货箱」就能创建 1号箱、2号箱…，或先「一键生成 6 个空白箱码」用 A4 纸打印贴箱。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.crate.id }) { crateWithItems ->
                CrateCard(
                    crateWithItems = crateWithItems,
                    warehouseName = if (warehouses.size > 1) warehouseNameMap[crateWithItems.crate.warehouseId] else null,
                    verifiedColor = wmsColors.inbound,
                    verifiedBg = wmsColors.inboundContainer,
                    unverifiedColor = wmsColors.warning,
                    unverifiedBg = wmsColors.warningContainer,
                    onEdit = { onEditCrate(crateWithItems) },
                    onDelete = { pendingDeleteCrate = crateWithItems.crate },
                    onOpenQr = { onOpenCrateQr(crateWithItems) },
                    onToggleVerified = { onToggleCrateVerified(crateWithItems) }
                )
            }
        }

        item(key = "crates_bottom_spacer") {
            Spacer(modifier = Modifier.height(80.dp))
        }
    }

    pendingDeleteCrate?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteCrate = null },
            title = { Text("确认删除 ${target.code}？") },
            text = { Text("删除后该箱码和箱内商品清单都会从本机移除，此操作不可撤销。") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteCrate = null
                        onDeleteCrate(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_crate_button")
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCrate = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun CrateCard(
    crateWithItems: CrateWithItems,
    warehouseName: String?,
    verifiedColor: Color,
    verifiedBg: Color,
    unverifiedColor: Color,
    unverifiedBg: Color,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenQr: () -> Unit,
    onToggleVerified: () -> Unit
) {
    val crate = crateWithItems.crate
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onEdit)
            .testTag("crate_card_${crate.code}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top header: Big clean Box Number + Warehouse Badge + Verified status + Delete button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = crate.code,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!warehouseName.isNullOrBlank()) {
                        StatusPill(
                            text = warehouseName,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (crateWithItems.items.isEmpty()) "空箱" else "${crateWithItems.items.size} 种",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusPill(
                        text = if (crate.isVerifiedInCurrentRound) "本次已在仓" else "未扫到",
                        containerColor = if (crate.isVerifiedInCurrentRound) verifiedBg else unverifiedBg,
                        contentColor = if (crate.isVerifiedInCurrentRound) verifiedColor else unverifiedColor
                    )
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("delete_crate_${crate.code}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "删除 ${crate.code}",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Items preview list inside crate
            if (crateWithItems.items.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        crateWithItems.items.take(5).forEach { line ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = line.itemName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (line.quantity > 0) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${line.quantity}${line.unit}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        if (crateWithItems.items.size > 5) {
                            Text(
                                text = "… 还有 ${crateWithItems.items.size - 5} 种商品，点击查看全部",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "当前为空箱，点击或扫箱码即可往里添加商品",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Action row with compact padding so text never wraps
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .height(40.dp)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("编辑商品", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onOpenQr,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(40.dp)
                ) {
                    Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("箱码", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onToggleVerified,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(0.95f)
                        .height(40.dp)
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (crate.isVerifiedInCurrentRound) "标未扫" else "标在仓",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
