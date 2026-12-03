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
    val title: String,
    val subtitle: String,
    val isDynamicCrate: Boolean = false
) {
    companion object {
        fun fromProduct(product: ProductEntity): A4PrintableLabel = A4PrintableLabel(
            cacheKey = "P_${product.id}",
            qrPayload = QrCodeHelper.buildCrateQrPayload(product),
            headerTitle = "商品二维码",
            title = product.name,
            subtitle = "扫码查货 / 编辑",
            isDynamicCrate = false
        )

        fun fromCrate(crateWithItems: CrateWithItems): A4PrintableLabel {
            val crate = crateWithItems.crate
            val displayTitle = if (crate.title.isNotBlank() && crate.title != crate.code) crate.title else crate.code
            return A4PrintableLabel(
                cacheKey = "C_${crate.id}_${crate.code}",
                qrPayload = QrCodeHelper.buildDynamicCrateQrPayload(crate.code),
                headerTitle = crate.code,
                title = displayTitle,
                subtitle = "扫码查看 / 编辑箱内商品",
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
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D5C54")
            style = Paint.Style.FILL
        }
        val pageMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 9.5f
        }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (grid == A4LabelGrid.GRID_3X4) 13.5f else 11f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = if (grid == A4LabelGrid.GRID_3X4) 12.5f else 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = if (grid == A4LabelGrid.GRID_3X4) 8.2f else 7.2f
            textAlign = Paint.Align.CENTER
        }

        val qrCache = mutableMapOf<String, android.graphics.Bitmap?>()

        for (pageIndex in 0 until totalPages) {
            val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, pageIndex + 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            canvas.drawText(
                "超市仓管 · A4 货箱二维码标签（沿虚线裁剪）  第 ${pageIndex + 1}/$totalPages 页",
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
                    headerBarPaint = headerPaint,
                    headerTextPaint = headerTextPaint,
                    namePaint = namePaint,
                    subPaint = subPaint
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
        headerTextPaint: Paint,
        namePaint: TextPaint,
        subPaint: Paint
    ) {
        val rect = RectF(left, top, left + width, top + height)
        canvas.drawRoundRect(rect, 6f, 6f, cutBorderPaint)

        val headerH = if (grid == A4LabelGrid.GRID_3X4) 26f else 20f
        canvas.drawRoundRect(RectF(left, top, left + width, top + headerH), 6f, 6f, headerBarPaint)
        canvas.drawRect(left, top + headerH - 6f, left + width, top + headerH, headerBarPaint)

        // Centered bold box number (e.g. "6号箱") or "商品二维码"
        canvas.drawText(
            label.headerTitle.take(10),
            left + width / 2f,
            top + headerH * 0.72f,
            headerTextPaint
        )

        val contentTop = top + headerH + 6f
        val padding = 8f

        if (grid == A4LabelGrid.GRID_3X4) {
            val qrSize = (height * 0.54f).coerceAtMost(width - 24f)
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

            val textTop = contentTop + qrSize + 6f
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

            canvas.drawText(
                label.subtitle,
                left + width / 2f,
                top + height - 8f,
                subPaint
            )
        } else {
            val qrSize = (height - headerH - 12f).coerceAtMost(width * 0.46f)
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
            canvas.translate(textLeft, contentTop + 6f)
            staticLayout.draw(canvas)
            canvas.restore()

            val subLeftPaint = Paint(subPaint).apply { textAlign = Paint.Align.LEFT }
            canvas.drawText(
                label.subtitle.take(10),
                textLeft,
                top + height - 9f,
                subLeftPaint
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
