package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.MovementType
import com.example.data.ProductEntity
import com.example.data.SupplierEntity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalWmsColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StockMovementSheet(
    type: MovementType,
    products: List<ProductEntity>,
    preselectedProduct: ProductEntity?,
    onDismiss: () -> Unit,
    onConfirm: (productId: Long, amount: Int) -> Unit
) {
    val wmsColors = LocalWmsColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedProduct by remember(preselectedProduct, products) {
        mutableStateOf(preselectedProduct ?: products.firstOrNull())
    }
    var amountText by remember(type, selectedProduct) {
        val defaultAmount = when (type) {
            MovementType.INBOUND -> "20"
            MovementType.ADJUST -> (selectedProduct?.quantity ?: 0).toString()
        }
        mutableStateOf(defaultAmount)
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val accentColor = when (type) {
        MovementType.INBOUND -> wmsColors.inbound
        MovementType.ADJUST -> wmsColors.stocktake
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
            Text(
                text = when (type) {
                    MovementType.INBOUND -> "商品入库加库存"
                    MovementType.ADJUST -> "修改在仓数量"
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )

            Text("选择商品", style = MaterialTheme.typography.labelLarge)
            if (products.isEmpty()) {
                Text(
                    text = "仓库暂无商品，请先新增或扫码录入商品。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    products.forEach { prod ->
                        val countLabel = if (prod.quantity > 0) " (${prod.quantity}${prod.unit})" else ""
                        FilterChip(
                            selected = selectedProduct?.id == prod.id,
                            onClick = {
                                selectedProduct = prod
                                if (type == MovementType.ADJUST) {
                                    amountText = if (prod.quantity > 0) prod.quantity.toString() else ""
                                }
                                errorMsg = null
                            },
                            label = { Text("${prod.name}$countLabel") }
                        )
                    }
                }
            }

            selectedProduct?.let { prod ->
                val entered = amountText.toIntOrNull()
                val projectedAfter = when {
                    entered == null -> if (type == MovementType.ADJUST && amountText.isBlank()) 0 else prod.quantity
                    type == MovementType.INBOUND -> prod.quantity + entered
                    else -> entered
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = prod.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${prod.quantity} → $projectedAfter${prod.unit}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accentColor
                        )
                    }
                }

                val unitHint = if (prod.unit.isNotBlank()) "（${prod.unit}）" else ""
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.filter(Char::isDigit)
                        errorMsg = null
                    },
                    label = {
                        Text(
                            when (type) {
                                MovementType.INBOUND -> "本次入库数量$unitHint*"
                                MovementType.ADJUST -> "当前数量$unitHint（填 0 或留空表示不记录数量）"
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stock_movement_amount_input")
                )

                if (type == MovementType.INBOUND) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(5, 10, 20, 50, 100).forEach { step ->
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val cur = amountText.toIntOrNull() ?: 0
                                        amountText = (cur + step).toString()
                                        errorMsg = null
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "+$step",
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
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
                            val amt = if (type == MovementType.ADJUST && amountText.isBlank()) {
                                0
                            } else {
                                amountText.toIntOrNull()
                            }
                            if (amt == null) {
                                errorMsg = "请输入有效数量"
                                return@Button
                            }
                            if (type == MovementType.INBOUND && amt <= 0) {
                                errorMsg = "入库数量必须大于 0"
                                return@Button
                            }
                            onConfirm(prod.id, amt)
                        },
                        modifier = Modifier
                            .weight(1.5f)
                            .height(48.dp)
                            .testTag("stock_movement_confirm_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color.White
                        )
                    ) {
                        Text(if (type == MovementType.INBOUND) "确认入库" else "保存数量", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupplierEditorSheet(
    existingSupplier: SupplierEntity?,
    onDismiss: () -> Unit,
    onSave: (SupplierEntity) -> Unit
) {
    val isEditing = existingSupplier != null
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(existingSupplier) { mutableStateOf(existingSupplier?.name.orEmpty()) }
    var contact by remember(existingSupplier) { mutableStateOf(existingSupplier?.contactPerson.orEmpty()) }
    var phone by remember(existingSupplier) { mutableStateOf(existingSupplier?.phone.orEmpty()) }
    var category by remember(existingSupplier) { mutableStateOf(existingSupplier?.category ?: "综合快消") }
    var leadDaysText by remember(existingSupplier) {
        mutableStateOf((existingSupplier?.leadTimeDays ?: 2).toString())
    }
    var note by remember(existingSupplier) { mutableStateOf(existingSupplier?.note.orEmpty()) }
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
                text = if (isEditing) "编辑供应商档案" else "新增供应商档案",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    errorMsg = null
                },
                label = { Text("供应商名称*") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("supplier_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = contact,
                    onValueChange = { contact = it },
                    label = { Text("联系人") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("联系电话") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("主供品类") },
                    singleLine = true,
                    modifier = Modifier.weight(1.3f)
                )
                OutlinedTextField(
                    value = leadDaysText,
                    onValueChange = { leadDaysText = it.filter(Char::isDigit) },
                    label = { Text("配送周期(天)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.9f)
                )
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("合作备注 / 配送要求") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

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
                        if (name.isBlank()) {
                            errorMsg = "请输入供应商名称"
                            return@Button
                        }
                        onSave(
                            SupplierEntity(
                                id = existingSupplier?.id ?: 0L,
                                name = name.trim(),
                                contactPerson = contact.trim().ifBlank { "业务对接人" },
                                phone = phone.trim().ifBlank { "未填写" },
                                category = category.trim().ifBlank { "综合供货" },
                                leadTimeDays = (leadDaysText.toIntOrNull() ?: 2).coerceAtLeast(1),
                                note = note.trim()
                            )
                        )
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("supplier_save_button")
                ) {
                    Text(if (isEditing) "保存修改" else "保存供应商")
                }
            }
        }
    }
}
