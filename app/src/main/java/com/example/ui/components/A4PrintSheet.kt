package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CrateWithItems
import com.example.data.ProductEntity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.A4LabelGrid
import com.example.util.A4PdfPrintHelper
import com.example.util.A4PrintableLabel
import com.example.util.PrintLabelEntry

private enum class A4LabelSourceTab(val title: String) {
    PRODUCTS("单品标签"),
    CRATES("动态混装箱码")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun A4PrintSheet(
    products: List<ProductEntity>,
    crates: List<CrateWithItems>,
    preselectedProduct: ProductEntity?,
    preselectedCrate: CrateWithItems?,
    startWithCrates: Boolean = false,
    onCreateBlankCrates: (Int) -> Unit,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTab by remember(preselectedProduct, preselectedCrate, startWithCrates) {
        mutableStateOf(
            if (startWithCrates || preselectedCrate != null) A4LabelSourceTab.CRATES else A4LabelSourceTab.PRODUCTS
        )
    }
    var selectedGrid by remember { mutableStateOf(A4LabelGrid.GRID_3X4) }

    val productCounts = remember(products, preselectedProduct) {
        mutableStateMapOf<Long, Int>().apply {
            if (preselectedProduct != null) {
                put(preselectedProduct.id, selectedGrid.perPage)
            } else {
                products.forEach { put(it.id, 1) }
            }
        }
    }

    val crateCounts = remember(crates, preselectedCrate) {
        mutableStateMapOf<Long, Int>().apply {
            if (preselectedCrate != null) {
                put(preselectedCrate.crate.id, 2)
            } else {
                crates.forEach { put(it.crate.id, 1) }
            }
        }
    }

    val selectedEntries: List<PrintLabelEntry> = when (selectedTab) {
        A4LabelSourceTab.PRODUCTS -> products.mapNotNull { prod ->
            val count = productCounts[prod.id] ?: 0
            if (count > 0) PrintLabelEntry(A4PrintableLabel.fromProduct(prod), count) else null
        }
        A4LabelSourceTab.CRATES -> crates.mapNotNull { crateItem ->
            val count = crateCounts[crateItem.crate.id] ?: 0
            if (count > 0) PrintLabelEntry(A4PrintableLabel.fromCrate(crateItem), count) else null
        }
    }

    val totalLabels = selectedEntries.sumOf { it.copies }
    val totalPages = if (totalLabels == 0) 0 else (totalLabels + selectedGrid.perPage - 1) / selectedGrid.perPage

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Print,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "普通 A4 纸批量拼版打印",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "自带虚线裁剪框与活码二维码，普通办公打印机可直接打印",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Label Source Switcher (Products vs Dynamic Multi-Item Crates)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                A4LabelSourceTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = {
                            val countLabel = if (tab == A4LabelSourceTab.PRODUCTS) products.size else crates.size
                            Text("${tab.title} ($countLabel)")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("a4_source_${tab.name.lowercase()}")
                    )
                }
            }

            // Grid density selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                A4LabelGrid.entries.forEach { grid ->
                    FilterChip(
                        selected = selectedGrid == grid,
                        onClick = { selectedGrid = grid },
                        label = { Text(grid.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("a4_grid_${grid.name.lowercase()}")
                    )
                }
            }

            // Selection controls & page summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "共 $totalLabels 张 · 需 $totalPages 页 A4",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Row {
                    if (selectedTab == A4LabelSourceTab.CRATES) {
                        TextButton(onClick = { onCreateBlankCrates(6) }) {
                            Text("+6个空箱码")
                        }
                    }
                    TextButton(
                        onClick = {
                            if (selectedTab == A4LabelSourceTab.PRODUCTS) {
                                products.forEach { productCounts[it.id] = 1 }
                            } else {
                                crates.forEach { crateCounts[it.crate.id] = 1 }
                            }
                        }
                    ) {
                        Text("全选")
                    }
                    TextButton(
                        onClick = {
                            if (selectedTab == A4LabelSourceTab.PRODUCTS) {
                                productCounts.clear()
                            } else {
                                crateCounts.clear()
                            }
                        }
                    ) {
                        Text("清空")
                    }
                }
            }

            HorizontalDivider()

            when (selectedTab) {
                A4LabelSourceTab.PRODUCTS -> {
                    if (products.isEmpty()) {
                        Text(
                            text = "仓库中暂无商品，请先扫码或手动录入商品后再打印单品标签。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 18.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(products, key = { it.id }) { prod ->
                                val count = productCounts[prod.id] ?: 0
                                val qtyDesc = if (prod.quantity > 0) "数量 ${prod.quantity}${prod.unit}" else "单品二维码"
                                A4SelectableRow(
                                    title = prod.name,
                                    subtitle = qtyDesc,
                                    count = count,
                                    onCountChange = { next -> productCounts[prod.id] = next }
                                )
                            }
                        }
                    }
                }
                A4LabelSourceTab.CRATES -> {
                    if (crates.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "还没有货箱码。可先一键生成 6 个空白箱码（1号箱~6号箱），印出来贴在箱子上，装货时扫码填商品名即可！",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(onClick = { onCreateBlankCrates(6) }) {
                                Text("一键生成 6 个空白箱码")
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(crates, key = { it.crate.id }) { crateItem ->
                                val count = crateCounts[crateItem.crate.id] ?: 0
                                val desc = if (crateItem.items.isEmpty()) {
                                    "空箱（扫码可加商品）"
                                } else {
                                    "箱内 ${crateItem.items.size} 种商品"
                                }
                                A4SelectableRow(
                                    title = crateItem.crate.code,
                                    subtitle = desc,
                                    count = count,
                                    onCountChange = { next -> crateCounts[crateItem.crate.id] = next }
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        A4PdfPrintHelper.shareA4Pdf(context, selectedEntries, selectedGrid)
                            .onFailure { err -> onFeedback("导出 PDF 失败：${err.message}") }
                    },
                    enabled = totalLabels > 0,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("a4_share_pdf_button")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("导出 PDF 分享")
                }
                Button(
                    onClick = {
                        A4PdfPrintHelper.printA4Pdf(context, selectedEntries, selectedGrid)
                            .onFailure { err -> onFeedback("启动打印失败：${err.message}") }
                    },
                    enabled = totalLabels > 0,
                    modifier = Modifier
                        .weight(1.1f)
                        .height(48.dp)
                        .testTag("a4_direct_print_button")
                ) {
                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("直接打印 A4", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun A4SelectableRow(
    title: String,
    subtitle: String,
    count: Int,
    onCountChange: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (count > 0) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = count > 0,
                onCheckedChange = { checked -> onCountChange(if (checked) 1 else 0) }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onCountChange((count - 1).coerceAtLeast(0)) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = "减少份数", modifier = Modifier.size(18.dp))
                }
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                IconButton(
                    onClick = { onCountChange((count + 1).coerceAtMost(99)) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "增加份数", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
