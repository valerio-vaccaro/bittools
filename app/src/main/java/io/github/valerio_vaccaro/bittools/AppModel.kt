package io.github.valerio_vaccaro.bittools

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.valerio_vaccaro.bittools.core.*
import io.github.valerio_vaccaro.bittools.data.*
import io.github.valerio_vaccaro.bittools.print.Ticket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab { HOME, WALLETS, MNEMONICS, SETTINGS }

sealed class Screen {
    data class Home(val tab: Tab) : Screen()
    data class AddWallet(val name: String = "", val net: Net = Net.TESTNET4, val descriptor: String = "") : Screen()
    data class Wallet(val id: String) : Screen()
    data class NewPsbt(val id: String) : Screen()
    data object CreateMnemonic : Screen()
    data object ImportMnemonic : Screen()
    data class Mnemonic(val id: String) : Screen()
    data class SignPsbt(val id: String) : Screen()
}

data class QrContent(val title: String, val text: String, val psbt: Boolean = false)

/** The wallet that is open now. */
data class OpenWallet(
    val id: String, val state: WalletState? = null, val syncing: Boolean = false, val error: String? = null, val extra: Int = 20,
)

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val settingsStore = SettingsStore(app)

    private val stack = mutableStateListOf<Screen>(Screen.Home(Tab.HOME))
    val screen get() = stack.last()
    val canGoBack get() = stack.size > 1

    var settings by mutableStateOf(settingsStore.load()); private set
    var wallets by mutableStateOf<List<WalletEntry>>(emptyList()); private set
    var mnemonics by mutableStateOf<List<MnemonicEntry>>(emptyList()); private set
    /** Set when the saved mnemonics cannot be read. Saving is refused then, so nothing gets overwritten. */
    var mnemonicError by mutableStateOf<String?>(null); private set
    var open by mutableStateOf<OpenWallet?>(null); private set

    var message by mutableStateOf<String?>(null)
    var ticket by mutableStateOf<Ticket?>(null)
    var qr by mutableStateOf<QrContent?>(null)

    /** Addresses looked up by the running sync. */
    var checked by mutableIntStateOf(0); private set

    // One object for each wallet, so that two never write to the same file.
    private val watch = HashMap<String, WatchWallet>()
    private var syncJob: Job? = null

    init {
        viewModelScope.launch {
            tryIo { store.wallets() }?.let { wallets = it }
            try {
                mnemonics = withContext(Dispatchers.IO) { store.mnemonics() }
            } catch (e: Exception) { mnemonicError = e.text() }
        }
    }

    // Navigation

    fun go(s: Screen) { stack += s }
    fun back() { if (stack.size > 1) stack.removeAt(stack.size - 1) }
    fun replace(s: Screen) { stack[stack.size - 1] = s }
    /** Back leads from every other tab to the home page. */
    fun tab(t: Tab) { stack.clear(); stack += Screen.Home(Tab.HOME); if (t != Tab.HOME) stack += Screen.Home(t) }

    // Settings

    fun update(s: Settings) { settings = s; settingsStore.save(s) }

    // Wallets

    fun addWallet(name: String, net: Net, text: String, done: () -> Unit) = viewModelScope.launch {
        val input = tryIo { DescriptorInput.parse(text, net) }
        done()
        if (input == null) return@launch
        wallets.firstOrNull { it.net == net && it.external.substringBefore('#') == input.external.substringBefore('#') }?.let {
            message = "This descriptor is already saved as ${it.name}"
            replace(Screen.Wallet(it.id))
            return@launch
        }
        val entry = WalletEntry(name.ifBlank { "Wallet ${wallets.size + 1}" }, net, input.external, input.change)
        if (!saveWallets(wallets + entry)) return@launch
        if (input.hadPrivateKeys) message = "The private keys were left out. This wallet only watches."
        replace(Screen.Wallet(entry.id))
    }

    fun deleteWallet(id: String) = viewModelScope.launch {
        syncJob?.cancel()
        open = null
        if (saveWallets(wallets.filter { it.id != id })) {
            tab(Tab.WALLETS)
            tryIo { synchronized(watch) { watch.remove(id) }; store.deleteDatabase(id) }
        }
    }

    private suspend fun saveWallets(list: List<WalletEntry>) = (tryIo { store.saveWallets(list) } != null).also { if (it) wallets = list }

    fun openWallet(id: String) {
        if (open?.id == id) return
        syncJob?.cancel()
        open = OpenWallet(id)
        sync(id)
    }

    fun sync(id: String) {
        val current = open?.takeIf { it.id == id } ?: return
        if (syncJob?.isActive == true && current.syncing) return
        val entry = wallets.firstOrNull { it.id == id } ?: return
        open = current.copy(syncing = true, error = null)
        checked = 0
        syncJob = viewModelScope.launch {
            try {
                val w = withContext(Dispatchers.IO) { wallet(entry) }
                show(id, w) // what is known from last time
                withContext(Dispatchers.IO) { w.sync(settings.server(entry.net), settings.gap) { if (open?.id == id) checked = it } }
                val s = show(id, w) ?: return@launch
                saveWallets(wallets.map { if (it.id == id) it.copy(lastSync = System.currentTimeMillis(), total = s.total) else it })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                edit(id) { it.copy(error = e.text()) }
            } finally {
                edit(id) { it.copy(syncing = false) }
            }
        }
    }

    fun showMore(id: String) = viewModelScope.launch {
        edit(id) { it.copy(extra = it.extra + 20) }
        val w = synchronized(watch) { watch[id] } ?: return@launch
        try { show(id, w) } catch (e: CancellationException) { throw e } catch (e: Exception) { message = e.text() }
    }

    fun createPsbt(id: String, to: List<Recipient>, rate: Double, sweep: Boolean, done: (PsbtResult?) -> Unit) = viewModelScope.launch {
        val entry = wallets.first { it.id == id }
        val result = tryIo { wallet(entry).createPsbt(to, rate, sweep) }
        done(result)
        if (result != null) tryIo { wallet(entry).state(open?.extra ?: 20) }?.let { s -> edit(id) { it.copy(state = s) } }
    }

    suspend fun fees(net: Net): List<Double?> = withContext(Dispatchers.IO) {
        val server = settings.server(net)
        listOf(1, 6, 36).map { n -> runCatching { WatchWallet.estimateFee(server, net, n) }.getOrNull() }
    }

    private fun wallet(e: WalletEntry) = synchronized(watch) {
        watch.getOrPut(e.id) { WatchWallet(e.external, e.change, e.net, store.database(e.id)) }
    }

    private suspend fun show(id: String, w: WatchWallet): WalletState? {
        val extra = open?.takeIf { it.id == id }?.extra ?: return null
        val s = withContext(Dispatchers.IO) { w.state(extra) }
        edit(id) { it.copy(state = s) }
        return s
    }

    private fun edit(id: String, change: (OpenWallet) -> OpenWallet) { open?.takeIf { it.id == id }?.let { open = change(it) } }

    // Mnemonics

    fun saveMnemonic(name: String, words: String, origin: String) = viewModelScope.launch {
        mnemonics.firstOrNull { it.words == words }?.let {
            message = "This mnemonic is already saved as ${it.name}"
            replace(Screen.Mnemonic(it.id))
            return@launch
        }
        val entry = MnemonicEntry(name.ifBlank { "Mnemonic ${mnemonics.size + 1}" }, words, origin)
        if (saveMnemonics(mnemonics + entry)) replace(Screen.Mnemonic(entry.id))
    }

    fun deleteMnemonic(id: String) = viewModelScope.launch {
        if (saveMnemonics(mnemonics.filter { it.id != id })) tab(Tab.MNEMONICS)
    }

    private suspend fun saveMnemonics(list: List<MnemonicEntry>): Boolean {
        mnemonicError?.let { message = it; return false }
        return (tryIo { store.saveMnemonics(list) } != null).also { if (it) mnemonics = list }
    }

    /** Runs [block] away from the main thread. An error becomes a message, and the result null. */
    suspend fun <T> tryIo(block: suspend CoroutineScope.() -> T): T? = try {
        withContext(Dispatchers.IO, block)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        message = e.text()
        null
    }
}

/** BDK's errors carry their details as `name=value`, which is still better than nothing. */
fun Throwable.text(): String {
    val m = message?.trim().orEmpty().removePrefix("errorMessage=").removePrefix("v1=")
    val kind = javaClass.simpleName.replace(Regex("([a-z])([A-Z])"), "$1 $2")
    return if (javaClass.name.startsWith("org.bitcoindevkit")) (if (m.isEmpty()) kind else "$kind: $m") else m.ifEmpty { kind }
}
