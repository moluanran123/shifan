package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CrateEntity
import com.example.data.CrateWithItems
import com.example.data.WarehouseEntity
import com.example.ui.DashboardStats
import com.example.ui.ScanMode
import com.example.ui.components.EmptyWarehouseState
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalWmsColors

@Composable
fun DashboardScreen(
    stats: DashboardStats,
    crates: List<CrateWithItems>,
    warehouses: List<WarehouseEntity> = emptyList(),
    onOpenScanner: (ScanMode) -> Unit,
    onStartNewVerificationRound: () -> Unit,
    onOpenCreateCrate: () -> Unit,
    onEditCrate: (CrateWithItems) -> Unit,
    onDeleteCrate: (CrateEntity) -> Unit,
    onOpenCrateQr: (CrateWithItems) -> Unit,
    onLocateIn3D: (Long) -> Unit,
    onOpenA4Print: () -> Unit,
    onSeedDemoData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val wmsColors = LocalWmsColors.current
    var showNewRoundConfirm by remember { mutableStateOf(false) }
    var pendingDeleteCrate by remember { mutableStateOf<CrateEntity?>(null) }
    var expandedCrateIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectedWarehouseFilterId by remember { mutableStateOf<Long?>(null) }

    val warehouseNameMap = remember(warehouses) {
        warehouses.associate { it.id to it.name }
    }
    val visibleCrates = remember(crates, selectedWarehouseFilterId) {
        if (selectedWarehouseFilterId == null) crates
        else crates.filter { it.crate.warehouseId == selectedWarehouseFilterId }
    }

    val allExpanded = visibleCrates.isNotEmpty() && visibleCrates.all { it.crate.id in expandedCrateIds }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Compact Hero Banner
        item(key = "hero") {
            WarehouseHeroCard(
                stats = stats,
                onScanClick = { onOpenScanner(ScanMode.CHECK_IN) }
            )
        }

        // 2. Compact One-Row Quick Action Strip
        item(key = "quick_strip") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactStripButton(
                    label = "新建货箱",
                    icon = Icons.Filled.AddBox,
                    onClick = onOpenCreateCrate,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_create_crate")
                )
                CompactStripButton(
                    label = "新一轮重扫",
                    icon = Icons.Filled.Refresh,
                    onClick = {
                        if (crates.isNotEmpty() || stats.totalSkuCount > 0) {
                            showNewRoundConfirm = true
                        } else {
                            onOpenScanner(ScanMode.CHECK_IN)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("start_new_round_button")
                )
                CompactStripButton(
                    label = "A4 打印",
                    icon = Icons.Filled.Print,
                    onClick = onOpenA4Print,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_a4_print")
                )
            }
        }

        // 3. Collapsible Crate List Header
        item(key = "crate_list_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "各箱商品总览（${visibleCrates.size} 个箱）",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (visibleCrates.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            expandedCrateIds = if (allExpanded) {
                                emptySet()
                            } else {
                                visibleCrates.map { it.crate.id }.toSet()
                            }
                        },
                        modifier = Modifier.testTag("home_toggle_expand_all")
                    ) {
                        Text(if (allExpanded) "全部收起" else "全部展开")
                    }
                }
            }
        }

        if (warehouses.size > 1 && crates.isNotEmpty()) {
            item(key = "home_warehouse_filter") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "wh_all") {
                        FilterChip(
                            selected = selectedWarehouseFilterId == null,
                            onClick = { selectedWarehouseFilterId = null },
                            label = { Text("全部仓库 (${crates.size})") }
                        )
                    }
                    items(warehouses, key = { "wh_${it.id}" }) { wh ->
                        val cnt = crates.count { it.crate.warehouseId == wh.id }
                        FilterChip(
                            selected = selectedWarehouseFilterId == wh.id,
                            onClick = {
                                selectedWarehouseFilterId = if (selectedWarehouseFilterId == wh.id) null else wh.id
                            },
                            label = { Text("${wh.name} ($cnt)") }
                        )
                    }
                }
            }
        }

        // 4. Collapsible Crate Cards (Accordion)
        if (visibleCrates.isEmpty()) {
            item(key = "empty_crates") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    EmptyWarehouseState(
                        title = if (crates.isEmpty()) "还没有货箱" else "该仓库暂无货箱",
                        description = if (crates.isEmpty()) {
                            "先新建一个「1号箱」并往里添加商品，主页就会按箱号折叠展示所有商品。"
                        } else {
                            "点「新建货箱」可往当前仓库加箱，或在 3D 仓库里把箱子移过来。"
                        },
                        primaryActionLabel = if (crates.isEmpty()) "新建 1号箱" else "新建货箱",
                        onPrimaryAction = onOpenCreateCrate,
                        secondaryActionLabel = if (crates.isEmpty()) stringResource(R.string.action_load_demo) else null,
                        onSecondaryAction = if (crates.isEmpty()) onSeedDemoData else null
                    )
                }
            }
        } else {
            items(visibleCrates, key = { it.crate.id }) { crateWithItems ->
                val isExpanded = crateWithItems.crate.id in expandedCrateIds
                ExpandableCrateCard(
                    crateWithItems = crateWithItems,
                    warehouseName = if (warehouses.size > 1) warehouseNameMap[crateWithItems.crate.warehouseId] else null,
                    isExpanded = isExpanded,
                    verifiedColor = wmsColors.inbound,
                    verifiedBg = wmsColors.inboundContainer,
                    unverifiedColor = wmsColors.warning,
                    unverifiedBg = wmsColors.warningContainer,
                    onToggleExpand = {
                        val id = crateWithItems.crate.id
                        expandedCrateIds = if (id in expandedCrateIds) {
                            expandedCrateIds - id
                        } else {
                            expandedCrateIds + id
                        }
                    },
                    onEdit = { onEditCrate(crateWithItems) },
                    onOpenQr = { onOpenCrateQr(crateWithItems) },
                    onLocateIn3D = { onLocateIn3D(crateWithItems.crate.id) },
                    onDelete = { pendingDeleteCrate = crateWithItems.crate }
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(80.dp))
        }
    }

    if (showNewRoundConfirm) {
        AlertDialog(
            onDismissRequest = { showNewRoundConfirm = false },
            title = { Text("开启新一轮重扫？") },
            text = {
                Text("将把当前货箱和商品重置为「未扫到」状态，然后直接进入扫码界面。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewRoundConfirm = false
                        onStartNewVerificationRound()
                    },
                    modifier = Modifier.testTag("confirm_new_round_button")
                ) {
                    Text("重置并开始扫码")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewRoundConfirm = false }) {
                    Text("取消")
                }
            }
        )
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
                    modifier = Modifier.testTag("home_confirm_delete_crate")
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
private fun ExpandableCrateCard(
    crateWithItems: CrateWithItems,
    warehouseName: String?,
    isExpanded: Boolean,
    verifiedColor: Color,
    verifiedBg: Color,
    unverifiedColor: Color,
    unverifiedBg: Color,
    onToggleExpand: () -> Unit,
    onEdit: () -> Unit,
    onOpenQr: () -> Unit,
    onLocateIn3D: () -> Unit,
    onDelete: () -> Unit
) {
    val crate = crateWithItems.crate
    val arrowRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        label = "crate_arrow_rotation"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_crate_accordion_${crate.code}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Always-visible collapsible header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                        text = if (crateWithItems.items.isEmpty()) {
                            "空箱"
                        } else {
                            "${crateWithItems.items.size} 种"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill(
                        text = if (crate.isVerifiedInCurrentRound) "已在仓" else "未扫到",
                        containerColor = if (crate.isVerifiedInCurrentRound) verifiedBg else unverifiedBg,
                        contentColor = if (crate.isVerifiedInCurrentRound) verifiedColor else unverifiedColor
                    )
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "收起 ${crate.code}" else "展开 ${crate.code}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(26.dp)
                            .rotate(arrowRotation)
                    )
                }
            }

            // Expandable products list + quick actions
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    if (crateWithItems.items.isEmpty()) {
                        Text(
                            text = "箱内还没有商品，点下方「编辑商品」即可往里添加。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            crateWithItems.items.forEachIndexed { idx, line ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${line.itemName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (line.quantity > 0) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${line.quantity}${line.unit}",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onEdit,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(38.dp)
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("编辑商品", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onLocateIn3D,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                        ) {
                            Icon(Icons.Filled.ViewInAr, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("3D位置", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onOpenQr,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(0.85f)
                                .height(38.dp)
                        ) {
                            Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("箱码", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("home_delete_crate_${crate.code}")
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
            }
        }
    }
}

@Composable
private fun CompactStripButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun WarehouseHeroCard(
    stats: DashboardStats,
    onScanClick: () -> Unit
) {
    val wmsColors = LocalWmsColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(wmsColors.heroStart, wmsColors.heroEnd)
                )
            )
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_warehouse_hero_1795578088526),
            contentDescription = stringResource(R.string.cd_hero_banner),
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
            alpha = 0.22f
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFF06322D).copy(alpha = 0.90f),
                            Color(0xFF0D5C54).copy(alpha = 0.72f)
                        )
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "在仓货箱 · 点下方箭头展开商品",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFA7F3E7)
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${stats.totalCrateCount}",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "个箱",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.padding(bottom = 5.dp)
                        )
                    }
                    Text(
                        text = "已扫 ${stats.verifiedCrateCount} · 未扫 ${stats.unverifiedCrateCount}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = Color(0xFFD1FAE5),
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
            }

            Button(
                onClick = onScanClick,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFF59E0B),
                    contentColor = Color(0xFF18201E)
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .height(46.dp)
                    .testTag("hero_scan_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.QrCodeScanner,
                    contentDescription = "扫箱码",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("扫箱码", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }
}
