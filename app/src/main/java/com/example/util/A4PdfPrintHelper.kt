package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.CrateWithItems
import com.example.data.ProductEntity
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

enum class A4LabelGrid(
    val title: String,
    val subtitle: String,
    val cols: Int,
    val rows: Int
) {
    GRID_3X4("12 格标准大标签 (3×4)", "大号清晰，远距离易扫", 3, 4),
    GRID_3X6("18 格省纸紧凑版 (3×6)", "一页多打，适合中小货箱", 3, 6);

    val perPage: Int get() = cols * rows
}

data class A4PrintableLabel(
    val cacheKey: String,
    val qrPayload: String,
    val headerTitle: String,
    val badgeText: String,
    val title: String,
    val subtitle: String,
    val footerCode: String,
    val isDynamicCrate: Boolean = false
) {
    companion object {
        fun fromProduct(product: ProductEntity): A4PrintableLabel = A4PrintableLabel(
            cacheKey = "P_${product.id}",
            qrPayload = QrCodeHelper.buildCrateQrPayload(product),
            headerTitle = product.zone.title,
            badgeText = product.binLocation.ifBlank { "待定位" },
            title = product.name,
            subtitle = product.spec.ifBlank { "单位：${product.unit}" },
            footerCode = "SKU:${product.sku}  ${if (product.barcode.isNotBlank()) product.barcode.takeLast(8) else ""}".trim(),
            isDynamicCrate = false
        )

        fun fromCrate(crateWithItems: CrateWithItems): A4PrintableLabel {
            val crate = crateWithItems.crate
            val sub = if (crateWithItems.items.isEmpty()) {
                "活码可复用 · 扫码随时录入多品"
            } else {
                "活码·含${crateWithItems.items.size}种货 · 扫码可改"
            }
            return A4PrintableLabel(
                cacheKey = "C_${crate.id}_${crate.code}",
                qrPayload = QrCodeHelper.buildDynamicCrateQrPayload(crate.code),
                headerTitle = "动态混装箱 · ${crate.zone.shortTitle}",
                badgeText = crate.code,
                title = crate.title,
                subtitle = sub,
                footerCode = "货位:${crate.binLocation.ifBlank { "待定" }} · 扫码改内容",
                isDynamicCrate = true
            )
        }
    }
}

data class PrintLabelEntry(
    val label: A4PrintableLabel,
    val copies: Int
)

object A4PdfPrintHelper {
    // Standard ISO A4 size in PostScript points (72 dpi -> 210mm x 297mm)
    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842

    fun generateA4PdfFile(
        context: Context,
        items: List<PrintLabelEntry>,
        grid: A4LabelGrid
    ): Result<File> = runCatching {
        val expanded = buildList {
            items.forEach { item ->
                repeat(item.copies.coerceAtLeast(0)) { add(item.label) }
            }
        }
        require(expanded.isNotEmpty()) { "请至少选择 1 张要打印的标签" }

        val pdf = PdfDocument()
        val totalPages = (expanded.size + grid.perPage - 1) / grid.perPage

        val marginX = 24f
        val topHeaderHeight = 30f
        val marginBottom = 22f
        val gap = 8f

        val usableWidth = A4_WIDTH_PT - marginX * 2
        val usableHeight = A4_HEIGHT_PT - topHeaderHeight - marginBottom
        val cellW = (usableWidth - gap * (grid.cols - 1)) / grid.cols
        val cellH = (usableHeight - gap * (grid.rows - 1)) / grid.rows

        val cutBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9CA3AF")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
            pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
        }
        val productHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D5C54")
            style = Paint.Style.FILL
        }
        val crateHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B45309")
            style = Paint.Style.FILL
        }
        val pageMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 9.5f
        }
        val zonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (grid == A4LabelGrid.GRID_3X4) 9.2f else 8.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val binBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
            style = Paint.Style.FILL
        }
        val crateBadgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FEF3C7")
            style = Paint.Style.FILL
        }
        val binTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18201E")
            textSize = if (grid == A4LabelGrid.GRID_3X4) 9.2f else 8.2f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = if (grid == A4LabelGrid.GRID_3X4) 11.2f else 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = if (grid == A4LabelGrid.GRID_3X4) 8.0f else 7.0f
        }
        val productMonoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D5C54")
            textSize = if (grid == A4LabelGrid.GRID_3X4) 7.8f else 6.8f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val crateMonoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B45309")
            textSize = if (grid == A4LabelGrid.GRID_3X4) 7.8f else 6.8f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        val qrCache = mutableMapOf<String, android.graphics.Bitmap?>()

        for (pageIndex in 0 until totalPages) {
            val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, pageIndex + 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            canvas.drawText(
                "超市仓管 · A4 货箱二维码拼版标签（沿虚线裁剪粘贴 · 支持扫码编辑）  第 ${pageIndex + 1}/$totalPages 页",
                marginX,
                20f,
                pageMetaPaint
            )

            val startIdx = pageIndex * grid.perPage
            val endIdx = minOf(startIdx + grid.perPage, expanded.size)

            for (i in startIdx until endIdx) {
                val localIdx = i - startIdx
                val row = localIdx / grid.cols
                val col = localIdx % grid.cols
                val left = marginX + col * (cellW + gap)
                val top = topHeaderHeight + row * (cellH + gap)
                val label = expanded[i]

                val qrBitmap = qrCache.getOrPut(label.cacheKey) {
                    QrCodeHelper.generateQrBitmap(
                        content = label.qrPayload,
                        sizePx = 360
                    )
                }

                drawLabelCell(
                    canvas = canvas,
                    label = label,
                    qrBitmap = qrBitmap,
                    left = left,
                    top = top,
                    width = cellW,
                    height = cellH,
                    grid = grid,
                    cutBorderPaint = cutBorderPaint,
                    headerBarPaint = if (label.isDynamicCrate) crateHeaderPaint else productHeaderPaint,
                    zonePaint = zonePaint,
                    binBgPaint = if (label.isDynamicCrate) crateBadgeBgPaint else binBgPaint,
                    binTextPaint = binTextPaint,
                    namePaint = namePaint,
                    subPaint = subPaint,
                    monoPaint = if (label.isDynamicCrate) crateMonoPaint else productMonoPaint
                )
            }
            pdf.finishPage(page)
        }

        val dir = File(context.cacheDir, "qr_labels").apply { mkdirs() }
        val outFile = File(dir, "SupermarketWMS_A4_Labels_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { fos ->
            pdf.writeTo(fos)
        }
        pdf.close()
        outFile
    }

    private fun drawLabelCell(
        canvas: Canvas,
        label: A4PrintableLabel,
        qrBitmap: android.graphics.Bitmap?,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        grid: A4LabelGrid,
        cutBorderPaint: Paint,
        headerBarPaint: Paint,
        zonePaint: Paint,
        binBgPaint: Paint,
        binTextPaint: Paint,
        namePaint: TextPaint,
        subPaint: Paint,
        monoPaint: Paint
    ) {
        val rect = RectF(left, top, left + width, top + height)
        canvas.drawRoundRect(rect, 6f, 6f, cutBorderPaint)

        val headerH = if (grid == A4LabelGrid.GRID_3X4) 22f else 18f
        canvas.drawRoundRect(RectF(left, top, left + width, top + headerH), 6f, 6f, headerBarPaint)
        canvas.drawRect(left, top + headerH - 6f, left + width, top + headerH, headerBarPaint)

        canvas.drawText(
            if (label.headerTitle.length > 9) label.headerTitle.take(9) else label.headerTitle,
            left + 6f,
            top + headerH * 0.70f,
            zonePaint
        )

        val binPillW = 54f
        val binPillRect = RectF(
            left + width - binPillW - 5f,
            top + 3f,
            left + width - 5f,
            top + headerH - 3f
        )
        canvas.drawRoundRect(binPillRect, 4f, 4f, binBgPaint)
        canvas.drawText(
            label.badgeText.take(8),
            binPillRect.centerX(),
            binPillRect.centerY() + 3.2f,
            binTextPaint
        )

        val contentTop = top + headerH + 6f
        val padding = 7f

        if (grid == A4LabelGrid.GRID_3X4) {
            val qrSize = (height * 0.48f).coerceAtMost(width - 28f)
            val qrLeft = left + (width - qrSize) / 2f
            if (qrBitmap != null) {
                val dst = Rect(
                    qrLeft.toInt(),
                    contentTop.toInt(),
                    (qrLeft + qrSize).toInt(),
                    (contentTop + qrSize).toInt()
                )
                canvas.drawBitmap(qrBitmap, null, dst, null)
            }

            val textTop = contentTop + qrSize + 5f
            val textWidth = (width - padding * 2).toInt().coerceAtLeast(40)
            val staticLayout = StaticLayout.Builder
                .obtain(label.title, 0, label.title.length, namePaint, textWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .build()

            canvas.save()
            canvas.translate(left + padding, textTop)
            staticLayout.draw(canvas)
            canvas.restore()

            val footerY = top + height - 16f
            canvas.drawText(
                if (label.subtitle.length > 17) label.subtitle.take(17) + "…" else label.subtitle,
                left + padding,
                footerY,
                subPaint
            )
            canvas.drawText(
                if (label.footerCode.length > 22) label.footerCode.take(22) else label.footerCode,
                left + padding,
                top + height - 6f,
                monoPaint
            )
        } else {
            val qrSize = (height - headerH - 12f).coerceAtMost(width * 0.44f)
            val qrTop = contentTop + ((height - headerH - 12f - qrSize) / 2f).coerceAtLeast(0f)
            if (qrBitmap != null) {
                val dst = Rect(
                    (left + padding).toInt(),
                    qrTop.toInt(),
                    (left + padding + qrSize).toInt(),
                    (qrTop + qrSize).toInt()
                )
                canvas.drawBitmap(qrBitmap, null, dst, null)
            }

            val textLeft = left + padding + qrSize + 6f
            val textWidth = (left + width - padding - textLeft).toInt().coerceAtLeast(32)
            val staticLayout = StaticLayout.Builder
                .obtain(label.title, 0, label.title.length, namePaint, textWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(3)
                .build()

            canvas.save()
            canvas.translate(textLeft, contentTop + 2f)
            staticLayout.draw(canvas)
            canvas.restore()

            canvas.drawText(
                if (label.subtitle.length > 11) label.subtitle.take(11) + "…" else label.subtitle,
                textLeft,
                top + height - 18f,
                subPaint
            )
            canvas.drawText(
                if (label.footerCode.length > 14) label.footerCode.take(14) else label.footerCode,
                textLeft,
                top + height - 7f,
                monoPaint
            )
        }
    }

    fun printA4Pdf(
        context: Context,
        items: List<PrintLabelEntry>,
        grid: A4LabelGrid
    ): Result<Unit> = runCatching {
        val pdfFile = generateA4PdfFile(context, items, grid).getOrThrow()
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("当前设备不支持系统打印服务")

        val jobName = "超市仓管_A4货箱二维码标签"
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                runCatching {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                }.onSuccess {
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }.onFailure { err ->
                    callback.onWriteFailed(err.message)
                }
            }
        }

        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        printManager.print(jobName, adapter, attrs)
    }

    fun shareA4Pdf(
        context: Context,
        items: List<PrintLabelEntry>,
        grid: A4LabelGrid
    ): Result<Unit> = runCatching {
        val pdfFile = generateA4PdfFile(context, items, grid).getOrThrow()
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "超市仓管 A4 货箱二维码拼版标签")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "分享 A4 标签 PDF 到电脑或微信打印").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
