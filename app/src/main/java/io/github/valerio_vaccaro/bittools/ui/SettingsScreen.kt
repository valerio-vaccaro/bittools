package io.github.valerio_vaccaro.bittools.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.valerio_vaccaro.bittools.*
import io.github.valerio_vaccaro.bittools.core.*
import io.github.valerio_vaccaro.bittools.data.*
import io.github.valerio_vaccaro.bittools.print.*

@Composable
fun SettingsScreen(model: AppModel) = Page("Settings", null) { pad ->
    val s = model.settings
    Column(Modifier.padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
        PrinterPanel(model, s)
        ServerPanel(model, s)
        Panel("Address gap") {
            Text("How many unused addresses in a row to check before a sync stops.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Chips(listOf(20, 25, 50, 100), s.gap, { "$it" }) { model.update(s.copy(gap = it)) }
        }
        Panel { Row(verticalAlignment = Alignment.CenterVertically) { Text("Dark theme", Modifier.weight(1f)); Switch(s.dark, { model.update(s.copy(dark = it)) }) } }
        Text("BitTools ${BuildConfig.VERSION_NAME} · BDK 3.2.1", Modifier.align(Alignment.CenterHorizontally), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PrinterPanel(model: AppModel, s: Settings) = Panel("Thermal printer") {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(DirectPrinter.mayUseBluetooth(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    Chips(PrinterType.entries, s.printer, { it.label }) { model.update(s.copy(printer = it)) }
    when (s.printer) {
        PrinterType.THPRNT -> {
            val installed = remember { context.packageManager.getLaunchIntentForPackage("io.github.valerio_vaccaro.thprnt") }
            Text(if (installed != null) "The thprnt app prints over Bluetooth, USB or network, with its own printer and paper settings." else "The thprnt app is not installed. Install it, or choose another printer.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (installed != null) OutlinedButton({ context.startActivity(installed) }) { Text("Open thprnt") }
        }
        PrinterType.BLUETOOTH -> if (!allowed) {
            Text("BitTools needs your permission to see paired printers.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton({ ask.launch(DirectPrinter.bluetoothPermission!!) }) { Text("Allow") }
        } else {
            val devices = remember { DirectPrinter.paired(context) }
            Text(if (devices.isEmpty()) "Pair the printer in Android's Bluetooth settings first." else "Choose the printer. Built-in ones are often called InnerPrinter.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            devices.forEach { (name, address) ->
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { model.update(s.copy(bluetooth = address, bluetoothName = name)) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(s.bluetooth == address, null, Modifier.padding(12.dp)); Text(name)
                }
            }
        }
        PrinterType.NETWORK -> {
            var host by remember { mutableStateOf(s.host) }
            OutlinedTextField(host, { host = it.trim(); model.update(s.copy(host = host)) }, Modifier.fillMaxWidth(), label = { Text("Address, for example 192.168.1.50:9100") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            Banner("Network printing is not encrypted. Do not print mnemonics on a network you do not trust.")
        }
    }
    if (s.printer != PrinterType.THPRNT) Chips(listOf(384, 576), s.paperDots, { if (it == 384) "58 mm paper" else "80 mm paper" }) { model.update(s.copy(paperDots = it)) }
    OutlinedButton({ model.ticket = Tickets.test() }) { Text("Print test page") }
}

@Composable
private fun ServerPanel(model: AppModel, s: Settings) = Panel("Electrum servers") {
    val scope = rememberCoroutineScope()
    var net by remember { mutableStateOf(Net.TESTNET4) }
    NetChips(Net.entries, net) { net = it }
    key(net) {
        val saved = s.server(net)
        var url by remember { mutableStateOf(saved.url) }
        var verify by remember { mutableStateOf(saved.verify) }
        var busy by remember { mutableStateOf(false) }
        OutlinedTextField(url, { url = it.trim() }, Modifier.fillMaxWidth(), label = { Text("ssl://host:port or tcp://host:port") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Check the certificate", Modifier.weight(1f)); Switch(verify, { verify = it }) }
        Text("The server learns which addresses belong together. Use your own server for the best privacy.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton({ url = net.defaultServer; verify = true }) { Text("Default") }
            Button({
                busy = true
                scope.launch {
                    val c = ServerConfig(url, verify)
                    if (model.tryIo { WatchWallet.connect(c, net) { } } != null) {
                        model.update(model.settings.let { it.copy(servers = it.servers + (net to c)) })
                        model.message = "${net.label} server works and is saved"
                    }
                    busy = false
                }
            }, enabled = !busy && url.isNotEmpty()) { Text(if (busy) "Testing…" else "Test and save") }
        }
    }
}
