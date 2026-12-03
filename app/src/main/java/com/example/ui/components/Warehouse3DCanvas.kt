package com.example.ui.components

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.example.data.CrateWithItems
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

data class Camera3DState(
    val yawDeg: Float = -35f,
    val pitchDeg: Float = 31f,
    val zoom: Float = 1.0f,
    val panX: Float = 0f,
    val panY: Float = 0f
)

data class Warehouse3DGrid(
    val cols: Int = 6,
    val rows: Int = 5,
    val maxLayers: Int = 4
)

data class GridPos3D(
    val x: Int,
    val y: Int,
    val z: Int
)

private data class ProjectedBoxHit(
    val crateId: Long,
    val depth: Float,
    val faces: List<List<Offset>>
)

private data class FloorCellHit(
    val x: Int,
    val y: Int,
    val quad: List<Offset>
)

private class Projector3D(
    private val width: Float,
    private val height: Float,
    private val grid: Warehouse3DGrid,
    private val camera: Camera3DState
) {
    private val yawRad = camera.yawDeg * PI.toFloat() / 180f
    private val pitchRad = camera.pitchDeg * PI.toFloat() / 180f
    private val cosYaw = cos(yawRad)
    private val sinYaw = sin(yawRad)
    private val cosPitch = cos(pitchRad)
    private val sinPitch = sin(pitchRad)

    // Camera-ward unit vector in world space (used for exact backface culling & depth sorting)
    val viewDirX = sinYaw * cosPitch
    val viewDirY = cosYaw * cosPitch
    val viewDirZ = sinPitch

    private val gridCenterX = grid.cols / 2f
    private val gridCenterY = grid.rows / 2f
    private val gridCenterZ = 0.65f

    private val maxSpan = max(grid.cols, grid.rows).coerceAtLeast(1)
    private val baseUnitPx = (minOf(width, height) / (maxSpan * 1.48f))
        .coerceIn(10f, 92f)
    private val screenCenterX = width * 0.5f + camera.panX
    private val screenCenterY = height * 0.56f + camera.panY
    private val camDistance = max(22f, maxSpan * 2.8f)

    fun depthOf(wx: Float, wy: Float, wz: Float): Float {
        val lx = wx - gridCenterX
        val ly = wy - gridCenterY
        val lz = wz - gridCenterZ
        return lx * viewDirX + ly * viewDirY + lz * viewDirZ
    }

    fun project(wx: Float, wy: Float, wz: Float): Offset {
        val lx = wx - gridCenterX
        val ly = wy - gridCenterY
        val lz = wz - gridCenterZ

        val rx = lx * cosYaw - ly * sinYaw
        val ry = lx * sinYaw + ly * cosYaw
        val rz = lz

        val sx = rx
        val sy = -(rz * cosPitch - ry * sinPitch)
        val depth = ry * cosPitch + rz * sinPitch
        val persp = camDistance / (camDistance - depth).coerceAtLeast(4f)

        val px = screenCenterX + sx * baseUnitPx * camera.zoom * persp
        val py = screenCenterY + sy * baseUnitPx * camera.zoom * persp
        return Offset(px, py)
    }

    fun scaleAt(wx: Float, wy: Float, wz: Float): Float {
        val d = depthOf(wx, wy, wz)
        val persp = camDistance / (camDistance - d).coerceAtLeast(4f)
        return baseUnitPx * camera.zoom * persp
    }
}

@Composable
fun Warehouse3DCanvas(
    crates: List<CrateWithItems>,
    grid: Warehouse3DGrid,
    camera: Camera3DState,
    selectedCrateId: Long?,
    xrayMode: Boolean,
    maxVisibleLayer: Int?,
    isEditingPosition: Boolean,
    ghostTarget: GridPos3D?,
    ghostHasConflict: Boolean,
    onCameraChange: (Camera3DState) -> Unit,
    onSelectCrate: (Long?) -> Unit,
    onFloorCellTap: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val latestCamera by rememberUpdatedState(camera)
    val latestCrates by rememberUpdatedState(crates)
    val latestGrid by rememberUpdatedState(grid)
    val latestMaxLayer by rememberUpdatedState(maxVisibleLayer)
    val latestEditing by rememberUpdatedState(isEditingPosition)
    val latestOnCameraChange by rememberUpdatedState(onCameraChange)
    val latestOnSelectCrate by rememberUpdatedState(onSelectCrate)
    val latestOnFloorCellTap by rememberUpdatedState(onFloorCellTap)

    // Precompute blocking crates relative to currently selected crate
    val selectedCrate = remember(crates, selectedCrateId) {
        crates.firstOrNull { it.crate.id == selectedCrateId }
    }

    val bgBrush = remember(isDark) {
        if (isDark) {
            Brush.radialGradient(
                colors = listOf(Color(0xFF122825), Color(0xFF0A1412))
            )
        } else {
            Brush.radialGradient(
                colors = listOf(Color(0xFFF6FAF8), Color(0xFFE3ECE9))
            )
        }
    }

    val labelBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
    }
    val labelTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val axisTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush)
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPos = down.position
                    var totalDrag = 0f
                    var wasMultiTouch = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }
                        if (pressedChanges.isEmpty()) break

                        if (pressedChanges.size >= 2) {
                            wasMultiTouch = true
                            val zoomFactor = event.calculateZoom()
                            val panDelta = event.calculatePan()
                            val cur = latestCamera
                            val newZoom = (cur.zoom * zoomFactor).coerceIn(0.55f, 2.6f)
                            val maxPan = 460f * newZoom
                            latestOnCameraChange(
                                cur.copy(
                                    zoom = newZoom,
                                    panX = (cur.panX + panDelta.x).coerceIn(-maxPan, maxPan),
                                    panY = (cur.panY + panDelta.y).coerceIn(-maxPan, maxPan)
                                )
                            )
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (!wasMultiTouch) {
                            val change = pressedChanges.first()
                            val delta = change.position - change.previousPosition
                            val dist = hypot(delta.x, delta.y)
                            totalDrag += dist
                            if (totalDrag > 10f && dist > 0f) {
                                val cur = latestCamera
                                val nextYaw = normalizeDegrees(cur.yawDeg - delta.x * 0.42f)
                                val nextPitch = (cur.pitchDeg + delta.y * 0.32f).coerceIn(10f, 78f)
                                latestOnCameraChange(
                                    cur.copy(yawDeg = nextYaw, pitchDeg = nextPitch)
                                )
                                change.consume()
                            }
                        }
                    }

                    // Single tap hit-test
                    if (!wasMultiTouch && totalDrag <= 14f && canvasSize.width > 0 && canvasSize.height > 0) {
                        val projector = Projector3D(
                            width = canvasSize.width.toFloat(),
                            height = canvasSize.height.toFloat(),
                            grid = latestGrid,
                            camera = latestCamera
                        )
                        val visibleCrates = latestCrates.filter { item ->
                            val z = item.crate.posZ.coerceAtLeast(0)
                            latestMaxLayer == null || z <= latestMaxLayer!!
                        }
                        val hitBoxes = buildHitBoxes(visibleCrates, projector)
                        // Test front-to-back (descending depth)
                        val tappedBox = hitBoxes
                            .sortedByDescending { it.depth }
                            .firstOrNull { box -> box.faces.any { face -> isPointInPolygon(startPos, face) } }

                        if (tappedBox != null) {
                            latestOnSelectCrate(tappedBox.crateId)
                        } else if (latestEditing) {
                            val floorCell = buildFloorCells(latestGrid, projector)
                                .firstOrNull { cell -> isPointInPolygon(startPos, cell.quad) }
                            if (floorCell != null) {
                                latestOnFloorCellTap(floorCell.x, floorCell.y)
                            }
                        } else {
                            latestOnSelectCrate(null)
                        }
                    }
                }
            }
    ) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas

        val projector = Projector3D(
            width = size.width,
            height = size.height,
            grid = grid,
            camera = camera
        )

        // 1. Draw Warehouse Floor Platform & Grid
        drawWarehouseFloor(
            projector = projector,
            grid = grid,
            isDark = isDark,
            axisTextPaint = axisTextPaint,
            highlightCell = if (isEditingPosition) {
                ghostTarget?.let { it.x to it.y }
                    ?: selectedCrate?.let { it.crate.posX.coerceAtLeast(0) to it.crate.posY.coerceAtLeast(0) }
            } else null
        )

        // 2. Draw Subtle Shadows under occupied floor columns
        val visibleCrates = crates.filter { item ->
            val z = item.crate.posZ.coerceAtLeast(0)
            maxVisibleLayer == null || z <= maxVisibleLayer
        }

        val occupiedFootprints = visibleCrates
            .map { it.crate.posX.coerceAtLeast(0) to it.crate.posY.coerceAtLeast(0) }
            .toSet()

        val shadowColor = if (isDark) Color.Black.copy(alpha = 0.42f) else Color(0xFF0F2F2B).copy(alpha = 0.14f)
        occupiedFootprints.forEach { (fx, fy) ->
            val pad = 0.05f
            val quad = listOf(
                projector.project(fx + pad, fy + pad, 0.005f),
                projector.project(fx + 1f - pad, fy + pad, 0.005f),
                projector.project(fx + 1f - pad, fy + 1f - pad, 0.005f),
                projector.project(fx + pad, fy + 1f - pad, 0.005f)
            )
            drawQuad(quad, shadowColor)
        }

        // 3. Sort all visible crates back-to-front (exact Painter's Algorithm)
        val sortedCrates = visibleCrates.sortedBy { item ->
            val x = item.crate.posX.coerceAtLeast(0)
            val y = item.crate.posY.coerceAtLeast(0)
            val z = item.crate.posZ.coerceAtLeast(0)
            projector.depthOf(x + 0.5f, y + 0.5f, z + 0.5f)
        }

        // 4. Draw each 3D box
        sortedCrates.forEach { crateWithItems ->
            val crate = crateWithItems.crate
            val x = crate.posX.coerceAtLeast(0)
            val y = crate.posY.coerceAtLeast(0)
            val z = crate.posZ.coerceAtLeast(0)
            val isSelected = crate.id == selectedCrateId

            // Determine whether this box should become translucent (X-ray mode when another box is selected, or all boxes slightly X-ray if none selected)
            val isBlockingSelected = if (selectedCrate != null && !isSelected) {
                val sx = selectedCrate.crate.posX.coerceAtLeast(0)
                val sy = selectedCrate.crate.posY.coerceAtLeast(0)
                val sz = selectedCrate.crate.posZ.coerceAtLeast(0)
                // Above selected OR in front of selected (along positive Y or closer to camera)
                (x == sx && y == sy && z > sz) ||
                    (x == sx && y > sy) ||
                    (projector.depthOf(x + 0.5f, y + 0.5f, z + 0.5f) > projector.depthOf(sx + 0.5f, sy + 0.5f, sz + 0.5f))
            } else {
                false
            }

            val boxAlpha = when {
                isSelected -> 1.0f
                xrayMode && selectedCrate != null && isBlockingSelected -> 0.22f
                xrayMode && selectedCrate != null -> 0.45f
                xrayMode -> 0.58f
                else -> 1.0f
            }

            draw3DCrateBox(
                projector = projector,
                x = x,
                y = y,
                z = z,
                label = crate.code,
                itemCount = crateWithItems.items.size,
                isVerified = crate.isVerifiedInCurrentRound,
                isSelected = isSelected,
                alpha = boxAlpha,
                isDark = isDark,
                labelBgPaint = labelBgPaint,
                labelTextPaint = labelTextPaint
            )
        }

        // 5. Draw Ghost Wireframe Preview when user is editing target position
        if (isEditingPosition && ghostTarget != null) {
            drawGhostPreviewBox(
                projector = projector,
                target = ghostTarget,
                hasConflict = ghostHasConflict
            )
        }
    }
}

private fun DrawScope.drawWarehouseFloor(
    projector: Projector3D,
    grid: Warehouse3DGrid,
    isDark: Boolean,
    axisTextPaint: Paint,
    highlightCell: Pair<Int, Int>?
) {
    val floorFill = if (isDark) Color(0xFF152724) else Color(0xFFDDE7E4)
    val floorEdge = if (isDark) Color(0xFF0E1B19) else Color(0xFFC2D2CE)
    val gridLine = if (isDark) Color(0xFF2B4A45) else Color(0xFFA7BFBA)
    val backWallTint = if (isDark) Color(0xFF1E3A35) else Color(0xFFC7DBD6)

    // Base floor slab top
    val c00 = projector.project(0f, 0f, 0f)
    val c10 = projector.project(grid.cols.toFloat(), 0f, 0f)
    val c11 = projector.project(grid.cols.toFloat(), grid.rows.toFloat(), 0f)
    val c01 = projector.project(0f, grid.rows.toFloat(), 0f)

    // Subtle slab thickness on visible front/side borders
    val slabH = -0.14f
    val b00 = projector.project(0f, 0f, slabH)
    val b10 = projector.project(grid.cols.toFloat(), 0f, slabH)
    val b11 = projector.project(grid.cols.toFloat(), grid.rows.toFloat(), slabH)
    val b01 = projector.project(0f, grid.rows.toFloat(), slabH)

    if (projector.viewDirY > 0f) drawQuad(listOf(c01, c11, b11, b01), floorEdge)
    if (projector.viewDirY < 0f) drawQuad(listOf(c00, c10, b10, b00), floorEdge)
    if (projector.viewDirX > 0f) drawQuad(listOf(c10, c11, b11, b10), floorEdge)
    if (projector.viewDirX < 0f) drawQuad(listOf(c00, c01, b01, b00), floorEdge)

    drawQuad(listOf(c00, c10, c11, c01), floorFill)

    // Subtle back-wall indicator strip along row 0 (靠墙)
    val bw0 = projector.project(0f, 0f, 0f)
    val bw1 = projector.project(grid.cols.toFloat(), 0f, 0f)
    val bw2 = projector.project(grid.cols.toFloat(), 0f, 0.25f)
    val bw3 = projector.project(0f, 0f, 0.25f)
    drawQuad(listOf(bw0, bw1, bw2, bw3), backWallTint.copy(alpha = 0.55f))

    // Highlighted target floor cell during position editing
    if (highlightCell != null) {
        val (hx, hy) = highlightCell
        val hQuad = listOf(
            projector.project(hx.toFloat(), hy.toFloat(), 0.01f),
            projector.project(hx + 1f, hy.toFloat(), 0.01f),
            projector.project(hx + 1f, hy + 1f, 0.01f),
            projector.project(hx.toFloat(), hy + 1f, 0.01f)
        )
        drawQuad(hQuad, Color(0xFF14B8A6).copy(alpha = 0.26f))
    }

    // Floor Grid lines
    for (x in 0..grid.cols) {
        val p1 = projector.project(x.toFloat(), 0f, 0.005f)
        val p2 = projector.project(x.toFloat(), grid.rows.toFloat(), 0.005f)
        drawLine(
            color = gridLine,
            start = p1,
            end = p2,
            strokeWidth = if (x == 0 || x == grid.cols) 2.2f else 1.2f
        )
    }
    for (y in 0..grid.rows) {
        val p1 = projector.project(0f, y.toFloat(), 0.005f)
        val p2 = projector.project(grid.cols.toFloat(), y.toFloat(), 0.005f)
        drawLine(
            color = gridLine,
            start = p1,
            end = p2,
            strokeWidth = if (y == 0 || y == grid.rows) 2.2f else 1.2f
        )
    }

    // Floor axis labels (靠墙 / 门口 / 列号)
    val textColor = if (isDark) Color(0xFF94B8B1) else Color(0xFF3E5E58)
    axisTextPaint.color = textColor.toArgb()
    axisTextPaint.textSize = (projector.scaleAt(grid.cols / 2f, grid.rows.toFloat(), 0f) * 0.22f).coerceIn(19f, 34f)

    val frontCenter = projector.project(grid.cols / 2f, grid.rows + 0.52f, 0f)
    val backCenter = projector.project(grid.cols / 2f, -0.45f, 0f)
    drawContext.canvas.nativeCanvas.drawText("▲ 门口 / 前排", frontCenter.x, frontCenter.y, axisTextPaint)
    drawContext.canvas.nativeCanvas.drawText("靠墙 / 后排", backCenter.x, backCenter.y, axisTextPaint)

    // Column numbers along front edge & Row numbers along left edge
    val colPaintSize = (axisTextPaint.textSize * 0.84f).coerceIn(14f, 26f)
    axisTextPaint.textSize = colPaintSize
    val compactLabels = grid.cols > 8 || grid.rows > 8
    val colStep = when {
        grid.cols > 20 -> 5
        grid.cols > 12 -> 2
        else -> 1
    }
    for (x in 0 until grid.cols step colStep) {
        val colPos = projector.project(x + 0.5f, grid.rows + 0.22f, 0f)
        val label = if (compactLabels) "${x + 1}" else "${x + 1}列"
        drawContext.canvas.nativeCanvas.drawText(label, colPos.x, colPos.y, axisTextPaint)
    }
    val rowStep = when {
        grid.rows > 20 -> 5
        grid.rows > 12 -> 2
        else -> 1
    }
    for (y in 0 until grid.rows step rowStep) {
        val rowPos = projector.project(-0.32f, y + 0.5f, 0f)
        drawContext.canvas.nativeCanvas.drawText("${y + 1}排", rowPos.x, rowPos.y, axisTextPaint)
    }
}

private fun DrawScope.draw3DCrateBox(
    projector: Projector3D,
    x: Int,
    y: Int,
    z: Int,
    label: String,
    itemCount: Int,
    isVerified: Boolean,
    isSelected: Boolean,
    alpha: Float,
    isDark: Boolean,
    labelBgPaint: Paint,
    labelTextPaint: Paint
) {
    val gap = 0.055f
    val x0 = x + gap
    val x1 = x + 1f - gap
    val y0 = y + gap
    val y1 = y + 1f - gap
    val z0 = z.toFloat() + 0.01f
    val z1 = z + 0.94f

    // 8 corners
    val p000 = projector.project(x0, y0, z0)
    val p100 = projector.project(x1, y0, z0)
    val p110 = projector.project(x1, y1, z0)
    val p010 = projector.project(x0, y1, z0)
    val p001 = projector.project(x0, y0, z1)
    val p101 = projector.project(x1, y0, z1)
    val p111 = projector.project(x1, y1, z1)
    val p011 = projector.project(x0, y1, z1)

    // Elevation guide line when selected box is stacked above floor
    if (isSelected && z > 0) {
        val baseCenter = projector.project(x + 0.5f, y + 0.5f, 0.02f)
        val boxBottomCenter = projector.project(x + 0.5f, y + 0.5f, z0)
        drawLine(
            color = Color(0xFF2DD4BF).copy(alpha = 0.85f),
            start = baseCenter,
            end = boxBottomCenter,
            strokeWidth = 3f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
        )
    }

    // Color palette (warm tactile cardboard vs slate unverified vs bright teal selected)
    val (topColor, frontColor, sideColor, edgeColor) = when {
        isSelected -> QuadColors(
            top = Color(0xFF5EEAD4).copy(alpha = alpha),
            front = Color(0xFF14B8A6).copy(alpha = alpha),
            side = Color(0xFF0F766E).copy(alpha = alpha),
            edge = Color(0xFFFEF08A)
        )
        isVerified -> QuadColors(
            top = Color(0xFFF3C98B).copy(alpha = alpha),
            front = Color(0xFFD69E56).copy(alpha = alpha),
            side = Color(0xFFA67436).copy(alpha = alpha),
            edge = if (isDark) Color(0xFF5C3E18).copy(alpha = (alpha + 0.25f).coerceAtMost(1f))
            else Color(0xFF6B481D).copy(alpha = (alpha + 0.2f).coerceAtMost(1f))
        )
        else -> QuadColors(
            top = Color(0xFFB4C3D4).copy(alpha = alpha),
            front = Color(0xFF8196AC).copy(alpha = alpha),
            side = Color(0xFF5D7187).copy(alpha = alpha),
            edge = Color(0xFF334155).copy(alpha = (alpha + 0.25f).coerceAtMost(1f))
        )
    }

    val strokeWidth = if (isSelected) 4.2f else if (alpha < 0.5f) 1.8f else 2.0f

    // Draw visible vertical faces first, then top face
    // Front (+Y) or Back (-Y)
    val yFaceCenter: Offset?
    if (projector.viewDirY >= 0f) {
        val frontQuad = listOf(p010, p110, p111, p011)
        drawQuad(frontQuad, frontColor, edgeColor, strokeWidth)
        yFaceCenter = projector.project(x + 0.5f, y1, (z0 + z1) / 2f)
    } else {
        val backQuad = listOf(p000, p100, p101, p001)
        drawQuad(backQuad, frontColor, edgeColor, strokeWidth)
        yFaceCenter = projector.project(x + 0.5f, y0, (z0 + z1) / 2f)
    }

    // Right (+X) or Left (-X)
    val xFaceCenter: Offset?
    if (projector.viewDirX >= 0f) {
        val rightQuad = listOf(p100, p110, p111, p101)
        drawQuad(rightQuad, sideColor, edgeColor, strokeWidth)
        xFaceCenter = projector.project(x1, y + 0.5f, (z0 + z1) / 2f)
    } else {
        val leftQuad = listOf(p000, p010, p011, p001)
        drawQuad(leftQuad, sideColor, edgeColor, strokeWidth)
        xFaceCenter = projector.project(x0, y + 0.5f, (z0 + z1) / 2f)
    }

    // Top (+Z) face
    val topQuad = listOf(p001, p101, p111, p011)
    drawQuad(topQuad, topColor, edgeColor, strokeWidth)

    // Subtle cardboard packing tape seam on top face when opaque
    if (alpha >= 0.7f) {
        val tape0 = projector.project(x + 0.5f, y0 + 0.04f, z1)
        val tape1 = projector.project(x + 0.5f, y1 - 0.04f, z1)
        drawLine(
            color = if (isSelected) Color.White.copy(alpha = 0.45f) else Color(0xFF784E1B).copy(alpha = 0.25f),
            start = tape0,
            end = tape1,
            strokeWidth = (projector.scaleAt(x + 0.5f, y + 0.5f, z1) * 0.06f).coerceIn(2f, 5f)
        )
    }

    // Box Number Label — draw crisp badge on the most prominent visible face (top or front/side)
    val unitPx = projector.scaleAt(x + 0.5f, y + 0.5f, z + 0.5f)
    if (unitPx >= 18f && (alpha >= 0.45f || isSelected)) {
        val labelAnchor = when {
            projector.viewDirZ > 0.65f -> projector.project(x + 0.5f, y + 0.5f, z1)
            abs(projector.viewDirY) >= abs(projector.viewDirX) && yFaceCenter != null -> yFaceCenter
            xFaceCenter != null -> xFaceCenter
            else -> projector.project(x + 0.5f, y + 0.5f, z1)
        }
        drawBoxNumberBadge(
            anchor = labelAnchor,
            label = label,
            itemCount = itemCount,
            unitPx = unitPx,
            isSelected = isSelected,
            alpha = alpha,
            bgPaint = labelBgPaint,
            textPaint = labelTextPaint
        )
    }
}

private fun DrawScope.drawBoxNumberBadge(
    anchor: Offset,
    label: String,
    itemCount: Int,
    unitPx: Float,
    isSelected: Boolean,
    alpha: Float,
    bgPaint: Paint,
    textPaint: Paint
) {
    val textSize = (unitPx * 0.24f).coerceIn(14f, 36f)
    textPaint.textSize = textSize
    val textWidth = textPaint.measureText(label)
    val padH = textSize * 0.42f
    val padV = textSize * 0.24f
    val pillW = textWidth + padH * 2f
    val pillH = textSize + padV * 2f

    val bgAlpha = (alpha * if (isSelected) 0.96f else 0.84f).coerceIn(0.2f, 1f)
    bgPaint.color = if (isSelected) {
        Color(0xFF042F2E).copy(alpha = bgAlpha).toArgb()
    } else {
        Color(0xFF1C1917).copy(alpha = bgAlpha).toArgb()
    }
    textPaint.color = if (isSelected) {
        Color(0xFFFEF08A).copy(alpha = alpha).toArgb()
    } else {
        Color.White.copy(alpha = alpha).toArgb()
    }

    val rect = RectF(
        anchor.x - pillW / 2f,
        anchor.y - pillH / 2f,
        anchor.x + pillW / 2f,
        anchor.y + pillH / 2f
    )
    val corner = pillH * 0.34f
    val nativeCanvas = drawContext.canvas.nativeCanvas
    nativeCanvas.drawRoundRect(rect, corner, corner, bgPaint)

    val fm = textPaint.fontMetrics
    val baselineY = anchor.y - (fm.ascent + fm.descent) / 2f
    nativeCanvas.drawText(label, anchor.x, baselineY, textPaint)

    // Tiny item count dot below if zoomed in enough
    if (unitPx >= 78f && itemCount > 0) {
        textPaint.textSize = (textSize * 0.62f).coerceIn(13f, 20f)
        textPaint.color = Color(0xFFD6E8E4).copy(alpha = alpha * 0.9f).toArgb()
        nativeCanvas.drawText("${itemCount}品", anchor.x, rect.bottom + textPaint.textSize * 0.95f, textPaint)
    }
}

private fun DrawScope.drawGhostPreviewBox(
    projector: Projector3D,
    target: GridPos3D,
    hasConflict: Boolean
) {
    val gap = 0.04f
    val x0 = target.x + gap
    val x1 = target.x + 1f - gap
    val y0 = target.y + gap
    val y1 = target.y + 1f - gap
    val z0 = target.z.toFloat() + 0.01f
    val z1 = target.z + 0.94f

    val p000 = projector.project(x0, y0, z0)
    val p100 = projector.project(x1, y0, z0)
    val p110 = projector.project(x1, y1, z0)
    val p010 = projector.project(x0, y1, z0)
    val p001 = projector.project(x0, y0, z1)
    val p101 = projector.project(x1, y0, z1)
    val p111 = projector.project(x1, y1, z1)
    val p011 = projector.project(x0, y1, z1)

    val accent = if (hasConflict) Color(0xFFF59E0B) else Color(0xFF22C55E)
    val fill = accent.copy(alpha = 0.20f)
    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))

    drawQuad(listOf(p001, p101, p111, p011), fill)
    val edges = listOf(
        p000 to p100, p100 to p110, p110 to p010, p010 to p000,
        p001 to p101, p101 to p111, p111 to p011, p011 to p001,
        p000 to p001, p100 to p101, p110 to p111, p010 to p011
    )
    edges.forEach { (a, b) ->
        drawLine(
            color = accent,
            start = a,
            end = b,
            strokeWidth = 3.2f,
            cap = StrokeCap.Round,
            pathEffect = dash
        )
    }
}

private data class QuadColors(
    val top: Color,
    val front: Color,
    val side: Color,
    val edge: Color
)

private fun DrawScope.drawQuad(
    points: List<Offset>,
    fillColor: Color,
    strokeColor: Color? = null,
    strokeWidth: Float = 1.5f
) {
    if (points.size < 3) return
    val path = Path().apply {
        moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) {
            lineTo(points[i].x, points[i].y)
        }
        close()
    }
    drawPath(path = path, color = fillColor, style = Fill)
    if (strokeColor != null) {
        drawPath(
            path = path,
            color = strokeColor,
            style = Stroke(width = strokeWidth, join = StrokeJoin.Round)
        )
    }
}

private fun buildHitBoxes(
    crates: List<CrateWithItems>,
    projector: Projector3D
): List<ProjectedBoxHit> {
    return crates.map { item ->
        val x = item.crate.posX.coerceAtLeast(0)
        val y = item.crate.posY.coerceAtLeast(0)
        val z = item.crate.posZ.coerceAtLeast(0)
        val gap = 0.04f
        val x0 = x + gap
        val x1 = x + 1f - gap
        val y0 = y + gap
        val y1 = y + 1f - gap
        val z0 = z.toFloat()
        val z1 = z + 0.96f

        val p000 = projector.project(x0, y0, z0)
        val p100 = projector.project(x1, y0, z0)
        val p110 = projector.project(x1, y1, z0)
        val p010 = projector.project(x0, y1, z0)
        val p001 = projector.project(x0, y0, z1)
        val p101 = projector.project(x1, y0, z1)
        val p111 = projector.project(x1, y1, z1)
        val p011 = projector.project(x0, y1, z1)

        val faces = buildList {
            add(listOf(p001, p101, p111, p011))
            if (projector.viewDirY >= 0f) add(listOf(p010, p110, p111, p011))
            else add(listOf(p000, p100, p101, p001))
            if (projector.viewDirX >= 0f) add(listOf(p100, p110, p111, p101))
            else add(listOf(p000, p010, p011, p001))
        }
        ProjectedBoxHit(
            crateId = item.crate.id,
            depth = projector.depthOf(x + 0.5f, y + 0.5f, z + 0.5f),
            faces = faces
        )
    }
}

private fun buildFloorCells(
    grid: Warehouse3DGrid,
    projector: Projector3D
): List<FloorCellHit> {
    val cells = ArrayList<FloorCellHit>(grid.cols * grid.rows)
    for (y in 0 until grid.rows) {
        for (x in 0 until grid.cols) {
            cells.add(
                FloorCellHit(
                    x = x,
                    y = y,
                    quad = listOf(
                        projector.project(x.toFloat(), y.toFloat(), 0f),
                        projector.project(x + 1f, y.toFloat(), 0f),
                        projector.project(x + 1f, y + 1f, 0f),
                        projector.project(x.toFloat(), y + 1f, 0f)
                    )
                )
            )
        }
    }
    return cells
}

private fun isPointInPolygon(point: Offset, polygon: List<Offset>): Boolean {
    var inside = false
    var j = polygon.lastIndex
    for (i in polygon.indices) {
        val pi = polygon[i]
        val pj = polygon[j]
        val intersect = ((pi.y > point.y) != (pj.y > point.y)) &&
            (point.x < (pj.x - pi.x) * (point.y - pi.y) / ((pj.y - pi.y).takeIf { it != 0f } ?: 0.0001f) + pi.x)
        if (intersect) inside = !inside
        j = i
    }
    return inside
}

private fun normalizeDegrees(deg: Float): Float {
    var res = deg % 360f
    if (res > 180f) res -= 360f
    if (res < -180f) res += 360f
    return res
}
