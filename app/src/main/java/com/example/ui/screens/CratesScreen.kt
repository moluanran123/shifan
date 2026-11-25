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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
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
import com.example.data.CrateWithItems
import com.example.ui.InventoryFilter
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalWmsColors

@Composable
fun CratesScreen(
    crates: List<CrateWithItems>,
    onCreateCrate: () -> Unit,
    onCreateBlankCrates: (Int) -> Unit,
    onEditCrate: (CrateWithItems) -> Unit,
    onOpenCrateQr: (CrateWithItems) -> Unit,
    onToggleCrateVerified: (CrateWithItems) -> Unit,
    onOpenA4PrintCrates: () -> Unit,
    onOpenScanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val wmsColors = LocalWmsColors.current
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(InventoryFilter.ALL) }

    val filtered = remember(crates, searchQuery, filter) {
        val q = searchQuery.trim().lowercase()
        crates.filter { item ->
            val matchesFilter = when (filter) {
                InventoryFilter.ALL -> true
                InventoryFilter.VERIFIED -> item.crate.isVerifiedInCurrentRound
                InventoryFilter.UNVERIFIED -> !item.crate.isVerifiedInCurrentRound
            }
            val matchesQuery = if (q.isEmpty()) true else {
                item.crate.code.lowercase().contains(q) ||
                    item.crate.title.lowercase().contains(q) ||
                    item.crate.binLocation.lowercase().contains(q) ||
                    item.items.any { it.itemName.lowercase().contains(q) }
            }
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Dynamic reusable QR explanation banner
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
                            text = "一箱多品 · 动态活码永久复用",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "打印出来的箱码不是定死的！一个箱子里可放多种商品，换货或数量变化时，用手机扫一下贴在箱上的二维码就能直接编辑里面的货品，不用撕贴纸重打。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onCreateCrate,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("crates_create_button")
                        ) {
                            Icon(Icons.Filled.AddBox, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("新建混装货箱")
                        }
                        OutlinedButton(
                            onClick = onOpenA4PrintCrates,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("crates_a4_print_button")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("A4 打印箱码")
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
                            Text("一键生成 6 个空白可复用箱码")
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
                placeholder = { Text("搜箱号（如 BOX-001）、箱名或箱内任意商品名") },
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

        // Verification status filter chips
        item(key = "crates_filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            text = if (crates.isEmpty()) "暂无混装货箱" else "没有匹配的货箱",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "可点击「新建混装货箱」往一个箱子里录入多种商品，或先「一键生成 6 个空白可复用箱码」用 A4 纸打印贴箱，装货时扫码编辑。",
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
                    verifiedColor = wmsColors.inbound,
                    verifiedBg = wmsColors.inboundContainer,
                    unverifiedColor = wmsColors.warning,
                    unverifiedBg = wmsColors.warningContainer,
                    onEdit = { onEditCrate(crateWithItems) },
                    onOpenQr = { onOpenCrateQr(crateWithItems) },
                    onToggleVerified = { onToggleCrateVerified(crateWithItems) }
                )
            }
        }

        item(key = "crates_bottom_spacer") {
            Spacer(modifier = Modifier.height(80.dp))
        }
    }
}

@Composable
private fun CrateCard(
    crateWithItems: CrateWithItems,
    verifiedColor: Color,
    verifiedBg: Color,
    unverifiedColor: Color,
    unverifiedBg: Color,
    onEdit: () -> Unit,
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
            // Top badges & code
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = crate.code,
                        containerColor = Color(0xFFFEF3C7),
                        contentColor = Color(0xFF92400E),
                        monospace = true
                    )
                    StatusPill(
                        text = "${crate.zone.shortTitle} · ${crate.binLocation}",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        monospace = true
                    )
                }
                StatusPill(
                    text = if (crate.isVerifiedInCurrentRound) "本次已在仓" else "未扫到",
                    containerColor = if (crate.isVerifiedInCurrentRound) verifiedBg else unverifiedBg,
                    contentColor = if (crate.isVerifiedInCurrentRound) verifiedColor else unverifiedColor
                )
            }

            // Crate title & item summary
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = crate.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (crateWithItems.items.isEmpty()) {
                        "当前为空箱 · 点击或扫码随时添加多种商品"
                    } else {
                        "箱内共 ${crateWithItems.items.size} 种商品 · 合计 ${crateWithItems.totalUnits} 件"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        crateWithItems.items.take(4).forEach { line ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = line.itemName + if (line.spec.isNotBlank()) "（${line.spec}）" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "×${line.quantity}${line.unit}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (crateWithItems.items.size > 4) {
                            Text(
                                text = "… 还有 ${crateWithItems.items.size - 4} 种商品，点击编辑查看全部",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(42.dp)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("编辑箱内货品", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onOpenQr,
                    modifier = Modifier
                        .weight(0.9f)
                        .height(42.dp)
                ) {
                    Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("箱码", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onToggleVerified,
                    modifier = Modifier
                        .weight(0.9f)
                        .height(42.dp)
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (crate.isVerifiedInCurrentRound) "标未扫" else "标在仓",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}
