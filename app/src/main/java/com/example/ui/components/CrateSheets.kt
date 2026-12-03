package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CrateEntity
import com.example.data.CrateItemEntity
import com.example.data.CrateWithItems
import com.example.data.ProductEntity
import com.example.data.WarehouseEntity
import com.example.data.WarehouseZone
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.QrCodeHelper

private val OPTIONAL_UNITS = listOf("件", "盒", "瓶", "包", "袋", "箱")

private data class EditableCrateLine(
    val key: Long,
    val productId: Long?,
    val name: String,
    val quantity: Int, // 0 means optional / not specified
    val unit: String   // "" means optional / not specified
)

private fun normalizeBoxCode(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.all(Char::isDigit)) "${trimmed}号箱" else trimmed
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CrateEditorSheet(
    existingCrate: CrateWithItems?,
    prefillCode: String?,
    catalogProducts: List<ProductEntity>,
    warehouses: List<WarehouseEntity> = emptyList(),
    defaultWarehouseId: Long = 1L,
    onDismiss: () -> Unit,
    onSave: (CrateEntity, List<CrateItemEntity>, Boolean) -> Unit,
    onDelete: ((CrateEntity) -> Unit)? = null
) {
    val isEditing = existingCrate != null
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var boxCodeInput by remember(existingCrate, prefillCode) {
        mutableStateOf(
            existingCrate?.crate?.code
                ?: prefillCode?.takeIf { it.isNotBlank() }
                ?: "1号箱"
        )
    }
    var selectedWarehouseId by remember(existingCrate, defaultWarehouseId) {
        mutableStateOf(
            existingCrate?.crate?.warehouseId
                ?: warehouses.firstOrNull { it.id == defaultWarehouseId }?.id
                ?: warehouses.firstOrNull()?.id
                ?: defaultWarehouseId
        )
    }

    var nextLineKey by remember { mutableStateOf(1000L) }
    val lines = remember(existingCrate, prefillCode) {
        mutableStateListOf<EditableCrateLine>().apply {
            existingCrate?.items?.forEachIndexed { idx, item ->
                add(
                    EditableCrateLine(
                        key = idx.toLong() + 1L,
                        productId = item.productId,
                        name = item.itemName,
                        quantity = item.quantity,
                        unit = item.unit
                    )
                )
            }
        }
    }

    var itemNameInput by remember { mutableStateOf("") }
    var itemQtyInput by remember { mutableStateOf("") }   // optional!
    var itemUnitInput by remember { mutableStateOf("") }  // optional!
    var openQrAfterSave by remember(isEditing) { mutableStateOf(!isEditing) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    fun addCatalogProduct(prod: ProductEntity) {
        val existingIdx = lines.indexOfFirst {
            (it.productId != null && it.productId == prod.id) || it.name == prod.name
        }
        if (existingIdx >= 0) {
            val old = lines[existingIdx]
            val nextQty = if (old.quantity <= 0) 2 else (old.quantity + 1).coerceAtMost(9999)
            lines[existingIdx] = old.copy(quantity = nextQty)
        } else {
            nextLineKey += 1
            lines.add(
                EditableCrateLine(
                    key = nextLineKey,
                    productId = prod.id,
                    name = prod.name,
                    quantity = 0,
                    unit = prod.unit
                )
            )
        }
    }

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
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isEditing) "编辑 ${existingCrate!!.crate.code}" else "新建货箱",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "只需填箱号和箱内商品名称，数量和单位不填也可以",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isEditing && onDelete != null) {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "删除此货箱",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Simple Box Number Input (only editable when creating, or shows as badge when editing)
            if (!isEditing) {
                OutlinedTextField(
                    value = boxCodeInput,
                    onValueChange = {
                        boxCodeInput = it
                        errorMsg = null
                    },
                    label = { Text("几号箱*") },
                    placeholder = { Text("输入数字如 6，自动生成 6号箱") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("crate_code_input")
                )
            }

            // Warehouse Selector when multiple warehouses exist
            if (warehouses.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "所属仓库",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        warehouses.forEach { wh ->
                            FilterChip(
                                selected = selectedWarehouseId == wh.id,
                                onClick = { selectedWarehouseId = wh.id },
                                label = { Text("${wh.name} (${wh.cols}×${wh.rows})") }
                            )
                        }
                    }
                }
            }

            // Add Item Section (Super Simple: Name required, Qty & Unit optional)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "添加商品进箱",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = itemNameInput,
                            onValueChange = { itemNameInput = it },
                            label = { Text("商品名称*") },
                            placeholder = { Text("如：矿泉水") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.7f)
                                .testTag("crate_custom_item_name")
                        )
                        OutlinedTextField(
                            value = itemQtyInput,
                            onValueChange = { itemQtyInput = it.filter(Char::isDigit) },
                            label = { Text("数量") },
                            placeholder = { Text("选填") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.85f)
                        )
                    }

                    // Optional Unit chips (tap again to unselect!)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "单位（选填，不选也可以）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OPTIONAL_UNITS.forEach { u ->
                                val selected = itemUnitInput == u
                                FilterChip(
                                    selected = selected,
                                    onClick = { itemUnitInput = if (selected) "" else u },
                                    label = { Text(u) }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val trimmed = itemNameInput.trim()
                            val qty = itemQtyInput.toIntOrNull()?.coerceAtLeast(0) ?: 0
                            if (trimmed.isNotEmpty()) {
                                nextLineKey += 1
                                lines.add(
                                    EditableCrateLine(
                                        key = nextLineKey,
                                        productId = null,
                                        name = trimmed,
                                        quantity = qty,
                                        unit = itemUnitInput
                                    )
                                )
                                itemNameInput = ""
                                itemQtyInput = ""
                                itemUnitInput = ""
                            }
                        },
                        enabled = itemNameInput.trim().isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("crate_add_custom_item_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("加入此箱", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Quick pick from existing products
            if (catalogProducts.isNotEmpty()) {
                Text(
                    text = "或点选已有商品快速加入",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    catalogProducts.take(10).forEach { prod ->
                        FilterChip(
                            selected = lines.any { it.name == prod.name },
                            onClick = { addCatalogProduct(prod) },
                            leadingIcon = {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            label = {
                                Text(prod.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        )
                    }
                }
            }

            HorizontalDivider()

            // Current Items inside this crate
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "箱内商品（共 ${lines.size} 种）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (lines.isNotEmpty()) {
                    TextButton(
                        onClick = { lines.clear() },
                        modifier = Modifier.testTag("crate_clear_items_button")
                    ) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("清空换货")
                    }
                }
            }

            if (lines.isEmpty()) {
                Text(
                    text = "当前为空箱（也可以先保存打印箱号二维码，装货时再扫码添加商品）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    lines.forEachIndexed { index, item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (item.quantity > 0) {
                                    IconButton(
                                        onClick = {
                                            lines[index] = item.copy(quantity = (item.quantity - 1).coerceAtLeast(0))
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Filled.Remove, contentDescription = "减少数量", modifier = Modifier.size(16.dp))
                                    }
                                    Text(
                                        text = "${item.quantity}${item.unit}",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    IconButton(
                                        onClick = {
                                            lines[index] = item.copy(quantity = (item.quantity + 1).coerceAtMost(9999))
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = "增加数量", modifier = Modifier.size(16.dp))
                                    }
                                } else {
                                    IconButton(
                                        onClick = { lines[index] = item.copy(quantity = 1) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = "添加数量", modifier = Modifier.size(16.dp))
                                    }
                                }
                                IconButton(
                                    onClick = { lines.removeAt(index) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = "移除商品",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Toggle open QR sticker after save
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "保存后查看 / 打印箱号二维码",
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
                        val finalCode = if (isEditing) {
                            existingCrate!!.crate.code
                        } else {
                            normalizeBoxCode(boxCodeInput)
                        }
                        if (finalCode.isEmpty()) {
                            errorMsg = "请填写几号箱（例如输入 6）"
                            return@Button
                        }
                        // Also auto-include any item typed in the input box that user forgot to tap "加入此箱" on!
                        val pendingName = itemNameInput.trim()
                        val allLines = if (pendingName.isNotEmpty()) {
                            lines + EditableCrateLine(
                                key = nextLineKey + 1,
                                productId = null,
                                name = pendingName,
                                quantity = itemQtyInput.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                unit = itemUnitInput
                            )
                        } else {
                            lines.toList()
                        }

                        val warehouseChanged = existingCrate != null &&
                            existingCrate.crate.warehouseId != selectedWarehouseId
                        val entity = CrateEntity(
                            id = existingCrate?.crate?.id ?: 0L,
                            code = finalCode,
                            title = finalCode,
                            zoneCode = WarehouseZone.ZONE_B.name,
                            binLocation = "",
                            note = "",
                            isVerifiedInCurrentRound = true,
                            lastVerifiedAtMillis = System.currentTimeMillis(),
                            warehouseId = selectedWarehouseId,
                            posX = if (warehouseChanged) -1 else (existingCrate?.crate?.posX ?: -1),
                            posY = if (warehouseChanged) -1 else (existingCrate?.crate?.posY ?: -1),
                            posZ = if (warehouseChanged) -1 else (existingCrate?.crate?.posZ ?: -1)
                        )
                        val itemEntities = allLines.map { line ->
                            CrateItemEntity(
                                id = 0L,
                                crateId = entity.id,
                                productId = line.productId,
                                itemName = line.name,
                                spec = "",
                                quantity = line.quantity,
                                unit = line.unit
                            )
                        }
                        onSave(entity, itemEntities, openQrAfterSave)
                    },
                    modifier = Modifier
                        .weight(1.5f)
                        .height(48.dp)
                        .testTag("crate_save_button")
                ) {
                    Text(if (isEditing) "保存修改" else "保存货箱")
                }
            }
        }
    }

    if (showDeleteConfirm && existingCrate != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认删除 ${existingCrate.crate.code}？") },
            text = { Text("将同时清空该货箱内的全部商品记录。") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existingCrate.crate)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("确认删除")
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrateQrLabelSheet(
    crateWithItems: CrateWithItems,
    onEditCrate: (CrateWithItems) -> Unit,
    onOpenA4Print: (CrateWithItems) -> Unit,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val crate = crateWithItems.crate
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val qrPayload = remember(crate.code) { QrCodeHelper.buildDynamicCrateQrPayload(crate.code) }
    val qrBitmap = remember(qrPayload) { QrCodeHelper.generateQrBitmap(qrPayload, 520) }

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
            // Clean Sticker Preview Card: ONLY big box number + QR code!
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(20.dp)
                    ),
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                shadowElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = crate.code,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "${crate.code} 二维码",
                            modifier = Modifier
                                .size(220.dp)
                                .padding(4.dp),
                            contentScale = ContentScale.Fit
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "扫码查看或随时编辑箱内商品",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF525E5A),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 14.dp)
                    )
                }
            }

            Button(
                onClick = { onEditCrate(crateWithItems) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("crate_qr_edit_contents_button")
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("编辑箱内商品", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = { onOpenA4Print(crateWithItems) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("crate_qr_a4_print_button")
            ) {
                Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("用普通 A4 纸拼版打印")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        QrCodeHelper.saveDynamicCrateStickerToGallery(context, crateWithItems)
                            .onSuccess(onFeedback)
                            .onFailure { err -> onFeedback("保存失败：${err.message}") }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("存相册")
                }
                OutlinedButton(
                    onClick = {
                        QrCodeHelper.shareDynamicCrateStickerImage(context, crateWithItems)
                            .onFailure { err -> onFeedback("分享失败：${err.message}") }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("分享单张")
                }
            }
        }
    }
}
