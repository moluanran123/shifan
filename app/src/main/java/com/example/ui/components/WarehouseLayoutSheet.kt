package com.example.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Remove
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.WarehouseEntity
import com.example.ui.theme.JetBrainsMonoFontFamily

private data class GridPreset(val label: String, val cols: Int, val rows: Int, val layers: Int)

private val GRID_PRESETS = listOf(
    GridPreset("4列×4排", 4, 4, 4),
    GridPreset("6列×5排", 6, 5, 4),
    GridPreset("8列×6排", 8, 6, 4),
    GridPreset("10列×8排", 10, 8, 5),
    GridPreset("15列×10排", 15, 10, 5)
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WarehouseLayoutSheet(
    existingWarehouse: WarehouseEntity?,
    suggestedNewName: String,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (warehouseId: Long?, name: String, cols: Int, rows: Int, maxLayers: Int) -> Unit,
    onDelete: ((Long) -> Unit)? = null
) {
    val isEditing = existingWarehouse != null
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(existingWarehouse, suggestedNewName) {
        mutableStateOf(existingWarehouse?.name ?: suggestedNewName)
    }
    var colsText by remember(existingWarehouse) {
        mutableStateOf((existingWarehouse?.cols ?: 6).toString())
    }
    var rowsText by remember(existingWarehouse) {
        mutableStateOf((existingWarehouse?.rows ?: 5).toString())
    }
    var layersText by remember(existingWarehouse) {
        mutableStateOf((existingWarehouse?.maxLayers ?: 4).toString())
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val cols = (colsText.toIntOrNull() ?: 1).coerceIn(1, 30)
    val rows = (rowsText.toIntOrNull() ?: 1).coerceIn(1, 30)
    val maxLayers = (layersText.toIntOrNull() ?: 1).coerceIn(1, 10)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // Scrollable configuration fields
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isEditing) "自定义排数 / 列数" else "新建仓库",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "可点 + / - 增减，也可直接输入数字（最多 30列 × 30排 × 10层）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isEditing && canDelete && onDelete != null) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("warehouse_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "删除此仓库",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("仓库名称") },
                    placeholder = { Text("如：1号仓库、2号仓库、后院库房") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("warehouse_name_input")
                )

                // Steppers + Direct Numeric Input: Cols, Rows, MaxLayers
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DimensionInputRow(
                        title = "左右列数",
                        subtitle = "1 ~ 30 列",
                        unitLabel = "列",
                        rawText = colsText,
                        currentValue = cols,
                        minValue = 1,
                        maxValue = 30,
                        onTextChange = { colsText = it.filter(Char::isDigit).take(2) },
                        onStep = { next -> colsText = next.toString() },
                        testTagPrefix = "warehouse_cols"
                    )
                    DimensionInputRow(
                        title = "前后排数",
                        subtitle = "1 ~ 30 排",
                        unitLabel = "排",
                        rawText = rowsText,
                        currentValue = rows,
                        minValue = 1,
                        maxValue = 30,
                        onTextChange = { rowsText = it.filter(Char::isDigit).take(2) },
                        onStep = { next -> rowsText = next.toString() },
                        testTagPrefix = "warehouse_rows"
                    )
                    DimensionInputRow(
                        title = "最高层数",
                        subtitle = "1 ~ 10 层",
                        unitLabel = "层",
                        rawText = layersText,
                        currentValue = maxLayers,
                        minValue = 1,
                        maxValue = 10,
                        onTextChange = { layersText = it.filter(Char::isDigit).take(2) },
                        onStep = { next -> layersText = next.toString() },
                        testTagPrefix = "warehouse_layers"
                    )
                }

                // Quick size presets
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "常用规格快捷套用",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GRID_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = cols == preset.cols && rows == preset.rows,
                                onClick = {
                                    colsText = preset.cols.toString()
                                    rowsText = preset.rows.toString()
                                    layersText = preset.layers.toString()
                                },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                }

                // Live mini floor plan preview + capacity summary
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "平面预览：${cols}列 × ${rows}排",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "地面 ${cols * rows} 格 · 叠 $maxLayers 层共 ${cols * rows * maxLayers} 个箱位",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        MiniFloorGridPreview(
                            cols = cols,
                            rows = rows,
                            modifier = Modifier.size(width = 84.dp, height = 58.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
            }

            // Pinned bottom save bar so it is ALWAYS visible without scrolling
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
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
                        onSave(
                            existingWarehouse?.id,
                            name.trim().ifBlank { suggestedNewName },
                            cols,
                            rows,
                            maxLayers
                        )
                    },
                    modifier = Modifier
                        .weight(1.5f)
                        .height(48.dp)
                        .testTag("warehouse_save_layout_button")
                ) {
                    Text(if (isEditing) "保存 ${cols}列×${rows}排" else "创建并保存", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showDeleteConfirm && existingWarehouse != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("确认删除「${existingWarehouse.name}」？") },
            text = { Text("该仓库内现有的货箱不会丢失，会自动转移到其他仓库中。") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existingWarehouse.id)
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

@Composable
private fun DimensionInputRow(
    title: String,
    subtitle: String,
    unitLabel: String,
    rawText: String,
    currentValue: Int,
    minValue: Int,
    maxValue: Int,
    onTextChange: (String) -> Unit,
    onStep: (Int) -> Unit,
    testTagPrefix: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    IconButton(
                        onClick = { onStep((currentValue - 1).coerceAtLeast(minValue)) },
                        enabled = currentValue > minValue,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("${testTagPrefix}_dec")
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "减少 $title")
                    }
                }
                OutlinedTextField(
                    value = rawText,
                    onValueChange = onTextChange,
                    singleLine = true,
                    suffix = { Text(unitLabel, style = MaterialTheme.typography.labelSmall) },
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .width(86.dp)
                        .testTag("${testTagPrefix}_input")
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    IconButton(
                        onClick = { onStep((currentValue + 1).coerceAtMost(maxValue)) },
                        enabled = currentValue < maxValue,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("${testTagPrefix}_inc")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "增加 $title")
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniFloorGridPreview(
    cols: Int,
    rows: Int,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    Canvas(modifier = modifier) {
        val safeCols = cols.coerceAtLeast(1)
        val safeRows = rows.coerceAtLeast(1)
        val cellSize = minOf(size.width / safeCols, size.height / safeRows)
        val gridW = cellSize * safeCols
        val gridH = cellSize * safeRows
        val ox = (size.width - gridW) / 2f
        val oy = (size.height - gridH) / 2f

        drawRect(
            color = fillColor,
            topLeft = Offset(ox, oy),
            size = Size(gridW, gridH)
        )
        for (c in 0..safeCols) {
            val x = ox + c * cellSize
            drawLine(
                color = lineColor.copy(alpha = if (c == 0 || c == safeCols) 0.9f else 0.45f),
                start = Offset(x, oy),
                end = Offset(x, oy + gridH),
                strokeWidth = if (c == 0 || c == safeCols) 2f else 1f
            )
        }
        for (r in 0..safeRows) {
            val y = oy + r * cellSize
            drawLine(
                color = lineColor.copy(alpha = if (r == 0 || r == safeRows) 0.9f else 0.45f),
                start = Offset(ox, y),
                end = Offset(ox + gridW, y),
                strokeWidth = if (r == 0 || r == safeRows) 2f else 1f
            )
        }
        drawRect(
            color = lineColor,
            topLeft = Offset(ox, oy),
            size = Size(gridW, gridH),
            style = Stroke(width = 2f)
        )
    }
}
