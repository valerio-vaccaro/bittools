package io.github.valerio_vaccaro.bittools.data

import android.content.Context
import android.util.AtomicFile
import io.github.valerio_vaccaro.bittools.core.Net
import io.github.valerio_vaccaro.bittools.core.ServerConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class WalletEntry(
    val name: String, val net: Net, val external: String, val change: String?,
    val lastSync: Long = 0, val total: Long = 0, val id: String = UUID.randomUUID().toString(),
)

data class MnemonicEntry(
    val name: String, val words: String, val origin: String, val created: Long = System.currentTimeMillis(),
    val id: String = UUID.randomUUID().toString(),
)

/** Wallets in a plain private file, mnemonics in an encrypted one. */
class Store(private val context: Context) {
    private val vault by lazy { Vault(context) }
    private val walletFile = AtomicFile(File(context.filesDir, "wallets.json"))
    private val mnemonicFile = AtomicFile(File(context.filesDir, "mnemonics.bin"))

    fun database(id: String) = File(context.filesDir, "wallets/$id.sqlite")

    fun deleteDatabase(id: String) {
        listOf("", "-journal", "-wal", "-shm").forEach { File(database(id).path + it).delete() }
    }

    fun wallets(): List<WalletEntry> = read(walletFile)?.let { bytes ->
        JSONArray(String(bytes)).objects().map {
            WalletEntry(it.getString("name"), Net.valueOf(it.getString("net")), it.getString("external"),
                it.optString("change").ifEmpty { null }, it.optLong("lastSync"), it.optLong("total"), it.getString("id"))
        }
    }.orEmpty()

    fun saveWallets(list: List<WalletEntry>) = write(walletFile, JSONArray(list.map {
        JSONObject().put("id", it.id).put("name", it.name).put("net", it.net.name).put("external", it.external)
            .put("change", it.change ?: "").put("lastSync", it.lastSync).put("total", it.total)
    }).toString().toByteArray())

    fun mnemonics(): List<MnemonicEntry> = read(mnemonicFile)?.let { bytes ->
        JSONArray(String(vault.decrypt(bytes))).objects().map {
            MnemonicEntry(it.getString("name"), it.getString("words"), it.optString("origin"), it.optLong("created"), it.getString("id"))
        }
    }.orEmpty()

    fun saveMnemonics(list: List<MnemonicEntry>) = write(mnemonicFile, vault.encrypt(JSONArray(list.map {
        JSONObject().put("id", it.id).put("name", it.name).put("words", it.words).put("origin", it.origin).put("created", it.created)
    }).toString().toByteArray()))

    private fun read(f: AtomicFile) = if (f.baseFile.exists()) f.readFully() else null

    private fun write(f: AtomicFile, bytes: ByteArray) {
        val out = f.startWrite()
        try {
            out.write(bytes)
            f.finishWrite(out)
        } catch (e: Exception) {
            f.failWrite(out)
            throw e
        }
    }

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
}

enum class PrinterType(val label: String) { THPRNT("thprnt app"), BLUETOOTH("Bluetooth"), NETWORK("Network") }

data class Settings(
    val servers: Map<Net, ServerConfig>, val gap: Int, val printer: PrinterType, val bluetooth: String,
    val bluetoothName: String, val host: String, val paperDots: Int, val dark: Boolean,
) {
    fun server(net: Net) = servers[net] ?: ServerConfig(net.defaultServer, true)
}

class SettingsStore(context: Context) {
    private val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load() = Settings(
        Net.entries.associateWith { ServerConfig(p.getString("server_${it.name}", null) ?: it.defaultServer, p.getBoolean("verify_${it.name}", true)) },
        p.getInt("gap", 25), PrinterType.entries.firstOrNull { it.name == p.getString("printer", null) } ?: PrinterType.THPRNT,
        p.getString("bluetooth", "")!!, p.getString("bluetoothName", "")!!, p.getString("host", "")!!,
        p.getInt("paperDots", 384), p.getBoolean("dark", true),
    )

    fun save(s: Settings) = p.edit().apply {
        s.servers.forEach { (n, c) -> putString("server_${n.name}", c.url); putBoolean("verify_${n.name}", c.verify) }
        putInt("gap", s.gap); putString("printer", s.printer.name)
        putString("bluetooth", s.bluetooth); putString("bluetoothName", s.bluetoothName); putString("host", s.host)
        putInt("paperDots", s.paperDots); putBoolean("dark", s.dark)
    }.apply()
}
