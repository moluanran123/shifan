package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.CrateEntity
import com.example.data.CrateWithItems
import com.example.data.WarehouseEntity
import com.example.ui.components.Camera3DState
import com.example.ui.components.GridPos3D
import com.example.ui.components.StatusPill
import com.example.ui.components.Warehouse3DCanvas
import com.example.ui.components.Warehouse3DGrid
import com.example.ui.components.WarehouseLayoutSheet
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalWmsColors
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun Warehouse3DScreen(
    warehouses: List<WarehouseEntity>,
    activeWarehouseId: Long,
    crates: List<CrateWithItems>,
    selectedCrateId: Long?,
    onSelectWarehouse: (Long) -> Unit,
    onSaveWarehouseLayout: (warehouseId: Long?, name: String, cols: Int, rows: Int, maxLayers: Int) -> Unit,
    onDeleteWarehouse: (Long) -> Unit,
    onSelectCrate: (Long?) -> Unit,
    onMoveCratePosition: (crateId: Long, posX: Int, posY: Int, posZ: Int) -> Unit,
    onSwapCratePositions: (CrateEntity, CrateEntity) -> Unit,
    onMoveCrateToWarehouse: (crateId: Long, targetWarehouseId: Long) -> Unit,
    onCreateCrate: () -> Unit,
    onEditCrate: (CrateWithItems) -> Unit,
    onOpenCrateQr: (CrateWithItems) -> Unit,
    onSeedDemoData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val wmsColors = LocalWmsColors.current
    var camera by remember { mutableStateOf(Camera3DState()) }
    var xrayMode by remember { mutableStateOf(false) }
    var maxVisibleLayer by remember { mutableStateOf<Int?>(null) }
    var isEditingPosition by remember { mutableStateOf(false) }
    var draftTarget by remember { mutableStateOf<GridPos3D?>(null) }

    // Layout editor bottom sheet state: null = closed, Unit/WarehouseEntity = editing or creating
    var isLayoutSheetOpen by remember { mutableStateOf(false) }
    var editingWarehouseForSheet by remember { mutableStateOf<WarehouseEntity?>(null) }

    val activeWarehouse = remember(warehouses, activeWarehouseId) {
        warehouses.firstOrNull { it.id == activeWarehouseId }
            ?: warehouses.firstOrNull()
            ?: WarehouseEntity(id = 1L, name = "1号仓库", cols = 6, rows = 5, maxLayers = 4)
    }

    val warehouseCrates = remember(crates, activeWarehouse.id) {
        crates.filter { it.crate.warehouseId == activeWarehouse.id }
    }

    val sortedCrates = remember(warehouseCrates) {
        warehouseCrates.sortedBy { extractBoxSortOrder(it.crate.code) }
    }

    val selectedCrate = remember(warehouseCrates, selectedCrateId) {
        warehouseCrates.firstOrNull { it.crate.id == selectedCrateId }
    }

    // Reset draft and layer filter when switching warehouses
    LaunchedEffect(activeWarehouse.id) {
        draftTarget = null
        isEditingPosition = false
        maxVisibleLayer = null
    }

    LaunchedEffect(selectedCrateId) {
        draftTarget = null
        if (selectedCrateId == null) {
            isEditingPosition = false
        }
    }

    val maxCols = activeWarehouse.cols.coerceIn(1, 30)
    val maxRows = activeWarehouse.rows.coerceIn(1, 30)
    val maxLayers = activeWarehouse.maxLayers.coerceIn(1, 10)

    val grid = remember(maxCols, maxRows, maxLayers, warehouseCrates, draftTarget) {
        val maxX = max(
            warehouseCrates.maxOfOrNull { it.crate.posX } ?: 0,
            draftTarget?.x ?: 0
        )
        val maxY = max(
            warehouseCrates.maxOfOrNull { it.crate.posY } ?: 0,
            draftTarget?.y ?: 0
        )
        val maxZ = max(
            warehouseCrates.maxOfOrNull { it.crate.posZ } ?: 0,
            draftTarget?.z ?: 0
        )
        Warehouse3DGrid(
            cols = max(maxCols, maxX + 1),
            rows = max(maxRows, maxY + 1),
            maxLayers = max(maxLayers, maxZ + 1)
        )
    }

    val conflictCrate = remember(warehouseCrates, draftTarget, selectedCrateId) {
        val target = draftTarget ?: return@remember null
        warehouseCrates.firstOrNull { item ->
            item.crate.id != selectedCrateId &&
                item.crate.posX == target.x &&
                item.crate.posY == target.y &&
                item.crate.posZ == target.z
        }
    }

    // Occlusion analysis for selected crate within active warehouse
    val boxesAbove = remember(warehouseCrates, selectedCrate) {
        val sel = selectedCrate?.crate ?: return@remember emptyList()
        warehouseCrates.filter {
            it.crate.id != sel.id &&
                it.crate.posX == sel.posX &&
                it.crate.posY == sel.posY &&
                it.crate.posZ > sel.posZ
        }.sortedBy { it.crate.posZ }
    }
    val boxesInFront = remember(warehouseCrates, selectedCrate) {
        val sel = selectedCrate?.crate ?: return@remember emptyList()
        warehouseCrates.filter {
            it.crate.id != sel.id &&
                it.crate.posX == sel.posX &&
                it.crate.posY > sel.posY &&
                it.crate.posZ <= sel.posZ + 1
        }.sortedBy { it.crate.posY }
    }
    val boxesBelow = remember(warehouseCrates, selectedCrate) {
        val sel = selectedCrate?.crate ?: return@remember emptyList()
        warehouseCrates.filter {
            it.crate.id != sel.id &&
                it.crate.posX == sel.posX &&
                it.crate.posY == sel.posY &&
                it.crate.posZ < sel.posZ
        }.sortedByDescending { it.crate.posZ }
    }

    fun tryMoveSelectedTo(targetX: Int, targetY: Int, targetZ: Int) {
        val sel = selectedCrate ?: return
        val nx = targetX.coerceIn(0, maxCols - 1)
        val ny = targetY.coerceIn(0, maxRows - 1)
        val nz = targetZ.coerceIn(0, maxLayers - 1)
        val occupant = warehouseCrates.firstOrNull {
            it.crate.id != sel.crate.id &&
                it.crate.posX == nx &&
                it.crate.posY == ny &&
                it.crate.posZ == nz
        }
        if (occupant == null) {
            draftTarget = null
            onMoveCratePosition(sel.crate.id, nx, ny, nz)
        } else {
            draftTarget = GridPos3D(nx, ny, nz)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // 1. Multi-Warehouse Switcher Bar + Custom Rows/Cols Config Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(warehouses, key = { it.id }) { wh ->
                    val isCurrent = wh.id == activeWarehouse.id
                    val whBoxCount = crates.count { it.crate.warehouseId == wh.id }
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectWarehouse(wh.id) }
                            .testTag("warehouse_tab_${wh.id}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        tonalElevation = if (isCurrent) 0.dp else 1.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warehouse,
                                contentDescription = null,
                                tint = if (isCurrent) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = wh.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCurrent) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = "${wh.cols}×${wh.rows}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            if (whBoxCount > 0) {
                                Text(
                                    text = "·${whBoxCount}箱",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                            }
                        }
                    }
                }
                item(key = "add_warehouse_pill") {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                editingWarehouseForSheet = null
                                isLayoutSheetOpen = true
                            }
                            .testTag("warehouse_add_new_button"),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "新建仓库",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "加仓库",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Custom Rows/Cols Button for Active Warehouse
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        editingWarehouseForSheet = activeWarehouse
                        isLayoutSheetOpen = true
                    }
                    .testTag("warehouse_edit_layout_button"),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "自定义排数列数",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "改排/列",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // 2. Quick-Select Box Chips & Layer Filter Strip
        if (sortedCrates.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(sortedCrates, key = { it.crate.id }) { item ->
                        val isSel = item.crate.id == selectedCrateId
                        FilterChip(
                            selected = isSel,
                            onClick = {
                                onSelectCrate(if (isSel) null else item.crate.id)
                                if (maxVisibleLayer != null && item.crate.posZ > maxVisibleLayer!!) {
                                    maxVisibleLayer = null
                                }
                            },
                            label = {
                                Text(
                                    text = item.crate.code,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag("3d_chip_${item.crate.code}")
                        )
                    }
                }

                val highestZ = warehouseCrates.maxOfOrNull { it.crate.posZ.coerceAtLeast(0) } ?: 0
                if (highestZ >= 1) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item(key = "layer_icon") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(end = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Layers,
                                    contentDescription = "层数筛选",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "显示层:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        item(key = "layer_all") {
                            CompactLayerChip(
                                label = "全部",
                                selected = maxVisibleLayer == null,
                                onClick = { maxVisibleLayer = null }
                            )
                        }
                        items((0..highestZ).toList(), key = { "layer_$it" }) { layer ->
                            CompactLayerChip(
                                label = if (layer == 0) "仅1层(底)" else "1~${layer + 1}层",
                                selected = maxVisibleLayer == layer,
                                onClick = { maxVisibleLayer = if (maxVisibleLayer == layer) null else layer }
                            )
                        }
                    }
                }
            }
        }

        // 3. Interactive 3D Canvas Viewport (Always visible so custom rows/cols show live!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(22.dp))
                .testTag("warehouse_3d_viewport")
        ) {
            Warehouse3DCanvas(
                crates = warehouseCrates,
                grid = grid,
                camera = camera,
                selectedCrateId = selectedCrateId,
                xrayMode = xrayMode,
                maxVisibleLayer = maxVisibleLayer,
                isEditingPosition = isEditingPosition,
                ghostTarget = draftTarget,
                ghostHasConflict = conflictCrate != null,
                onCameraChange = { camera = it },
                onSelectCrate = onSelectCrate,
                onFloorCellTap = { col, row ->
                    val sel = selectedCrate ?: return@Warehouse3DCanvas
                    val topLayerInCol = warehouseCrates
                        .filter { it.crate.id != sel.crate.id && it.crate.posX == col && it.crate.posY == row }
                        .maxOfOrNull { it.crate.posZ }
                    val targetZ = if (topLayerInCol == null) 0 else (topLayerInCol + 1).coerceAtMost(maxLayers - 1)
                    tryMoveSelectedTo(col, row, targetZ)
                }
            )

            // Top-left Quick Camera Angle Presets
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CameraPresetPill("立体") {
                    camera = camera.copy(yawDeg = -35f, pitchDeg = 31f, panX = 0f, panY = 0f)
                }
                CameraPresetPill("正面") {
                    camera = camera.copy(yawDeg = 0f, pitchDeg = 18f, panX = 0f, panY = 0f)
                }
                CameraPresetPill("背面") {
                    camera = camera.copy(yawDeg = 180f, pitchDeg = 24f, panX = 0f, panY = 0f)
                }
                CameraPresetPill("俯视") {
                    camera = camera.copy(yawDeg = 0f, pitchDeg = 76f, panX = 0f, panY = 0f)
                }
            }

            // Right-side Floating Zoom, X-Ray & Reset Controls
            Surface(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                tonalElevation = 4.dp
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp)
                ) {
                    IconButton(
                        onClick = {
                            camera = camera.copy(zoom = (camera.zoom + 0.22f).coerceAtMost(2.6f))
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("3d_zoom_in_button")
                    ) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = "放大", tint = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        text = "${(camera.zoom * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = {
                            camera = camera.copy(zoom = (camera.zoom - 0.22f).coerceAtLeast(0.55f))
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("3d_zoom_out_button")
                    ) {
                        Icon(Icons.Filled.ZoomOut, contentDescription = "缩小", tint = MaterialTheme.colorScheme.primary)
                    }
                    HorizontalDivider(modifier = Modifier.width(28.dp))
                    IconButton(
                        onClick = { xrayMode = !xrayMode },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("3d_xray_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (xrayMode) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = if (xrayMode) "关闭透视遮挡" else "开启透视遮挡",
                            tint = if (xrayMode) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            camera = Camera3DState()
                            maxVisibleLayer = null
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("3d_reset_view_button")
                    ) {
                        Icon(
                            Icons.Filled.CenterFocusStrong,
                            contentDescription = "重置视角",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Bottom-left Gesture & Grid Size Pill
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.56f)
            ) {
                Text(
                    text = if (isEditingPosition) {
                        "点空地可直接移箱 · 用下方按钮调列/排/层"
                    } else if (xrayMode) {
                        "透视已开启：遮挡箱已半透明"
                    } else {
                        "${activeWarehouse.name}（${maxCols}列×${maxRows}排×${maxLayers}层）· 单指旋转 · 双指缩放"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 4. Bottom Inspector & 3D Position Editor Panel
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 10.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            if (warehouseCrates.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "「${activeWarehouse.name}」暂无货箱（当前 ${maxCols}列 × ${maxRows}排）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "点「设行列」可自定义这个仓库的排数和列数并保存，点「在此仓加箱」就能放货箱进来。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onCreateCrate,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("3d_empty_add_crate_button")
                        ) {
                            Icon(Icons.Filled.AddBox, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("在此仓加箱", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = {
                                editingWarehouseForSheet = activeWarehouse
                                isLayoutSheetOpen = true
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(0.95f)
                                .height(42.dp)
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("自定义行列", maxLines = 1, softWrap = false)
                        }
                        if (crates.isEmpty()) {
                            OutlinedButton(
                                onClick = onSeedDemoData,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(0.85f)
                                    .height(42.dp)
                            ) {
                                Text("载入示例", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            } else if (selectedCrate == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${activeWarehouse.name} · ${maxCols}列×${maxRows}排",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "共 ${warehouseCrates.size} 个箱 · 点箱子可调位置",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = {
                            editingWarehouseForSheet = activeWarehouse
                            isLayoutSheetOpen = true
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("3d_bottom_edit_layout_button")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("改排/列", maxLines = 1, softWrap = false)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = onCreateCrate,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("3d_add_crate_button")
                    ) {
                        Icon(Icons.Filled.AddBox, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("加箱", maxLines = 1, softWrap = false)
                    }
                }
            } else {
                val crate = selectedCrate.crate
                val curX = crate.posX.coerceAtLeast(0)
                val curY = crate.posY.coerceAtLeast(0)
                val curZ = crate.posZ.coerceAtLeast(0)
                val displayX = draftTarget?.x ?: curX
                val displayY = draftTarget?.y ?: curY
                val displayZ = draftTarget?.z ?: curZ
                val otherWarehouses = remember(warehouses, activeWarehouse.id) {
                    warehouses.filter { it.id != activeWarehouse.id }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Selected Box Header + Edit Position Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = crate.code,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                StatusPill(
                                    text = "第${curX + 1}列 · 第${curY + 1}排 · 第${curZ + 1}层",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    monospace = true
                                )
                            }
                        }
                        if (isEditingPosition) {
                            Button(
                                onClick = {
                                    isEditingPosition = false
                                    draftTarget = null
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("3d_done_position_button")
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("完成", maxLines = 1, softWrap = false)
                            }
                        } else {
                            Button(
                                onClick = { isEditingPosition = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("3d_edit_position_button")
                            ) {
                                Icon(Icons.Filled.OpenWith, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("调位置", maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    // Occlusion & Stacking Status Strip
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (boxesAbove.isEmpty() && boxesInFront.isEmpty()) {
                            item(key = "clear_badge") {
                                StatusPill(
                                    text = "无遮挡 · 可直接拿取",
                                    containerColor = wmsColors.inboundContainer,
                                    contentColor = wmsColors.inbound
                                )
                            }
                        }
                        if (boxesAbove.isNotEmpty()) {
                            item(key = "above_badge") {
                                StatusPill(
                                    text = "上方压着：${boxesAbove.joinToString("、") { it.crate.code }}",
                                    containerColor = wmsColors.warningContainer,
                                    contentColor = wmsColors.warning,
                                    modifier = Modifier.clickable {
                                        xrayMode = true
                                    }
                                )
                            }
                        }
                        if (boxesInFront.isNotEmpty()) {
                            item(key = "front_badge") {
                                StatusPill(
                                    text = "前方挡着：${boxesInFront.joinToString("、") { it.crate.code }}",
                                    containerColor = Color(0xFFFFEDD5),
                                    contentColor = Color(0xFFC2410C),
                                    modifier = Modifier.clickable {
                                        xrayMode = true
                                    }
                                )
                            }
                        }
                        if (boxesBelow.isNotEmpty()) {
                            item(key = "below_badge") {
                                StatusPill(
                                    text = "压在 ${boxesBelow.first().crate.code} 上面",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.clickable {
                                        onSelectCrate(boxesBelow.first().crate.id)
                                    }
                                )
                            }
                        }
                    }

                    if (isEditingPosition) {
                        // 3-Axis Position Editor Controls using active warehouse's custom bounds!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AxisStepper(
                                title = "左右(列)",
                                valueLabel = "第${displayX + 1}列",
                                canDec = displayX > 0,
                                canInc = displayX < maxCols - 1,
                                onDec = { tryMoveSelectedTo(displayX - 1, displayY, displayZ) },
                                onInc = { tryMoveSelectedTo(displayX + 1, displayY, displayZ) },
                                modifier = Modifier.weight(1f)
                            )
                            AxisStepper(
                                title = "前后(排)",
                                valueLabel = "第${displayY + 1}排",
                                canDec = displayY > 0,
                                canInc = displayY < maxRows - 1,
                                onDec = { tryMoveSelectedTo(displayX, displayY - 1, displayZ) },
                                onInc = { tryMoveSelectedTo(displayX, displayY + 1, displayZ) },
                                modifier = Modifier.weight(1f)
                            )
                            AxisStepper(
                                title = "上下(层)",
                                valueLabel = "第${displayZ + 1}层",
                                canDec = displayZ > 0,
                                canInc = displayZ < maxLayers - 1,
                                onDec = { tryMoveSelectedTo(displayX, displayY, displayZ - 1) },
                                onInc = { tryMoveSelectedTo(displayX, displayY, displayZ + 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Transfer crate to another warehouse in one tap
                        if (otherWarehouses.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                item(key = "move_wh_label") {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DriveFileMove,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "转仓:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                items(otherWarehouses, key = { "move_${it.id}" }) { targetWh ->
                                    CompactLayerChip(
                                        label = "移到 ${targetWh.name}",
                                        selected = false,
                                        onClick = {
                                            isEditingPosition = false
                                            draftTarget = null
                                            onMoveCrateToWarehouse(crate.id, targetWh.id)
                                        }
                                    )
                                }
                            }
                        }

                        // Smart Conflict Resolution when target slot already has another box
                        if (conflictCrate != null && draftTarget != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = wmsColors.warningContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "第${draftTarget!!.x + 1}列·第${draftTarget!!.y + 1}排·第${draftTarget!!.z + 1}层 已有 ${conflictCrate.crate.code}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = wmsColors.warning
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                onSwapCratePositions(crate, conflictCrate.crate)
                                                draftTarget = null
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(38.dp)
                                                .testTag("3d_swap_position_button")
                                        ) {
                                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("与它互换位置", maxLines = 1, softWrap = false)
                                        }
                                        val topInCol = warehouseCrates
                                            .filter {
                                                it.crate.id != crate.id &&
                                                    it.crate.posX == draftTarget!!.x &&
                                                    it.crate.posY == draftTarget!!.y
                                            }
                                            .maxOfOrNull { it.crate.posZ } ?: 0
                                        if (topInCol + 1 < maxLayers) {
                                            Button(
                                                onClick = {
                                                    onMoveCratePosition(crate.id, draftTarget!!.x, draftTarget!!.y, topInCol + 1)
                                                    draftTarget = null
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(38.dp)
                                                    .testTag("3d_stack_on_top_button")
                                            ) {
                                                Text("叠放到它上方", maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Box Products Summary + Quick Actions
                        if (selectedCrate.items.isEmpty()) {
                            Text(
                                text = "箱内暂无商品，点「编辑商品」即可往里添加。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val summaryText = selectedCrate.items.joinToString("、") { line ->
                                if (line.quantity > 0) "${line.itemName}×${line.quantity}${line.unit}" else line.itemName
                            }
                            Text(
                                text = "箱内商品：$summaryText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onEditCrate(selectedCrate) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .height(38.dp)
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("编辑商品", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = { onOpenCrateQr(selectedCrate) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(38.dp)
                            ) {
                                Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("箱码", maxLines = 1, softWrap = false)
                            }
                            if (boxesAbove.isNotEmpty() || boxesInFront.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { xrayMode = !xrayMode },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                ) {
                                    Icon(
                                        imageVector = if (xrayMode) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (xrayMode) "取消透视" else "透视遮挡", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (isLayoutSheetOpen) {
        WarehouseLayoutSheet(
            existingWarehouse = editingWarehouseForSheet,
            suggestedNewName = "${warehouses.size + 1}号仓库",
            canDelete = warehouses.size > 1,
            onDismiss = { isLayoutSheetOpen = false },
            onSave = { id, name, cols, rows, layers ->
                isLayoutSheetOpen = false
                onSaveWarehouseLayout(id, name, cols, rows, layers)
            },
            onDelete = { id ->
                isLayoutSheetOpen = false
                onDeleteWarehouse(id)
            }
        )
    }
}

@Composable
private fun CameraPresetPill(
    label: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        tonalElevation = 2.dp
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun CompactLayerChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun AxisStepper(
    title: String,
    valueLabel: String,
    canDec: Boolean,
    canInc: Boolean,
    onDec: () -> Unit,
    onInc: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onDec,
                    enabled = canDec,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = "减少 $title", modifier = Modifier.size(16.dp))
                }
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                IconButton(
                    onClick = onInc,
                    enabled = canInc,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "增加 $title", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

private fun extractBoxSortOrder(code: String): Int {
    val digits = code.takeWhile { it.isDigit() }
    return digits.toIntOrNull() ?: Int.MAX_VALUE
}
