package io.github.valerio_vaccaro.bittools.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import io.github.valerio_vaccaro.bittools.AppModel
import io.github.valerio_vaccaro.bittools.BuildConfig
import io.github.valerio_vaccaro.bittools.ScanActivity
import io.github.valerio_vaccaro.bittools.core.Net

/** Returns a function that opens the camera; [onResult] gets the text of the code. */
@Composable
fun rememberScanner(onResult: (String) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ScanContract()) { r -> r.contents?.let { current(it) } }
    return {
        launcher.launch(ScanOptions().setDesiredBarcodeFormats(BarcodeFormat.QR_CODE.name).setCaptureActivity(ScanActivity::class.java)
            .setOrientationLocked(false).setBeepEnabled(false).setPrompt("Point the camera at the QR code"))
    }
}

fun copy(c: Context, model: AppModel, label: String, text: String, secret: Boolean = false) {
    val clip = ClipData.newPlainText(label, text)
    if (secret && Build.VERSION.SDK_INT >= 24) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true)
        }
    }
    (c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
    if (Build.VERSION.SDK_INT < 33) model.message = "$label copied" // newer versions show it themselves
}

/** Keeps the screen out of screenshots and the list of recent apps while it shows a mnemonic. */
@Composable
fun SecureScreen() {
    if (BuildConfig.DEBUG) return
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().first().window
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}, content: @Composable (PaddingValues) -> Unit) = Scaffold(
    topBar = {
        TopAppBar(
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold) },
            navigationIcon = { if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            actions = actions, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
    },
    // Includes the keyboard. Pages without a way back sit above the navigation bar, which has its own inset.
    contentWindowInsets = WindowInsets.safeDrawing.only(if (onBack != null) WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom else WindowInsetsSides.Horizontal),
    content = content,
)

@Composable
fun Panel(title: String? = null, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = Surface(
    modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (title != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            action()
        }
        content()
    }
}

@Composable
fun Banner(text: String, icon: ImageVector = Icons.Rounded.Warning, error: Boolean = true) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(if (error) c.errorContainer else c.secondaryContainer).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        val on = if (error) c.onErrorContainer else c.onSecondaryContainer
        Icon(icon, null, tint = on)
        Text(text, color = on, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun TestOnlyBanner() = Banner("Use this ONLY for testnet and signet. Never use these mnemonics, or any child of them, with real funds on mainnet.")

@Composable
fun Badge(text: String, color: Color, onColor: Color = Color.White) = Text(
    text, Modifier.clip(CircleShape).background(color).padding(horizontal = 10.dp, vertical = 4.dp),
    color = onColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Chips(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    options.forEach { FilterChip(it == selected, { onSelect(it) }, { Text(label(it)) }) }
}

/** The same on a single line that scrolls sideways. */
@Composable
fun <T> ChipLine(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) = Row(
    Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp),
) { options.forEach { FilterChip(it == selected, { onSelect(it) }, { Text(label(it)) }) } }

@Composable
fun NetChips(options: List<Net>, selected: Net, onSelect: (Net) -> Unit) = Chips(options, selected, { it.label }, onSelect)

@Composable
fun Mono(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) = Text(
    text, modifier, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
)

/** A value with buttons to copy it, show it as QR code and print it. */
@Composable
fun ValueBox(label: String, value: String, onCopy: () -> Unit, onQr: (() -> Unit)?, onPrint: (() -> Unit)?, maxLines: Int = 4) = Column(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 14.dp, top = 6.dp, bottom = 12.dp, end = 4.dp),
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        IconButton(onCopy) { Icon(Icons.Rounded.ContentCopy, "Copy $label", Modifier.size(20.dp)) }
        if (onQr != null) IconButton(onQr) { Icon(Icons.Rounded.QrCode2, "QR code of $label", Modifier.size(20.dp)) }
        if (onPrint != null) IconButton(onPrint) { Icon(Icons.Rounded.Print, "Print $label", Modifier.size(20.dp)) }
    }
    Mono(value, Modifier.padding(end = 10.dp), maxLines)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordGrid(words: List<String>, hidden: Boolean = false) = FlowRow(
    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3,
) {
    words.forEachIndexed { i, w ->
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text("${i + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Text(if (hidden) "••••" else w, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
    repeat((3 - words.size % 3) % 3) { Spacer(Modifier.weight(1f)) }
}

@Composable
fun Empty(icon: ImageVector, title: String, text: String) = Column(
    Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
) {
    Box(Modifier.size(84.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
        Icon(icon, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
    }
    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

@Composable
fun ConfirmDelete(what: String, detail: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, title = { Text("Delete $what?") }, text = { Text(detail) },
    confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(onDismiss) { Text("Keep") } },
)

@Composable
fun BusyButton(text: String, icon: ImageVector, busy: Boolean, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().height(52.dp), enabled = enabled && !busy) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Icon(icon, null, Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text)
    }
