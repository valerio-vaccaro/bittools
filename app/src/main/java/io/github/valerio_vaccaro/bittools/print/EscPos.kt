package io.github.valerio_vaccaro.bittools.print

import java.io.ByteArrayOutputStream

object EscPos {
    private const val BAND = 128 // cheap printers have small buffers

    /** @param pixels ARGB, row by row */
    fun image(pixels: IntArray, width: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val stride = (width + 7) / 8
        val height = pixels.size / width
        out.write(byteArrayOf(0x1b, 0x40)) // reset
        for (top in 0 until height step BAND) {
            val rows = minOf(BAND, height - top)
            out.write(byteArrayOf(0x1d, 0x76, 0x30, 0, stride.toByte(), (stride shr 8).toByte(), rows.toByte(), (rows shr 8).toByte()))
            for (y in top until top + rows) {
                val line = ByteArray(stride)
                for (x in 0 until width) if (dark(pixels[y * width + x])) line[x / 8] = (line[x / 8].toInt() or (0x80 shr (x % 8))).toByte()
                out.write(line)
            }
        }
        out.write(byteArrayOf(0x1b, 0x64, 4)) // feed four lines, past the tear bar
        return out.toByteArray()
    }

    private fun dark(p: Int) = (p shr 16 and 0xff) * 3 + (p shr 8 and 0xff) * 6 + (p and 0xff) < 1500
}
