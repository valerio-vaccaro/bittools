package io.github.valerio_vaccaro.bittools.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sparrowwallet.hummingbird.UREncoder
import com.sparrowwallet.hummingbird.registry.CryptoPSBT
import io.github.valerio_vaccaro.bittools.AppModel
import io.github.valerio_vaccaro.bittools.QrContent
import io.github.valerio_vaccaro.bittools.data.PrinterType
import io.github.valerio_vaccaro.bittools.print.DirectPrinter
import io.github.valerio_vaccaro.bittools.print.Ticket
import io.github.valerio_vaccaro.bittools.print.TicketBitmap
import io.github.valerio_vaccaro.bittools.print.qrBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MAX_QR = 2900

@Composable
fun QrImage(text: String, modifier: Modifier = Modifier) {
    val bitmap = remember(text) { qrBitmap(text).asImageBitmap() }
    Image(bitmap, "QR code", modifier.clip(MaterialTheme.shapes.medium).background(Color.White).padding(16.dp).fillMaxWidth().aspectRatio(1f),
        contentScale = ContentScale.Fit, filterQuality = FilterQuality.None)
}

/** Splits a PSBT into the frames of an animated QR code that hardware wallets read. */
class UrFrames(base64: String) {
    private val encoder = UREncoder(CryptoPSBT(android.util.Base64.decode(base64, android.util.Base64.DEFAULT)).toUR(), 120, 10, 0)
    val count: Int = encoder.seqLen
    fun next(): String = encoder.nextPart().uppercase()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrSheet(content: QrContent, onDismiss: () -> Unit) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(true)) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Text(content.title, style = MaterialTheme.typography.titleLarge)
        var animated by remember { mutableStateOf(content.psbt) }
        if (content.psbt) Chips(listOf(true, false), animated, { if (it) "UR for hardware wallets" else "Base64" }) { animated = it }
        when {
            animated -> {
                val frames = remember(content) { UrFrames(content.text) }
                var part by remember(content) { mutableStateOf(frames.next()) }
                LaunchedEffect(frames) { while (frames.count > 1) { delay(250); part = frames.next() } }
                QrImage(part)
                if (frames.count > 1) Text("Animated, ${frames.count} parts", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content.text.length <= MAX_QR -> { QrImage(content.text); Mono(content.text, maxLines = 6) }
            else -> Text("Too long for a single QR code.")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrintSheet(model: AppModel, ticket: Ticket, onDismiss: () -> Unit) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(true)) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = model.settings
    var busy by remember { mutableStateOf(false) }

    val thprnt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        busy = false
        if (r.resultCode == Activity.RESULT_OK) { model.message = "Printed"; onDismiss() }
        else model.message = r.data?.getStringExtra("error") ?: "Printing was cancelled"
    }

    fun direct() {
        busy = true
        scope.launch {
            val ok = model.tryIo { DirectPrinter.print(context, s, ticket) } != null
            busy = false
            if (ok) { model.message = "Printed"; onDismiss() }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) direct() else model.message = "Bluetooth printing needs this permission"
    }

    fun print() = when {
        s.printer == PrinterType.THPRNT -> try {
            busy = true
            thprnt.launch(Intent("io.github.valerio_vaccaro.thprnt.action.PRINT").setPackage("io.github.valerio_vaccaro.thprnt").putExtra("document", ticket.toThprnt()))
        } catch (_: ActivityNotFoundException) {
            busy = false
            model.message = "Install the thprnt app, or choose another printer in the settings"
        }
        s.printer == PrinterType.BLUETOOTH && !DirectPrinter.mayUseBluetooth(context) -> permission.launch(DirectPrinter.bluetoothPermission!!)
        else -> direct()
    }

    Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp), Arrangement.spacedBy(16.dp)) {
        Text("Print: ${ticket.name}", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val preview = remember(ticket, s.paperDots) { TicketBitmap.render(ticket, s.paperDots).asImageBitmap() }
        Box(Modifier.weight(1f, fill = false).clip(MaterialTheme.shapes.medium).background(Color.White).verticalScroll(rememberScrollState())) {
            Image(preview, "Preview", Modifier.fillMaxWidth().padding(8.dp), contentScale = ContentScale.FillWidth)
        }
        val target = when (s.printer) {
            PrinterType.THPRNT -> "thprnt app"
            PrinterType.BLUETOOTH -> s.bluetoothName.ifEmpty { "Bluetooth" }
            PrinterType.NETWORK -> s.host.ifEmpty { "network printer" }
        }
        BusyButton("Print with $target", Icons.Rounded.Print, busy, onClick = ::print)
    }
}
