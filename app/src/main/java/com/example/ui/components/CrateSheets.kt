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
import androidx.compose.material.icons.filled.Inventory2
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CrateEntity
import com.example.data.CrateItemEntity
import com.example.data.CrateWithItems
import com.example.data.ProductEntity
import com.example.data.WarehouseZone
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.QrCodeHelper

private val CRATE_ITEM_UNITS = listOf("件", "盒", "瓶", "包", "袋", "箱")

private data class EditableCrateLine(
    val key: Long,
    val productId: Long?,
    val name: String,
    val spec: String,
    val quantity: Int,
    val unit: String
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CrateEditorSheet(
    existingCrate: CrateWithItems?,
    prefillCode: String?,
    catalogProducts: List<ProductEntity>,
    onDismiss: () -> Unit,
    onSave: (CrateEntity, List<CrateItemEntity>, Boolean) -> Unit,
    onDelete: ((CrateEntity) -> Unit)? = null
) {
    val isEditing = existingCrate != null
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var code by remember(existingCrate, prefillCode) {
        mutableStateOf(
            existingCrate?.crate?.code
                ?: prefillCode?.takeIf { it.isNotBlank() }
                ?: "BOX-001"
        )
    }
    var title by remember(existingCrate, prefillCode) {
        mutableStateOf(
            existingCrate?.crate?.title
                ?: "${prefillCode ?: "BOX-001"} 混装周转箱"
        )
    }
    var selectedZone by remember(existingCrate) {
        mutableStateOf(existingCrate?.crate?.zone ?: WarehouseZone.ZONE_B)
    }
    var binLocation by remember(existingCrate) {
        mutableStateOf(existingCrate?.crate?.binLocation ?: "B01-01")
    }
    var note by remember(existingCrate) {
        mutableStateOf(existingCrate?.crate?.note.orEmpty())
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
                        spec = item.spec,
                        quantity = item.quantity,
                        unit = item.unit
                    )
                )
            }
        }
    }

    var customItemName by remember { mutableStateOf("") }
    var customItemQty by remember { mutableStateOf("1") }
    var customItemUnit by remember { mutableStateOf("件") }
    var productPickerFilter by remember { mutableStateOf("") }
    var openQrAfterSave by remember(isEditing) { mutableStateOf(!isEditing) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val matchingCatalog = remember(catalogProducts, productPickerFilter) {
        val q = productPickerFilter.trim().lowercase()
        val source = if (q.isEmpty()) catalogProducts else catalogProducts.filter {
            it.name.lowercase().contains(q) || it.sku.lowercase().contains(q)
        }
        source.take(10)
    }

    fun addOrIncrementCatalogProduct(prod: ProductEntity) {
        val existingIdx = lines.indexOfFirst {
            (it.productId != null && it.productId == prod.id) || it.name == prod.name
        }
        if (existingIdx >= 0) {
            val old = lines[existingIdx]
            lines[existingIdx] = old.copy(quantity = (old.quantity + 1).coerceAtMost(9999))
        } else {
            nextLineKey += 1
            lines.add(
                EditableCrateLine(
                    key = nextLineKey,
                    productId = prod.id,
                    name = prod.name,
                    spec = prod.spec,
                    quantity = 1,
                    unit = prod.unit.ifBlank { "件" }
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isEditing) "编辑混装货箱内容" else "新建动态混装货箱",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "二维码绑定箱号（活码），随时增删箱内商品，贴纸无需重打",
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

            // Crate Code & Bin Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { if (!isEditing) code = it.uppercase() },
                    enabled = !isEditing,
                    label = { Text("箱码编号*") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("crate_code_input")
                )
                OutlinedTextField(
                    value = binLocation,
                    onValueChange = { binLocation = it.uppercase() },
                    label = { Text("货位编号") },
                    placeholder = { Text("B01-01") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    errorMsg = null
                },
                label = { Text("货箱自定义名称*") },
                placeholder = { Text("例如：1号零食饮料拼箱") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("crate_title_input")
            )

            // Zone selector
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
                        label = { Text(zone.shortTitle) }
                    )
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
                    text = "箱内商品清单（共 ${lines.size} 种 / ${lines.sumOf { it.quantity }} 件）",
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
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "当前箱内为空。您可以从下方仓库商品一键点选，或直接输入商品名称加入此箱；也可先存为空箱打印贴纸。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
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
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.spec.isNotBlank()) {
                                        Text(
                                            text = item.spec,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        if (item.quantity <= 1) {
                                            lines.removeAt(index)
                                        } else {
                                            lines[index] = item.copy(quantity = item.quantity - 1)
                                        }
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = "减少数量", modifier = Modifier.size(18.dp))
                                }
                                Text(
                                    text = "${item.quantity}${item.unit}",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                                IconButton(
                                    onClick = {
                                        lines[index] = item.copy(quantity = (item.quantity + 1).coerceAtMost(9999))
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "增加数量", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { lines.removeAt(index) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = "移除此商品",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick add custom item row
            Text(
                text = "手动添加商品进箱",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customItemName,
                    onValueChange = { customItemName = it },
                    placeholder = { Text("输入商品名称") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.6f)
                        .testTag("crate_custom_item_name")
                )
                OutlinedTextField(
                    value = customItemQty,
                    onValueChange = { customItemQty = it.filter(Char::isDigit) },
                    placeholder = { Text("数量") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.65f)
                )
                Button(
                    onClick = {
                        val trimmed = customItemName.trim()
                        val qty = customItemQty.toIntOrNull()?.coerceAtLeast(1) ?: 1
                        if (trimmed.isNotEmpty()) {
                            nextLineKey += 1
                            lines.add(
                                EditableCrateLine(
                                    key = nextLineKey,
                                    productId = null,
                                    name = trimmed,
                                    spec = "",
                                    quantity = qty,
                                    unit = customItemUnit
                                )
                            )
                            customItemName = ""
                            customItemQty = "1"
                        }
                    },
                    enabled = customItemName.trim().isNotEmpty(),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("crate_add_custom_item_button")
                ) {
                    Text("加入")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CRATE_ITEM_UNITS.forEach { u ->
                    FilterChip(
                        selected = customItemUnit == u,
                        onClick = { customItemUnit = u },
                        label = { Text(u) }
                    )
                }
            }

            // Quick pick from existing warehouse catalog
            if (catalogProducts.isNotEmpty()) {
                Text(
                    text = "或从仓库已有商品快选加入（点一次 +1）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                if (catalogProducts.size > 6) {
                    OutlinedTextField(
                        value = productPickerFilter,
                        onValueChange = { productPickerFilter = it },
                        placeholder = { Text("筛选已有商品名或 SKU") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    matchingCatalog.forEach { prod ->
                        FilterChip(
                            selected = lines.any { it.name == prod.name },
                            onClick = { addOrIncrementCatalogProduct(prod) },
                            leadingIcon = {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(
                                    text = prod.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("备注（可选）") },
                placeholder = { Text("例如：易碎品、下午班补货用") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Toggle open QR sticker after save
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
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
                            text = "保存后查看 / 打印箱码贴纸",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "如果箱子上已贴好该箱码，可直接关闭此开关",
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
                        val trimmedCode = code.trim().uppercase()
                        val trimmedTitle = title.trim()
                        if (trimmedCode.isEmpty()) {
                            errorMsg = "请输入箱码编号"
                            return@Button
                        }
                        if (trimmedTitle.isEmpty()) {
                            errorMsg = "请输入货箱名称"
                            return@Button
                        }
                        val entity = CrateEntity(
                            id = existingCrate?.crate?.id ?: 0L,
                            code = trimmedCode,
                            title = trimmedTitle,
                            zoneCode = selectedZone.name,
                            binLocation = binLocation.trim().ifBlank { "${selectedZone.shortTitle.first()}01-01" },
                            note = note.trim(),
                            isVerifiedInCurrentRound = true,
                            lastVerifiedAtMillis = System.currentTimeMillis()
                        )
                        val itemEntities = lines.map { line ->
                            CrateItemEntity(
                                id = 0L,
                                crateId = entity.id,
                                productId = line.productId,
                                itemName = line.name,
                                spec = line.spec,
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
                    Text(if (isEditing) "保存箱内改动" else "创建动态货箱")
                }
            }
        }
    }

    if (showDeleteConfirm && existingCrate != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认删除货箱 ${existingCrate.crate.code}？") },
            text = { Text("将同时清空该货箱内的 ${existingCrate.items.size} 条商品记录。") },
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
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "动态混装货箱二维码（活码）",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "二维码里只存箱号「${crate.code}」，贴在箱子上永久复用。换货或增删商品时只需手机一扫就能直接改内容！",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Sticker Preview Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.5.dp,
                        color = Color(0xFFB45309).copy(alpha = 0.45f),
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                            .background(Color(0xFFB45309))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Inventory2,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "动态混装箱 · 扫码可改",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFFEF3C7)
                        ) {
                            Text(
                                text = crate.code,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color(0xFF92400E)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "动态混装箱二维码 ${crate.code}",
                            modifier = Modifier
                                .size(210.dp)
                                .padding(4.dp),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Box(
                            modifier = Modifier.size(210.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("二维码生成失败", color = MaterialTheme.colorScheme.error)
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = crate.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF18201E)
                        )
                        Text(
                            text = "库区：${crate.zone.title} · 货位：${crate.binLocation}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF525E5A)
                        )
                        if (crateWithItems.items.isEmpty()) {
                            Text(
                                text = "当前箱内为空（扫码即可添加多种商品）",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB45309)
                            )
                        } else {
                            crateWithItems.items.take(4).forEach { item ->
                                Text(
                                    text = "• ${item.itemName}  ×${item.quantity}${item.unit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF18201E)
                                )
                            }
                            if (crateWithItems.items.size > 4) {
                                Text(
                                    text = "… 等共 ${crateWithItems.items.size} 种商品",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF525E5A)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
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
                Text("直接编辑箱内商品清单", fontWeight = FontWeight.Bold)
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
                Text("用普通 A4 纸拼版打印箱码")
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
