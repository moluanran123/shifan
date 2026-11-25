package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BarcodeLookupInfo
import com.example.data.MovementType
import com.example.data.ProductEntity
import com.example.data.SupplierEntity
import com.example.data.WarehouseZone
import com.example.ui.ProductPrefill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalWmsColors

private val DEFAULT_CATEGORIES = listOf("生鲜乳品", "粮油副食", "酒水饮料", "休闲零食", "日化百货", "冷冻速食")
private val DEFAULT_UNITS = listOf("箱", "袋", "提", "瓶", "件", "包")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProductEditorSheet(
    existingProduct: ProductEntity?,
    prefill: ProductPrefill?,
    suppliers: List<SupplierEntity>,
    onScanBarcodeRequested: () -> Unit,
    onLookupBarcodeOnline: (String, (BarcodeLookupInfo?) -> Unit) -> Unit = { _, cb -> cb(null) },
    onDismiss: () -> Unit,
    onSave: (ProductEntity, Boolean) -> Unit
) {
    val isEditing = existingProduct != null
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(existingProduct, prefill) {
        mutableStateOf(existingProduct?.name ?: prefill?.name.orEmpty())
    }
    var sku by remember(existingProduct, prefill) {
        mutableStateOf(existingProduct?.sku ?: prefill?.sku.orEmpty().ifBlank { "SKU-1001" })
    }
    var barcode by remember(existingProduct, prefill) {
        mutableStateOf(existingProduct?.barcode ?: prefill?.barcode.orEmpty())
    }
    var spec by remember(existingProduct, prefill) {
        mutableStateOf(existingProduct?.spec ?: prefill?.spec.orEmpty())
    }
    var category by remember(existingProduct, prefill) {
        mutableStateOf(
            existingProduct?.category
                ?: prefill?.category?.takeIf { it in DEFAULT_CATEGORIES }
                ?: DEFAULT_CATEGORIES.first()
        )
    }
    var selectedZone by remember(existingProduct, prefill) {
        mutableStateOf(existingProduct?.zone ?: prefill?.zone ?: WarehouseZone.ZONE_B)
    }
    var binLocation by remember(existingProduct, prefill) {
        val defaultPrefix = (prefill?.zone ?: WarehouseZone.ZONE_B).shortTitle.first()
        mutableStateOf(
            existingProduct?.binLocation
                ?: prefill?.binLocation.orEmpty().ifBlank { "${defaultPrefix}01-01" }
        )
    }
    var quantityText by remember(existingProduct) {
        mutableStateOf((existingProduct?.quantity ?: 10).toString())
    }
    var unit by remember(existingProduct, prefill) {
        mutableStateOf(existingProduct?.unit ?: prefill?.unit.orEmpty().ifBlank { "箱" })
    }
    var supplierName by remember(existingProduct) {
        mutableStateOf(existingProduct?.supplierName ?: suppliers.firstOrNull()?.name.orEmpty())
    }
    var openQrAfterSave by remember(isEditing) { mutableStateOf(!isEditing) }
    var isLookingUpOnline by remember { mutableStateOf(false) }
    var lookupHint by remember(existingProduct, prefill) {
        mutableStateOf(
            if (prefill != null && prefill.name.isNotBlank()) "已通过免费公开条码库自动填充，可按需修改" else null
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isEditing) "编辑商品档案" else "新增商品入仓建档",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Barcode & SKU Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text("商品条形码") },
                    placeholder = { Text("EAN-13 / 条码") },
                    trailingIcon = {
                        IconButton(onClick = onScanBarcodeRequested) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = "扫描商品条形码",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("product_barcode_input")
                )
                OutlinedTextField(
                    value = sku,
                    onValueChange = { sku = it },
                    label = { Text("SKU 编码*") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("product_sku_input")
                )
            }

            // Online free barcode database lookup bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        val trimmed = barcode.trim()
                        if (trimmed.length >= 6 && !isLookingUpOnline) {
                            isLookingUpOnline = true
                            lookupHint = "正在查询免费条码库..."
                            onLookupBarcodeOnline(trimmed) { info ->
                                isLookingUpOnline = false
                                if (info != null) {
                                    name = info.name
                                    if (info.spec.isNotBlank()) spec = info.spec
                                    if (info.category in DEFAULT_CATEGORIES) category = info.category
                                    selectedZone = info.suggestedZone
                                    if (binLocation.length >= 2 && binLocation[0].isLetter()) {
                                        binLocation = info.suggestedZone.shortTitle.first() + binLocation.drop(1)
                                    }
                                    lookupHint = "已从 ${info.sourceLabel} 自动填入商品名"
                                    errorMsg = null
                                } else {
                                    lookupHint = "免费库暂未收录该条码，请手动输入商品名"
                                }
                            }
                        }
                    },
                    enabled = barcode.trim().length >= 6 && !isLookingUpOnline,
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("editor_lookup_barcode_button")
                ) {
                    if (isLookingUpOnline) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Public,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("联网查商品名", style = MaterialTheme.typography.labelMedium)
                }
                if (lookupHint != null) {
                    Text(
                        text = lookupHint!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    errorMsg = null
                },
                label = { Text("商品名称*") },
                placeholder = { Text("例如：纯牛奶利乐砖整箱") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("product_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = spec,
                    onValueChange = { spec = it },
                    label = { Text("规格包装") },
                    placeholder = { Text("250ml×16盒") },
                    singleLine = true,
                    modifier = Modifier.weight(1.3f)
                )
                OutlinedTextField(
                    value = binLocation,
                    onValueChange = { binLocation = it.uppercase() },
                    label = { Text("货位编号*") },
                    placeholder = { Text("A01-02") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("product_bin_input")
                )
            }

            // Warehouse Zone selector
            Text("所属库区", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WarehouseZone.entries.forEach { zone ->
                    FilterChip(
                        selected = selectedZone == zone,
                        onClick = {
                            selectedZone = zone
                            if (binLocation.length >= 2 && binLocation[0].isLetter()) {
                                binLocation = zone.shortTitle.first() + binLocation.drop(1)
                            }
                        },
                        label = { Text(zone.title) }
                    )
                }
            }

            // Category selector
            Text("商品品类", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DEFAULT_CATEGORIES.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) }
                    )
                }
            }

            // Stock & Supplier Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { quantityText = it.filter(Char::isDigit) },
                    label = { Text(if (isEditing) "当前库存数量*" else "入库数量*") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("product_quantity_input")
                )
                OutlinedTextField(
                    value = supplierName,
                    onValueChange = { supplierName = it },
                    label = { Text("供应商名称") },
                    placeholder = { Text("可选") },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DEFAULT_UNITS.forEach { u ->
                    FilterChip(
                        selected = unit == u,
                        onClick = { unit = u },
                        label = { Text("单位：$u") }
                    )
                }
            }

            if (suppliers.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    suppliers.take(6).forEach { sup ->
                        FilterChip(
                            selected = supplierName == sup.name,
                            onClick = { supplierName = sup.name },
                            label = { Text(sup.name) }
                        )
                    }
                }
            }

            // Auto-generate QR crate label toggle
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "保存后立即生成货箱二维码标签",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "贴在货箱上，后续进仓扫码即知箱内货品与在仓状态",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = openQrAfterSave,
                        onCheckedChange = { openQrAfterSave = it }
                    )
                }
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("取消")
                }
                Button(
                    onClick = {
                        val trimmedName = name.trim()
                        val trimmedSku = sku.trim()
                        val qty = quantityText.toIntOrNull()
                        if (trimmedName.isEmpty()) {
                            errorMsg = "请输入商品名称"
                            return@Button
                        }
                        if (trimmedSku.isEmpty()) {
                            errorMsg = "请输入 SKU 编码"
                            return@Button
                        }
                        if (qty == null || qty < 0) {
                            errorMsg = "请输入有效的库存数量"
                            return@Button
                        }
                        val entity = ProductEntity(
                            id = existingProduct?.id ?: 0L,
                            sku = trimmedSku,
                            barcode = barcode.trim(),
                            name = trimmedName,
                            spec = spec.trim(),
                            category = category,
                            zoneCode = selectedZone.name,
                            binLocation = binLocation.trim().ifBlank { "${selectedZone.shortTitle.first()}01-01" },
                            quantity = qty,
                            unit = unit,
                            supplierName = supplierName.trim(),
                            isVerifiedInCurrentRound = existingProduct?.isVerifiedInCurrentRound ?: true,
                            lastVerifiedAtMillis = existingProduct?.lastVerifiedAtMillis ?: System.currentTimeMillis()
                        )
                        onSave(entity, openQrAfterSave)
                    },
                    modifier = Modifier
                        .weight(1.5f)
                        .height(48.dp)
                        .testTag("product_save_button")
                ) {
                    Text(if (isEditing) "保存修改" else "确认录入仓库")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductDetailSheet(
    product: ProductEntity,
    onDismiss: () -> Unit,
    onStockAction: (MovementType) -> Unit,
    onToggleVerified: () -> Unit,
    onOpenQrLabel: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val wmsColors = LocalWmsColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showDeleteConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(
                            text = "${product.zone.title} · ${product.binLocation}",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            monospace = true
                        )
                        StatusPill(
                            text = if (product.isVerifiedInCurrentRound) "本次已在仓" else "未扫到",
                            containerColor = if (product.isVerifiedInCurrentRound) wmsColors.inboundContainer else wmsColors.warningContainer,
                            contentColor = if (product.isVerifiedInCurrentRound) wmsColors.inbound else wmsColors.warning
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${product.spec.ifBlank { "标准规格" }} · ${product.category}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("detail_edit_button")) {
                        Icon(Icons.Filled.Edit, contentDescription = "编辑商品")
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("detail_delete_button")
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "移出商品",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Key Metrics Panel
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    DetailMetric("实时库存", "${product.quantity} ${product.unit}", MaterialTheme.colorScheme.primary)
                    DetailMetric("所在货位", product.binLocation, MaterialTheme.colorScheme.onSurface)
                    DetailMetric(
                        "本轮巡检",
                        if (product.isVerifiedInCurrentRound) "已在仓" else "未扫到",
                        if (product.isVerifiedInCurrentRound) wmsColors.inbound else wmsColors.warning
                    )
                }
            }

            // Metadata Rows
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailInfoRow("SKU 编码", product.sku, mono = true)
                DetailInfoRow("商品条形码", product.barcode.ifBlank { "未录入" }, mono = true)
                DetailInfoRow("供应商", product.supplierName.ifBlank { "未指定" })
            }

            // Primary Crate QR Sticker Button
            Button(
                onClick = onOpenQrLabel,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("detail_qr_label_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Icon(Icons.Filled.QrCode2, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("生成 / 打印货箱二维码标签", fontWeight = FontWeight.Bold)
            }

            // Stock Actions: Inbound / Adjust / Mark Verified (NO Outbound)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onStockAction(MovementType.INBOUND) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = wmsColors.inbound, contentColor = Color.White)
                ) {
                    Icon(Icons.Filled.SouthWest, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("入库")
                }
                OutlinedButton(
                    onClick = { onStockAction(MovementType.ADJUST) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("改数量")
                }
                OutlinedButton(
                    onClick = onToggleVerified,
                    modifier = Modifier
                        .weight(1.1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (product.isVerifiedInCurrentRound) "标未扫" else "标在仓")
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认移出商品？") },
            text = { Text("将从仓库台账中移除「${product.name}」（SKU: ${product.sku}）。") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("确认移出")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun DetailMetric(
    label: String,
    value: String,
    color: Color
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = color
        )
    }
}

@Composable
private fun DetailInfoRow(
    label: String,
    value: String,
    mono: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium
                )
            } else {
                MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
            },
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
