package com.spendember.app.report

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import java.io.OutputStream
import kotlin.math.ceil

// A4 in points, which is what PdfDocument counts in.
private const val WIDTH = 595
private const val HEIGHT = 842
private const val MARGIN = 48f
private const val GAP = 16f

// The phone's own font: the app's fonts have no rupee sign.
private fun paint(size: Float, bold: Boolean = false, grey: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    textSize = size
    typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    color = if (grey) 0xFF5E594E.toInt() else 0xFF14120E.toInt()
}

/** Wraps, and cuts what still does not fit in [lines] lines. */
private fun wrapped(text: String, paint: TextPaint, width: Float, lines: Int): StaticLayout =
    StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt())
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setMaxLines(lines)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()

/** Lays [blocks] out on as many pages as they need. */
fun writeReportPdf(blocks: List<PdfBlock>, out: OutputStream) {
    val document = PdfDocument()
    val title = paint(20f, bold = true)
    val heading = paint(13f, bold = true)
    val body = paint(11f)
    val strong = paint(13f, bold = true)
    val note = paint(10f, grey = true)
    val wide = WIDTH - 2 * MARGIN
    var number = 0
    var page: PdfDocument.Page? = null
    var y = MARGIN

    fun newPage() {
        page?.let(document::finishPage)
        number++
        page = document.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create())
        y = MARGIN
    }

    /** Room for [height], on a new page if need be. */
    fun room(height: Float): Canvas {
        if (page == null || y + height > HEIGHT - MARGIN) newPage()
        return page!!.canvas
    }

    fun draw(canvas: Canvas, layout: StaticLayout) {
        canvas.save()
        canvas.translate(MARGIN, y)
        layout.draw(canvas)
        canvas.restore()
    }

    fun paragraph(text: String, paint: TextPaint, above: Float, keepWithNext: Float = 0f) {
        val layout = wrapped(text, paint, wide, 6)
        y += above
        draw(room(layout.height + keepWithNext), layout)
        y += layout.height
    }

    try {
        blocks.forEach { block ->
            when (block) {
                is PdfBlock.Title -> paragraph(block.text, title, 0f)
                // A heading never ends a page on its own.
                is PdfBlock.Heading -> paragraph(block.text, heading, 18f, keepWithNext = 24f)
                is PdfBlock.Note -> paragraph(block.text, note, 4f)
                is PdfBlock.Line -> {
                    val ink = if (block.strong) strong else body
                    val amountWidth = ceil(ink.measureText(block.amount))
                    // The label gets what the amount leaves, so the two can never touch.
                    val label = wrapped(block.label, ink, wide - amountWidth - GAP, 3)
                    y += if (block.strong) 14f else 6f
                    val canvas = room(label.height.toFloat())
                    draw(canvas, label)
                    canvas.drawText(block.amount, WIDTH - MARGIN - amountWidth, y + label.getLineBaseline(0), ink)
                    y += label.height
                }
            }
        }
        page?.let(document::finishPage)
        document.writeTo(out)
    } finally {
        document.close()
    }
}
