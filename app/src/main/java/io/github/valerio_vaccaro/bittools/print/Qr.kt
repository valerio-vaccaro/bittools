package io.github.valerio_vaccaro.bittools.print

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/** A QR code with exactly one pixel for each module and no margin, to be enlarged without smoothing. */
fun qrBitmap(text: String): Bitmap {
    val level = if (text.length < 300) ErrorCorrectionLevel.M else ErrorCorrectionLevel.L
    val m = Encoder.encode(text, level, mapOf(com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8")).matrix
    val pixels = IntArray(m.width * m.height) { if (m.get(it % m.width, it / m.width).toInt() == 1) Color.BLACK else Color.WHITE }
    return Bitmap.createBitmap(pixels, m.width, m.height, Bitmap.Config.ARGB_8888)
}
