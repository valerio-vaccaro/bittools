package io.github.valerio_vaccaro.bittools.print

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

/** Draws a ticket as wide as the paper, for the preview and for direct printing. */
object TicketBitmap {
    private const val BASE = 21f
    private const val GAP = 8

    private class Block(val height: Int, val draw: (Canvas) -> Unit)

    fun render(ticket: Ticket, width: Int): Bitmap {
        val blocks = ticket.items.map { block(it, width) }
        val bitmap = Bitmap.createBitmap(width, blocks.sumOf { it.height + GAP } + GAP, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        c.drawColor(Color.WHITE)
        c.translate(0f, GAP.toFloat())
        blocks.forEach { it.draw(c); c.translate(0f, (it.height + GAP).toFloat()) }
        return bitmap
    }

    private fun paint(size: Int, bold: Boolean) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = BASE * if (size > 1) 1.6f else 1f
        typeface = Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    @Suppress("DEPRECATION") // its replacement needs Android 6
    private fun layout(text: String, p: TextPaint, width: Int, center: Boolean) = StaticLayout(text, p, width,
        if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false)

    private fun block(item: Item, width: Int): Block = when (item) {
        is Item.Text -> layout(item.text, paint(item.size, item.bold), width, item.center).let { l -> Block(l.height) { l.draw(it) } }
        is Item.Columns -> {
            val p = paint(1, false)
            val right = p.measureText(item.right)
            val l = layout(item.left, p, (width - right - GAP).toInt().coerceAtLeast(width / 3), false)
            Block(l.height) { l.draw(it); it.drawText(item.right, width - right, -p.fontMetrics.ascent, p) }
        }
        is Item.Qr -> {
            val qr = qrBitmap(item.data)
            // As large as possible: the paper is wider than the print, so its edge is the quiet zone.
            val scale = (width / qr.width).coerceIn(1, 8)
            val size = qr.width * scale
            val x = (width - size) / 2
            Block(size + 2 * GAP) { it.drawBitmap(qr, null, Rect(x, GAP, x + size, GAP + size), Paint()) }
        }
        Item.Logo -> Block(Logo.SIZE) { it.drawBitmap(Logo.bitmap, (width - Logo.SIZE) / 2f, 0f, null) }
        Item.Line -> Block(2) { it.drawRect(0f, 0f, width.toFloat(), 2f, Paint()) }
    }
}
