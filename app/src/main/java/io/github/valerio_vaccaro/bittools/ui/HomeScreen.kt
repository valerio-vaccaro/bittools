package io.github.valerio_vaccaro.bittools.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.valerio_vaccaro.bittools.AppModel
import io.github.valerio_vaccaro.bittools.BuildConfig
import io.github.valerio_vaccaro.bittools.R
import io.github.valerio_vaccaro.bittools.Tab

private const val SOURCE = "https://github.com/valerio-vaccaro/bittools"

@Composable
fun HomeScreen(model: AppModel) = Column(
    Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
        .verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp),
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(104.dp).clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(Color(0xFFFFB03A), Color(0xFFE0700A)))), Alignment.Center) {
            Image(painterResource(R.drawable.ic_foreground), null, Modifier.fillMaxSize().scale(1.45f)) // the icon file has wide margins
        }
        Text("BitTools", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text("A small Bitcoin toolbox", color = muted, textAlign = TextAlign.Center)
        Text("Version ${BuildConfig.VERSION_NAME}", color = muted, style = MaterialTheme.typography.bodyMedium)
    }
    Banner("Do not use this app with real funds. It is experimental and made for testing and learning. Its mnemonics are ONLY for testnet and signet.")
    Way(Icons.Rounded.AccountBalanceWallet, "Watch-only wallets", "Balance, addresses and PSBTs from a descriptor") { model.tab(Tab.WALLETS) }
    Way(Icons.Rounded.Casino, "Test mnemonics", "Dice, coins and cards, BIP85 children, signing") { model.tab(Tab.MNEMONICS) }
    Way(Icons.Rounded.Print, "Settings", "Thermal printer, Electrum servers, theme") { model.tab(Tab.SETTINGS) }
    Panel("About") {
        Text("No accounts, ads or tracking. The Electrum server you use sees the addresses you watch; mnemonics stay encrypted on this device.", color = muted, style = MaterialTheme.typography.bodyMedium)
        Text("Built with the Bitcoin Development Kit. Mnemonic methods from TRMG. Open source, MIT license, without any warranty.", color = muted, style = MaterialTheme.typography.bodyMedium)
        val links = LocalUriHandler.current
        fun open(url: String) = try { links.openUri(url) } catch (_: IllegalArgumentException) { model.message = "No browser found. The address is $url" }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton({ open(SOURCE) }, Modifier.weight(1f)) { Text("Source code") }
            OutlinedButton({ open("$SOURCE/blob/main/PRIVACY.md") }, Modifier.weight(1f)) { Text("Privacy") }
        }
    }
}

@Composable
private fun Way(icon: ImageVector, title: String, text: String, onClick: () -> Unit) = Surface(onClick, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
    Row(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.Rounded.ChevronRight, null)
    }
}
