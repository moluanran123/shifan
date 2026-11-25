package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AllInbox
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MovementType
import com.example.data.WarehouseZone
import com.example.ui.DashboardStats
import com.example.ui.InventoryFilter
import com.example.ui.ScanMode
import com.example.ui.ZoneMetric
import com.example.ui.components.EmptyWarehouseState
import com.example.ui.components.SectionHeader
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalWmsColors

@Composable
fun DashboardScreen(
    stats: DashboardStats,
    crateCount: Int,
    onOpenScanner: (ScanMode) -> Unit,
    onStartNewVerificationRound: () -> Unit,
    onOpenAddProduct: () -> Unit,
    onOpenCrates: () -> Unit,
    onOpenA4Print: () -> Unit,
    onOpenStockAction: (MovementType) -> Unit,
    onJumpToInventory: (InventoryFilter, WarehouseZone?) -> Unit,
    onSeedDemoData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val wmsColors = LocalWmsColors.current
    var showNewRoundConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Atmospheric Hero Inventory & Shift QR Scanner Banner
        item(key = "hero") {
            WarehouseHeroCard(
                stats = stats,
                onScanClick = { onOpenScanner(ScanMode.CHECK_IN) }
            )
        }

        // 2. Shift Handover QR Re-Scan Verification Panel
        item(key = "shift_checkin") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "进仓交接 · 货箱二维码盘点",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "进仓把贴上的二维码重新扫一遍，扫到的自动标记在仓，未扫到的一眼查明是否已被上一班领出。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ShiftStatusCard(
                            title = "本次已在仓",
                            count = stats.verifiedSkuCount,
                            unit = "款已扫到",
                            icon = Icons.Filled.CheckCircle,
                            accentColor = wmsColors.inbound,
                            containerColor = wmsColors.inboundContainer,
                            onClick = { onJumpToInventory(InventoryFilter.VERIFIED, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shift_verified_card")
                        )
                        ShiftStatusCard(
                            title = "未扫到 / 待核",
                            count = stats.unverifiedSkuCount,
                            unit = "款未扫",
                            icon = Icons.Filled.HelpOutline,
                            accentColor = wmsColors.warning,
                            containerColor = if (stats.unverifiedSkuCount > 0) wmsColors.warningContainer else MaterialTheme.colorScheme.surfaceVariant,
                            onClick = { onJumpToInventory(InventoryFilter.UNVERIFIED, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shift_unverified_card")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (stats.totalSkuCount > 0) {
                                    showNewRoundConfirm = true
                                } else {
                                    onOpenScanner(ScanMode.CHECK_IN)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("start_new_round_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("新一轮进仓重扫")
                        }
                        Button(
                            onClick = { onOpenScanner(ScanMode.CHECK_IN) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("continue_scan_round_button")
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("继续扫箱码")
                        }
                    }
                }
            }
        }

        // 3. Quick Warehouse Operations Grid (No Outbound!)
        item(key = "quick_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "仓内快捷作业")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        label = "扫码建档 / 入库",
                        sublabel = "扫商品条形码",
                        icon = Icons.Filled.QrCodeScanner,
                        iconTint = MaterialTheme.colorScheme.primary,
                        iconBg = MaterialTheme.colorScheme.primaryContainer,
                        onClick = { onOpenScanner(ScanMode.REGISTER_INBOUND) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_scan_register")
                    )
                    QuickActionTile(
                        label = "手动入库",
                        sublabel = "补充现有库存",
                        icon = Icons.Filled.SouthWest,
                        iconTint = wmsColors.inbound,
                        iconBg = wmsColors.inboundContainer,
                        onClick = { onOpenStockAction(MovementType.INBOUND) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_manual_inbound")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        label = "修改数量",
                        sublabel = "实盘校准库存",
                        icon = Icons.Filled.Tune,
                        iconTint = wmsColors.stocktake,
                        iconBg = wmsColors.stocktakeContainer,
                        onClick = { onOpenStockAction(MovementType.ADJUST) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_adjust_count")
                    )
                    QuickActionTile(
                        label = "新增商品",
                        sublabel = "手动建档生码",
                        icon = Icons.Filled.AddBox,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        iconBg = MaterialTheme.colorScheme.secondaryContainer,
                        onClick = onOpenAddProduct,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_add_product")
                    )
                }
                QuickActionTile(
                    label = "一箱多品 · 动态混装货箱（$crateCount 个）",
                    sublabel = "活码贴纸永久复用，扫码随时增删箱内多种商品",
                    icon = Icons.Filled.AllInbox,
                    iconTint = Color(0xFFB45309),
                    iconBg = Color(0xFFFEF3C7),
                    onClick = onOpenCrates,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_dynamic_crates")
                )
                QuickActionTile(
                    label = "普通 A4 纸批量打印货箱二维码",
                    sublabel = "整页 12 / 18 格拼版带裁剪线，直接打印或导出 PDF",
                    icon = Icons.Filled.Print,
                    iconTint = MaterialTheme.colorScheme.primary,
                    iconBg = MaterialTheme.colorScheme.primaryContainer,
                    onClick = onOpenA4Print,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_a4_print")
                )
            }
        }

        // Empty State Guide if warehouse has no products yet
        if (stats.totalSkuCount == 0) {
            item(key = "empty_guide") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    EmptyWarehouseState(
                        title = stringResource(R.string.empty_inventory_title),
                        description = stringResource(R.string.empty_inventory_desc),
                        primaryActionLabel = stringResource(R.string.action_add_product),
                        onPrimaryAction = onOpenAddProduct,
                        secondaryActionLabel = stringResource(R.string.action_load_demo),
                        onSecondaryAction = onSeedDemoData
                    )
                }
            }
        } else {
            // 4. Warehouse Zones Distribution
            item(key = "zones_section") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SectionHeader(
                            title = "库区在仓分布",
                            actionLabel = "全部库存",
                            onActionClick = { onJumpToInventory(InventoryFilter.ALL, null) }
                        )
                        stats.zoneMetrics.forEach { metric ->
                            ZoneUtilizationRow(
                                metric = metric,
                                onClick = { onJumpToInventory(InventoryFilter.ALL, metric.zone) }
                            )
                        }
                    }
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(72.dp))
        }
    }

    if (showNewRoundConfirm) {
        AlertDialog(
            onDismissRequest = { showNewRoundConfirm = false },
            title = { Text("开启新一轮进仓重扫？") },
            text = {
                Text("将把当前全部 ${stats.totalSkuCount} 款商品重置为「未扫到」状态，随后直接进入扫码界面。您在仓库里把货箱二维码扫一遍后，就能清楚看到哪些货还在仓内、哪些已被上一班拿走。")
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
            .clip(RoundedCornerShape(24.dp))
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
            alpha = 0.24f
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "超市总仓实时库存",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFA7F3E7)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${stats.totalUnits}",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "件",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.padding(bottom = 5.dp)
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
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("hero_scan_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.QrCodeScanner,
                        contentDescription = "进仓扫码查货",
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("进仓扫码", fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeroStatChip("在库 SKU", "${stats.totalSkuCount} 款", Modifier.weight(1f))
                HeroStatChip("已扫在仓", "${stats.verifiedSkuCount} 款", Modifier.weight(1f))
                HeroStatChip("未扫待核", "${stats.unverifiedSkuCount} 款", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.13f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ShiftStatusCard(
    title: String,
    count: Int,
    unit: String,
    icon: ImageVector,
    accentColor: Color,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.16f),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$count",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = accentColor
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    sublabel: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = iconBg,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ZoneUtilizationRow(
    metric: ZoneMetric,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = metric.zone.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "已扫 ${metric.verifiedCount}/${metric.skuCount}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = if (metric.unverifiedCount > 0) LocalWmsColors.current.warning else MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "${metric.totalUnits} 件",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }
        LinearProgressIndicator(
            progress = { metric.utilization.coerceAtLeast(if (metric.totalUnits > 0) 0.04f else 0f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )
    }
}
