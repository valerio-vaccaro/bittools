package io.github.valerio_vaccaro.bittools.ui

import androidx.activity.compose.BackHandler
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
fun AppUi(model: AppModel) = BitToolsTheme(model.settings.dark) {
    BackHandler(model.canGoBack) { model.back() }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model.message) {
        model.message?.let { snackbar.showSnackbar(it, withDismissAction = true, duration = SnackbarDuration.Long); model.message = null }
    }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box {
            // Keyed, so that a screen never keeps what was typed for another wallet or mnemonic.
            key(model.screen) {
                when (val s = model.screen) {
                    is Screen.Home -> Home(model, s.tab)
                    is Screen.AddWallet -> AddWalletScreen(model, s)
                    is Screen.Wallet -> WalletScreen(model, s.id)
                    is Screen.NewPsbt -> PsbtScreen(model, s.id)
                    Screen.CreateMnemonic -> CreateMnemonicScreen(model)
                    Screen.ImportMnemonic -> ImportMnemonicScreen(model)
                    is Screen.Mnemonic -> MnemonicScreen(model, s.id)
                    is Screen.SignPsbt -> SignPsbtScreen(model, s.id)
                }
            }
            model.qr?.let { QrSheet(it) { model.qr = null } }
            model.ticket?.let { PrintSheet(model, it) { model.ticket = null } }
            SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp))
        }
    }
}

@Composable
private fun Home(model: AppModel, tab: Tab) = Column {
    Box(Modifier.weight(1f)) {
        when (tab) {
            Tab.HOME -> HomeScreen(model)
            Tab.WALLETS -> WalletList(model)
            Tab.MNEMONICS -> MnemonicList(model)
            Tab.SETTINGS -> SettingsScreen(model)
        }
    }
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        listOf(Triple(Tab.HOME, "Home", Icons.Rounded.Home), Triple(Tab.WALLETS, "Wallets", Icons.Rounded.AccountBalanceWallet), Triple(Tab.MNEMONICS, "Mnemonics", Icons.Rounded.Casino),
            Triple(Tab.SETTINGS, "Settings", Icons.Rounded.Settings)).forEach { (t, label, icon) ->
            NavigationBarItem(tab == t, { model.tab(t) }, { Icon(icon, null) }, label = { Text(label) })
        }
    }
}

@Composable
private fun WalletList(model: AppModel) = Page("Watch-only wallets", null) { pad ->
    LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (model.wallets.isEmpty()) item {
            Empty(Icons.Rounded.AccountBalanceWallet, "No wallets yet", "Paste or scan a descriptor to see its balance and addresses and to prepare transactions.")
        }
        items(model.wallets, key = { it.id }) { w ->
            Column(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(Brush.linearGradient(w.net.colors.toList()))
                    .clickable { model.go(Screen.Wallet(w.id)) }.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(w.name, Modifier.weight(1f), Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Badge(w.net.label, Color.Black.copy(alpha = .3f))
                }
                Text(if (w.lastSync == 0L) "Not synced yet" else "${formatBtc(w.total)} ${w.net.unit}", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            }
        }
        item { BusyButton("Add a descriptor", Icons.Rounded.Add, false) { model.go(Screen.AddWallet()) } }
    }
}

@Composable
private fun MnemonicList(model: AppModel) = Page("Mnemonics", null) { pad ->
    LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TestOnlyBanner() }
        model.mnemonicError?.let { item { Banner("The saved mnemonics cannot be read. $it") } }
        if (model.mnemonics.isEmpty()) item {
            Empty(Icons.Rounded.Casino, "Roll your own words", "Create a mnemonic from coins, dice or cards with the methods of TRMG.")
        }
        items(model.mnemonics, key = { it.id }) { m ->
            Surface({ model.go(Screen.Mnemonic(m.id)) }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Key, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${m.words.split(' ').size} words · ${m.origin}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.ChevronRight, null)
                }
            }
        }
        item { BusyButton("Create with dice, coins or cards", Icons.Rounded.Casino, false) { model.go(Screen.CreateMnemonic) } }
        item { OutlinedButton({ model.go(Screen.ImportMnemonic) }, Modifier.fillMaxWidth().height(52.dp)) { Text("Enter or complete a test mnemonic") } }
    }
}
