package io.github.valerio_vaccaro.bittools.print

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.util.Base64
import androidx.core.graphics.PathParser
import java.io.ByteArrayOutputStream

/** The mark of the app icon in pure black, for paper. Its outline is the one of `ic_foreground.xml`. */
object Logo {
    /** In printer dots: 15 mm. */
    const val SIZE = 120

    private const val BOX = 60f
    private const val OUTLINE = "M25.67,2.5Q30,0 34.33,2.5L51.65,12.5Q55.98,15 55.98,20L55.98,40Q55.98,45 51.65,47.5L34.33,57.5Q30,60 25.67,57." +
        "5L8.35,47.5Q4.02,45 4.02,40L4.02,20Q4.02,15 8.35,12.5ZM8.4,30A21.6,21.6 0 1 0 51.6,30A21.6,21.6 0 1 0 8.4,30ZM" +
        "10.6,30A19.4,19.4 0 1 1 49.4,30A19.4,19.4 0 1 1 10.6,30ZM21.6,19V41H24.6V44.8H27.6V41H29.6V44.8H32.6V40.95A6.2" +
        ",6.2 0 0 0 35,29.3A5.75,5.75 0 0 0 32.6,19.1V15.2H29.6V19H27.6V15.2H24.6V19ZM26.4,23H31A2.1,2.1 0 0 1 31,27.2H" +
        "26.4ZM26.4,31.3H31.6A2.8,2.8 0 0 1 31.6,36.9H26.4Z"

    val bitmap: Bitmap by lazy {
        val path = PathParser.createPathFromPathData(OUTLINE)!!
        path.transform(Matrix().apply { setScale(SIZE / BOX, SIZE / BOX) })
        Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).also { b ->
            Canvas(b).apply { drawColor(Color.WHITE); drawPath(path, Paint().apply { color = Color.BLACK; isAntiAlias = false }) }
        }
    }

    val png: String by lazy {
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray().let { Base64.encodeToString(it, Base64.NO_WRAP) }
    }
}
