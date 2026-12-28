package io.github.valerio_vaccaro.bittools

import android.graphics.Color
import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.result.contract.ActivityResultContract
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.ScanOptions
import com.journeyapps.barcodescanner.Size
import io.github.valerio_vaccaro.bittools.core.PsbtScan
import io.github.valerio_vaccaro.bittools.ui.AppUi

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val dark = model.settings.dark
            // The icons of the system bars follow the theme of the app, not the one of Android.
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.DKGRAY)
                enableEdgeToEdge(style, style)
            }
            AppUi(model)
        }
    }
}

/** The camera scanner; a class of its own so that it follows the way the phone is held. */
open class ScanActivity : CaptureActivity() {
    protected lateinit var scanner: DecoratedBarcodeView

    /** Looks at a large square, which suits QR codes better than the wide default for barcodes. */
    override fun initializeContent(): DecoratedBarcodeView = super.initializeContent().apply {
        scanner = this
        val side = resources.displayMetrics.run { minOf(widthPixels, heightPixels) } * 4 / 5
        barcodeView.framingRectSize = Size(side, side)
    }
}

/** Keeps scanning until all parts of an animated PSBT are there. */
class PsbtScanActivity : ScanActivity() {
    private val scan = PsbtScan()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scanner.decodeContinuous { r -> // replaces the scan for a single code that the parent has started
            if (isFinishing) return@decodeContinuous
            try {
                val psbt = scan.add(r.text)
                if (psbt == null) scanner.setStatusText("${scan.received} of ${scan.total} parts")
                else {
                    setResult(RESULT_OK, Intent().putExtra(PSBT, Base64.encodeToString(psbt, Base64.NO_WRAP)))
                    finish()
                }
            } catch (e: IllegalArgumentException) { scanner.setStatusText(e.message) }
        }
    }

    /** Gives the PSBT in Base64, or null when the scan was cancelled. */
    class Contract : ActivityResultContract<Unit, String?>() {
        override fun createIntent(context: Context, input: Unit): Intent = ScanOptions().setDesiredBarcodeFormats(BarcodeFormat.QR_CODE.name)
            .setCaptureActivity(PsbtScanActivity::class.java).setOrientationLocked(false).setBeepEnabled(false)
            .setPrompt("Point the camera at the PSBT. Hold it still while an animated code plays.").createScanIntent(context)
        override fun parseResult(resultCode: Int, intent: Intent?) = intent?.getStringExtra(PSBT)
    }

    private companion object { const val PSBT = "psbt" }
}
