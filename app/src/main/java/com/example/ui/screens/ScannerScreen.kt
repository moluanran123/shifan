package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.CrateWithItems
import com.example.data.MovementType
import com.example.data.ProductEntity
import com.example.ui.ProductPrefill
import com.example.ui.ScanLookupOutcome
import com.example.ui.ScanMode
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalWmsColors
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@Composable
fun ScannerScreen(
    scanMode: ScanMode,
    verifiedCount: Int,
    totalCount: Int,
    scanOutcome: ScanLookupOutcome?,
    onModeChange: (ScanMode) -> Unit,
    onCodeScanned: (String) -> Unit,
    onClearOutcome: () -> Unit,
    onRegisterNewProduct: (ProductPrefill) -> Unit,
    onEditProduct: (ProductEntity) -> Unit,
    onQuickStockAction: (MovementType, ProductEntity) -> Unit,
    onOpenQrLabel: (ProductEntity) -> Unit,
    onEditCrate: (CrateWithItems) -> Unit,
    onCreateCrate: (String) -> Unit,
    onOpenCrateQr: (CrateWithItems) -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var torchEnabled by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var showManualDialog by remember { mutableStateOf(false) }
    var lastScannedTime by remember { mutableLongStateOf(0L) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A1412))
    ) {
        if (hasCameraPermission) {
            CameraBarcodePreview(
                isPaused = scanOutcome != null || showManualDialog,
                onCameraReady = { cam -> cameraRef = cam },
                onBarcodeDetected = { raw ->
                    val now = System.currentTimeMillis()
                    if (now - lastScannedTime > 1500L) {
                        lastScannedTime = now
                        onCodeScanned(raw)
                    }
                }
            )
            ScannerReticleOverlay()
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "需要相机权限以扫描条码与二维码",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "授权后可直接扫描贴在货箱上的二维码确认在仓，或扫商品条形码自动建档；也可先使用下方手动输码。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("request_camera_permission_button")
                ) {
                    Text("开启相机权限")
                }
            }
        }

        // Top Bar, Progress Pill & Mode Selector
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.5f)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("scanner_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = Color.White
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = "本轮已扫在仓：$verifiedCount / $totalCount 款",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = Color(0xFF66D9C9)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.5f)
                ) {
                    IconButton(
                        onClick = {
                            val next = !torchEnabled
                            torchEnabled = next
                            cameraRef?.cameraControl?.enableTorch(next)
                        },
                        modifier = Modifier.testTag("scanner_torch_button")
                    ) {
                        Icon(
                            imageVector = if (torchEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                            contentDescription = if (torchEnabled) "关闭手电筒" else "开启手电筒",
                            tint = if (torchEnabled) Color(0xFFFBBF24) else Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                ScanMode.entries.forEach { mode ->
                    FilterChip(
                        selected = scanMode == mode,
                        onClick = { onModeChange(mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("scan_mode_${mode.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.Black.copy(alpha = 0.52f),
                            labelColor = Color.White,
                            selectedContainerColor = Color(0xFFF59E0B),
                            selectedLabelColor = Color(0xFF18201E)
                        )
                    )
                }
            }
        }

        // Bottom Controls / Scan Result Card
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (scanOutcome == null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.62f)
                ) {
                    Text(
                        text = scanMode.hint,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                FilledTonalButton(
                    onClick = { showManualDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("manual_code_entry_button"),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White.copy(alpha = 0.92f),
                        contentColor = Color(0xFF0D5C54)
                    )
                ) {
                    Icon(Icons.Filled.Keyboard, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("手动输入条形码 / 粘贴货箱二维码", fontWeight = FontWeight.SemiBold)
                }
            } else {
                ScanOutcomeCard(
                    outcome = scanOutcome,
                    onContinueScan = onClearOutcome,
                    onRegisterNew = onRegisterNewProduct,
                    onEditProduct = { product ->
                        onClearOutcome()
                        onClose()
                        onEditProduct(product)
                    },
                    onQuickStock = { type, product ->
                        onClearOutcome()
                        onClose()
                        onQuickStockAction(type, product)
                    },
                    onOpenQr = { product ->
                        onClearOutcome()
                        onClose()
                        onOpenQrLabel(product)
                    },
                    onEditCrate = { crate ->
                        onClearOutcome()
                        onClose()
                        onEditCrate(crate)
                    },
                    onCreateCrate = { code ->
                        onClearOutcome()
                        onClose()
                        onCreateCrate(code)
                    },
                    onOpenCrateQr = { crate ->
                        onClearOutcome()
                        onClose()
                        onOpenCrateQr(crate)
                    }
                )
            }
        }
    }

    if (showManualDialog) {
        ManualCodeInputDialog(
            onDismiss = { showManualDialog = false },
            onSubmit = { code ->
                showManualDialog = false
                onCodeScanned(code)
            }
        )
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraBarcodePreview(
    isPaused: Boolean,
    onCameraReady: (Camera) -> Unit,
    onBarcodeDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_DATA_MATRIX
            )
            .build()
        BarcodeScanning.getClient(options)
    }

    var pausedState by remember { mutableStateOf(isPaused) }
    pausedState = isPaused

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            runCatching {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { imageAnalysis ->
                        imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                            if (pausedState) {
                                imageProxy.close()
                                return@setAnalyzer
                            }
                            val mediaImage = imageProxy.image
                            if (mediaImage != null) {
                                val inputImage = InputImage.fromMediaImage(
                                    mediaImage,
                                    imageProxy.imageInfo.rotationDegrees
                                )
                                scanner.process(inputImage)
                                    .addOnSuccessListener { barcodes ->
                                        val first = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                                        first?.rawValue?.let(onBarcodeDetected)
                                    }
                                    .addOnCompleteListener {
                                        imageProxy.close()
                                    }
                            } else {
                                imageProxy.close()
                            }
                        }
                    }

                cameraProvider.unbindAll()
                val cam = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
                onCameraReady(cam)
            }.onFailure { err ->
                Log.w("ScannerScreen", "Camera binding failed: ${err.message}")
            }
        }
        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            runCatching { cameraProviderFuture.get().unbindAll() }
            scanner.close()
            analysisExecutor.shutdown()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun ScannerReticleOverlay() {
    val infinite = rememberInfiniteTransition(label = "scan_line")
    val lineProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_line_y"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val boxWidth = (size.width * 0.74f).coerceAtMost(320.dp.toPx())
        val boxHeight = boxWidth * 0.78f
        val left = (size.width - boxWidth) / 2f
        val top = (size.height - boxHeight) / 2f - 28.dp.toPx()

        drawRect(color = Color.Black.copy(alpha = 0.52f))
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(boxWidth, boxHeight),
            cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
            blendMode = BlendMode.Clear
        )
        drawRoundRect(
            color = Color(0xFF66D9C9),
            topLeft = Offset(left, top),
            size = Size(boxWidth, boxHeight),
            cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
            style = Stroke(width = 3.dp.toPx())
        )
        val scanY = top + 18.dp.toPx() + (boxHeight - 36.dp.toPx()) * lineProgress
        drawLine(
            color = Color(0xFFF59E0B),
            start = Offset(left + 16.dp.toPx(), scanY),
            end = Offset(left + boxWidth - 16.dp.toPx(), scanY),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun ScanOutcomeCard(
    outcome: ScanLookupOutcome,
    onContinueScan: () -> Unit,
    onRegisterNew: (ProductPrefill) -> Unit,
    onEditProduct: (ProductEntity) -> Unit,
    onQuickStock: (MovementType, ProductEntity) -> Unit,
    onOpenQr: (ProductEntity) -> Unit,
    onEditCrate: (CrateWithItems) -> Unit,
    onCreateCrate: (String) -> Unit,
    onOpenCrateQr: (CrateWithItems) -> Unit
) {
    val wmsColors = LocalWmsColors.current

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (outcome) {
                is ScanLookupOutcome.MatchedProduct -> {
                    val product = outcome.product
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = wmsColors.inboundContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = wmsColors.inbound,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (outcome.fromWarehouseQr) "已确认在仓（货箱二维码）" else "已确认在仓（商品条码）",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = wmsColors.inbound
                                )
                            }
                        }
                        StatusPill(
                            text = "${product.zone.shortTitle} · ${product.binLocation}",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            monospace = true
                        )
                    }

                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${product.spec.ifBlank { "标准件" }} · SKU ${product.sku}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${product.quantity} ${product.unit}",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Primary button: immediately scan next crate!
                    Button(
                        onClick = onContinueScan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("scan_continue_next_button")
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("继续扫下一个货箱", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onEditProduct(product) },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("scan_edit_product_button")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("编辑", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { onQuickStock(MovementType.INBOUND, product) },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("scan_quick_inbound_button")
                        ) {
                            Icon(Icons.Filled.SouthWest, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("入库", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { onQuickStock(MovementType.ADJUST, product) },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("scan_quick_adjust_button")
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("改数", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { onOpenQr(product) },
                            modifier = Modifier
                                .weight(0.95f)
                                .height(44.dp)
                        ) {
                            Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("码", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                is ScanLookupOutcome.MatchedCrate -> {
                    val crateItem = outcome.crateWithItems
                    val crate = crateItem.crate
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = wmsColors.inboundContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = wmsColors.inbound,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "已确认在仓（动态混装箱）",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = wmsColors.inbound
                                )
                            }
                        }
                        StatusPill(
                            text = "${crate.code} · ${crate.binLocation}",
                            containerColor = Color(0xFFFEF3C7),
                            contentColor = Color(0xFF92400E),
                            monospace = true
                        )
                    }

                    Text(
                        text = crate.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    if (crateItem.items.isEmpty()) {
                        Text(
                            text = "此箱当前为空，点击下方按钮立即录入箱内商品。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                crateItem.items.take(5).forEach { line ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = line.itemName,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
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
                                if (crateItem.items.size > 5) {
                                    Text(
                                        text = "… 等共 ${crateItem.items.size} 种商品",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { onEditCrate(crateItem) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("scan_edit_crate_contents_button")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("编辑箱内商品（增删 / 改数量）", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onContinueScan,
                            modifier = Modifier
                                .weight(1.3f)
                                .height(44.dp)
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("继续扫下一箱")
                        }
                        OutlinedButton(
                            onClick = { onOpenCrateQr(crateItem) },
                            modifier = Modifier
                                .weight(0.9f)
                                .height(44.dp)
                        ) {
                            Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("箱码")
                        }
                    }
                }

                is ScanLookupOutcome.UnregisteredCrateCode -> {
                    StatusPill(
                        text = "发现新动态混装箱码",
                        containerColor = Color(0xFFFEF3C7),
                        contentColor = Color(0xFF92400E)
                    )
                    Text(
                        text = outcome.crateCode,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "本机尚未绑定此箱号，点击下方按钮立即建立并往箱内添加多种商品。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onContinueScan,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("继续扫码")
                        }
                        Button(
                            onClick = { onCreateCrate(outcome.crateCode) },
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("scan_create_crate_button")
                        ) {
                            Icon(Icons.Filled.AddBox, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("立即绑定并编辑")
                        }
                    }
                }

                is ScanLookupOutcome.NewBarcode -> {
                    val info = outcome.lookupInfo
                    StatusPill(
                        text = when {
                            outcome.isLookingUp -> "正在查询免费商品条码库…"
                            info != null -> "已自动识别商品名 · 免费库"
                            else -> "发现新商品条形码"
                        },
                        containerColor = if (info != null) wmsColors.inboundContainer else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (info != null) wmsColors.inbound else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = info?.name ?: outcome.barcode,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = if (info != null) MaterialTheme.typography.titleLarge.fontFamily else JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    if (info != null) {
                        Text(
                            text = "条码：${outcome.barcode}" +
                                (if (info.spec.isNotBlank()) " · 规格：${info.spec}" else "") +
                                " · 建议库区：${info.suggestedZone.shortTitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (outcome.isLookingUp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "正在联网匹配商品名称与规格，您也可直接手动录入…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(
                            text = "免费条码库暂未收录此条码，点击下方按钮自动带入条形码，手动填写一次商品名即可生成货箱二维码。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onContinueScan,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("重新扫码")
                        }
                        Button(
                            onClick = {
                                onRegisterNew(
                                    ProductPrefill(
                                        barcode = outcome.barcode,
                                        sku = outcome.suggestedSku,
                                        name = info?.name.orEmpty(),
                                        spec = info?.spec.orEmpty(),
                                        category = info?.category.orEmpty(),
                                        zone = info?.suggestedZone
                                    )
                                )
                            },
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("scan_register_new_product_button")
                        ) {
                            Icon(Icons.Filled.AddBox, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (info != null) "确认带入建档" else "自动录入建档")
                        }
                    }
                }

                is ScanLookupOutcome.UnregisteredCrateQr -> {
                    val qr = outcome.qr
                    StatusPill(
                        text = "识别到货箱二维码（未在本机建档）",
                        containerColor = wmsColors.warningContainer,
                        contentColor = wmsColors.warning
                    )
                    Text(
                        text = qr.embeddedName.ifBlank { "未知货箱商品" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "规格：${qr.embeddedSpec.ifBlank { "标准件" }} · 库区：${qr.embeddedZone.ifBlank { "待定" }} · 货位：${qr.embeddedBin.ifBlank { "待定" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "SKU: ${qr.sku.ifBlank { outcome.suggestedSku }}  条码: ${qr.barcode.ifBlank { "无" }}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onContinueScan,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("继续扫码")
                        }
                        Button(
                            onClick = {
                                onRegisterNew(
                                    ProductPrefill(
                                        barcode = qr.barcode,
                                        sku = outcome.suggestedSku,
                                        name = qr.embeddedName,
                                        spec = qr.embeddedSpec,
                                        binLocation = qr.embeddedBin,
                                        unit = qr.embeddedUnit.ifBlank { "箱" }
                                    )
                                )
                            },
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("scan_import_qr_crate_button")
                        ) {
                            Text("一键录入本仓")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualCodeInputDialog(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var codeText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("手动输入条形码 / 二维码") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "可输入商品 13 位条形码（如 6923644271015）、SKU、混装箱号（如 BOX-001）或粘贴二维码内容。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = codeText,
                    onValueChange = { codeText = it },
                    label = { Text("条形码 / SKU / 二维码内容") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_barcode_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (codeText.isNotBlank()) onSubmit(codeText.trim()) },
                enabled = codeText.isNotBlank(),
                modifier = Modifier.testTag("manual_barcode_confirm")
            ) {
                Text("立即识别")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
