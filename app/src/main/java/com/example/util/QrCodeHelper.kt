package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.CrateWithItems
import com.example.data.ProductEntity
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.net.URLEncoder

sealed interface ScannedCodeResult {
    data class DynamicCrateQr(
        val crateCode: String,
        val rawValue: String
    ) : ScannedCodeResult

    data class WarehouseQr(
        val productId: Long?,
        val sku: String,
        val barcode: String,
        val embeddedName: String,
        val embeddedSpec: String,
        val embeddedZone: String,
        val embeddedBin: String,
        val embeddedUnit: String,
        val rawValue: String
    ) : ScannedCodeResult

    data class ProductBarcode(
        val barcode: String
    ) : ScannedCodeResult
}

object QrCodeHelper {
    private const val QR_ITEM_PREFIX = "WMS://ITEM?"
    private const val QR_CRATE_PREFIX = "WMS://CRATE?"

    /**
     * Dynamic multi-item crate QR: stores ONLY the stable crate code ("活码").
     * The items inside the crate live in the database and can be edited anytime after scanning!
     */
    fun buildDynamicCrateQrPayload(crateCode: String): String {
        val encCode = URLEncoder.encode(crateCode.trim(), "UTF-8")
        return "${QR_CRATE_PREFIX}code=$encCode"
    }

    /**
     * Single-product QR: includes stable database id + SKU + barcode so editing product details
     * immediately reflects on the next scan without reprinting the sticker.
     */
    fun buildCrateQrPayload(product: ProductEntity): String {
        fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
        return buildString {
            append(QR_ITEM_PREFIX)
            append("id=").append(product.id)
            append("&sku=").append(enc(product.sku))
            append("&bc=").append(enc(product.barcode))
            append("&name=").append(enc(product.name))
            append("&unit=").append(enc(product.unit))
        }
    }

    fun parseScannedCode(rawValue: String): ScannedCodeResult {
        val trimmed = rawValue.trim()
        if (trimmed.startsWith(QR_CRATE_PREFIX, ignoreCase = true)) {
            val params = parseQueryParams(trimmed.substringAfter("?", ""))
            val code = params["code"].orEmpty().trim()
            if (code.isNotBlank()) {
                return ScannedCodeResult.DynamicCrateQr(crateCode = code, rawValue = trimmed)
            }
        }
        if (trimmed.startsWith(QR_ITEM_PREFIX, ignoreCase = true)) {
            val params = parseQueryParams(trimmed.substringAfter("?", ""))
            return ScannedCodeResult.WarehouseQr(
                productId = params["id"]?.toLongOrNull(),
                sku = params["sku"].orEmpty(),
                barcode = params["bc"].orEmpty(),
                embeddedName = params["name"].orEmpty(),
                embeddedSpec = params["spec"].orEmpty(),
                embeddedZone = params["zone"].orEmpty(),
                embeddedBin = params["bin"].orEmpty(),
                embeddedUnit = params["unit"].orEmpty(),
                rawValue = trimmed
            )
        }
        return ScannedCodeResult.ProductBarcode(barcode = trimmed)
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        val params = mutableMapOf<String, String>()
        query.split("&").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = pair.substring(0, idx)
                val value = runCatching {
                    URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                }.getOrDefault(pair.substring(idx + 1))
                params[key] = value
            }
        }
        return params
    }

    fun generateQrBitmap(content: String, sizePx: Int = 520): Bitmap? {
        return runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            val fg = Color.parseColor("#0B2E29")
            val bg = Color.WHITE
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix.get(x, y)) fg else bg
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }

    fun renderStickerBitmap(product: ProductEntity): Bitmap {
        val width = 760
        val height = 920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        canvas.drawColor(Color.WHITE)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D5C54")
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawRoundRect(RectF(18f, 18f, width - 18f, height - 18f), 28f, 28f, borderPaint)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D5C54")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(18f, 18f, width - 18f, 132f), 28f, 28f, headerPaint)
        canvas.drawRect(18f, 92f, width - 18f, 132f, headerPaint)

        val headerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("商品二维码", width / 2f, 92f, headerTitlePaint)

        val qrSize = 480
        val qrPayload = buildCrateQrPayload(product)
        val qrBitmap = generateQrBitmap(qrPayload, qrSize)
        if (qrBitmap != null) {
            val left = (width - qrSize) / 2f
            canvas.drawBitmap(qrBitmap, left, 174f, null)
        }

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D5CFC3")
            strokeWidth = 2f
        }
        canvas.drawLine(48f, 686f, width - 48f, 686f, dividerPaint)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18201E")
            textSize = 48f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleText = if (product.name.length > 14) product.name.take(14) + "…" else product.name
        canvas.drawText(titleText, width / 2f, 768f, namePaint)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 28f
            textAlign = Paint.Align.CENTER
        }
        val qtyHint = if (product.quantity > 0) "当前 ${product.quantity}${product.unit} · 扫码可随时编辑" else "扫码确认在仓或编辑商品"
        canvas.drawText(qtyHint, width / 2f, 848f, footerPaint)

        return bitmap
    }

    fun renderDynamicCrateStickerBitmap(crateWithItems: CrateWithItems): Bitmap {
        val crate = crateWithItems.crate
        val width = 760
        val height = 920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        canvas.drawColor(Color.WHITE)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D5C54")
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawRoundRect(RectF(18f, 18f, width - 18f, height - 18f), 28f, 28f, borderPaint)

        // Huge clear box number banner: e.g. "6号箱"
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D5C54")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(18f, 18f, width - 18f, 160f), 28f, 28f, headerPaint)
        canvas.drawRect(18f, 116f, width - 18f, 160f, headerPaint)

        val boxNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 72f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(crate.code, width / 2f, 114f, boxNumPaint)

        val qrSize = 500
        val qrPayload = buildDynamicCrateQrPayload(crate.code)
        val qrBitmap = generateQrBitmap(qrPayload, qrSize)
        if (qrBitmap != null) {
            val left = (width - qrSize) / 2f
            canvas.drawBitmap(qrBitmap, left, 198f, null)
        }

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D5CFC3")
            strokeWidth = 2f
        }
        canvas.drawLine(48f, 730f, width - 48f, 730f, dividerPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18201E")
            textSize = 44f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bottomTitle = if (crate.title.isNotBlank() && crate.title != crate.code) crate.title else crate.code
        canvas.drawText(
            if (bottomTitle.length > 14) bottomTitle.take(14) + "…" else bottomTitle,
            width / 2f,
            804f,
            labelPaint
        )

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 28f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("扫码查看 / 随时编辑箱内商品", width / 2f, 868f, footerPaint)

        return bitmap
    }

    fun saveStickerToGallery(context: Context, product: ProductEntity): Result<String> =
        saveBitmapToGallery(
            context = context,
            bitmap = renderStickerBitmap(product),
            fileName = "WMS_ITEM_${product.id}_${System.currentTimeMillis()}.png",
            fallbackShare = { shareStickerImage(context, product) }
        )

    fun saveDynamicCrateStickerToGallery(context: Context, crateWithItems: CrateWithItems): Result<String> =
        saveBitmapToGallery(
            context = context,
            bitmap = renderDynamicCrateStickerBitmap(crateWithItems),
            fileName = "WMS_BOX_${crateWithItems.crate.id}_${System.currentTimeMillis()}.png",
            fallbackShare = { shareDynamicCrateStickerImage(context, crateWithItems) }
        )

    private fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        fallbackShare: () -> Result<Unit>
    ): Result<String> {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SupermarketWMS")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri: Uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("无法创建相册图片")
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } ?: error("无法写入相册")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "二维码标签已保存到相册（SupermarketWMS）"
            } else {
                fallbackShare().getOrThrow()
                "已生成标签图片，请选择打印或保存应用"
            }
        }
    }

    fun shareStickerImage(context: Context, product: ProductEntity): Result<Unit> =
        shareBitmap(
            context = context,
            bitmap = renderStickerBitmap(product),
            safeName = "label_item_${product.id}.png",
            subject = "商品二维码 - ${product.name}",
            text = "【超市仓管】${product.name} 二维码标签"
        )

    fun shareDynamicCrateStickerImage(context: Context, crateWithItems: CrateWithItems): Result<Unit> =
        shareBitmap(
            context = context,
            bitmap = renderDynamicCrateStickerBitmap(crateWithItems),
            safeName = "label_box_${crateWithItems.crate.id}.png",
            subject = "${crateWithItems.crate.code} 二维码",
            text = "【超市仓管】${crateWithItems.crate.code} 活码贴纸，扫码可随时编辑箱内商品"
        )

    private fun shareBitmap(
        context: Context,
        bitmap: Bitmap,
        safeName: String,
        subject: String,
        text: String
    ): Result<Unit> {
        return runCatching {
            val dir = File(context.cacheDir, "qr_labels").apply { mkdirs() }
            val file = File(dir, safeName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, text)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "分享或打印二维码标签").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }
}
