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
import androidx.compose.material.icons.filled.OpenInNew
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BarcodeLookupInfo
import com.example.data.BarcodeLookupService
import com.example.data.MovementType
import com.example.data.ProductEntity
import com.example.data.SupplierEntity
import com.example.data.WarehouseZone
import com.example.ui.ProductPrefill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalWmsColors

private val PRODUCT_OPTIONAL_UNITS = listOf("箱", "袋", "提", "瓶", "件", "盒", "包")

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
    val context = LocalContext.current
    val isEditing = existingProduct != null
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(existingProduct, prefill) {
        mutableStateOf(existingProduct?.name ?: prefill?.name.orEmpty())
    }
    var barcode by remember(existingProduct, prefill) {
        mutableStateOf(existingProduct?.barcode ?: prefill?.barcode.orEmpty())
    }
    var quantityText by remember(existingProduct) {
        mutableStateOf(
            if (existingProduct != null && existingProduct.quantity > 0) existingProduct.quantity.toString() else ""
        )
    }
    var unit by remember(existingProduct) {
        mutableStateOf(existingProduct?.unit.orEmpty())
    }
    var openQrAfterSave by remember(isEditing) { mutableStateOf(!isEditing) }
    var isLookingUpOnline by remember { mutableStateOf(false) }
    var lookupHint by remember(existingProduct, prefill) {
        mutableStateOf(
            if (prefill != null && prefill.name.isNotBlank()) "已自动查到商品名，可直接修改" else null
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
                text = if (isEditing) "编辑商品" else "添加商品",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "只需填写商品名称即可，条码、数量和单位都可不填",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Primary required field: Product Name
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    errorMsg = null
                },
                label = { Text("商品名称*") },
                placeholder = { Text("例如：纯牛奶整箱") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("product_name_input")
            )

            // Optional Barcode + Online Lookup
            OutlinedTextField(
                value = barcode,
                onValueChange = { barcode = it },
                label = { Text("商品条形码（选填）") },
                placeholder = { Text("扫一扫或输入条码自动查商品名") },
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
                    .fillMaxWidth()
                    .testTag("product_barcode_input")
            )

            if (barcode.trim().length >= 6 || lookupHint != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (barcode.trim().length >= 6) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val trimmed = barcode.trim()
                                    if (!isLookingUpOnline) {
                                        isLookingUpOnline = true
                                        lookupHint = "正在联网查商品名..."
                                        onLookupBarcodeOnline(trimmed) { info ->
                                            isLookingUpOnline = false
                                            if (info != null) {
                                                name = info.name
                                                lookupHint = "已从 ${info.sourceLabel} 自动填入"
                                                errorMsg = null
                                            } else {
                                                lookupHint = "暂未收录，可点右侧去中国编码官网核对或手填"
                                            }
                                        }
                                    }
                                },
                                enabled = !isLookingUpOnline,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .testTag("editor_lookup_barcode_button")
                            ) {
                                if (isLookingUpOnline) {
                                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(15.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("联网查商品名", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    BarcodeLookupService.openChinaGdsOfficialLookup(
                                        context = context,
                                        barcode = barcode.trim()
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .testTag("editor_china_gds_button")
                            ) {
                                Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("中国编码查", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                    if (lookupHint != null) {
                        Text(
                            text = lookupHint!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Optional Quantity
            OutlinedTextField(
                value = quantityText,
                onValueChange = { quantityText = it.filter(Char::isDigit) },
                label = { Text("数量（选填）") },
                placeholder = { Text("可不填") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("product_quantity_input")
            )

            // Optional Unit Chips (tap again to deselect)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "单位（选填，点一下选中，再点取消）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PRODUCT_OPTIONAL_UNITS.forEach { u ->
                        val selected = unit == u
                        FilterChip(
                            selected = selected,
                            onClick = { unit = if (selected) "" else u },
                            label = { Text(u) }
                        )
                    }
                }
            }

            // Toggle QR label after save
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "保存后查看 / 打印二维码",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Switch(
                    checked = openQrAfterSave,
                    onCheckedChange = { openQrAfterSave = it }
                )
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
                        if (trimmedName.isEmpty()) {
                            errorMsg = "请输入商品名称"
                            return@Button
                        }
                        val qty = quantityText.toIntOrNull()?.coerceAtLeast(0) ?: 0
                        val autoSku = existingProduct?.sku
                            ?: prefill?.sku.orEmpty().ifBlank { "P-${System.currentTimeMillis() % 100000}" }
                        val entity = ProductEntity(
                            id = existingProduct?.id ?: 0L,
                            sku = autoSku,
                            barcode = barcode.trim(),
                            name = trimmedName,
                            spec = existingProduct?.spec.orEmpty(),
                            category = existingProduct?.category.orEmpty(),
                            zoneCode = existingProduct?.zoneCode ?: WarehouseZone.ZONE_B.name,
                            binLocation = "",
                            quantity = qty,
                            unit = unit,
                            supplierName = "",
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
                    Text(if (isEditing) "保存修改" else "保存商品")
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        text = if (product.isVerifiedInCurrentRound) "本次已在仓" else "未扫到",
                        containerColor = if (product.isVerifiedInCurrentRound) wmsColors.inboundContainer else wmsColors.warningContainer,
                        contentColor = if (product.isVerifiedInCurrentRound) wmsColors.inbound else wmsColors.warning
                    )
                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (product.barcode.isNotBlank()) {
                        Text(
                            text = "条码：${product.barcode}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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

            if (product.quantity > 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "当前数量",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${product.quantity}${product.unit}",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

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
                Text("查看 / 打印商品二维码", fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onStockAction(MovementType.INBOUND) },
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = wmsColors.inbound, contentColor = Color.White)
                ) {
                    Icon(Icons.Filled.SouthWest, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("加数量")
                }
                OutlinedButton(
                    onClick = { onStockAction(MovementType.ADJUST) },
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("改数量")
                }
                OutlinedButton(
                    onClick = onToggleVerified,
                    modifier = Modifier
                        .weight(1.1f)
                        .height(46.dp)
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
            text = { Text("将从仓库中移除「${product.name}」。") },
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
