package io.github.valerio_vaccaro.bittools.print

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import io.github.valerio_vaccaro.bittools.data.PrinterType
import io.github.valerio_vaccaro.bittools.data.Settings
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

/** Sends tickets to an ESC/POS printer without any other app. */
@SuppressLint("MissingPermission") // callers ask for it; without it Android throws SecurityException
object DirectPrinter {
    private val SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    val bluetoothPermission: String? = if (Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_CONNECT else null

    fun mayUseBluetooth(c: Context) = bluetoothPermission == null ||
        ContextCompat.checkSelfPermission(c, bluetoothPermission) == PackageManager.PERMISSION_GRANTED

    private fun adapter(c: Context) = (c.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    /** Name and address. Built-in printers of payment terminals are in this list too, often as “InnerPrinter”. */
    fun paired(c: Context): List<Pair<String, String>> = try {
        adapter(c)?.bondedDevices.orEmpty().map { (it.name ?: it.address) to it.address }.sortedBy { it.first }
    } catch (_: SecurityException) { emptyList() }

    fun print(c: Context, s: Settings, ticket: Ticket) {
        val b = TicketBitmap.render(ticket, s.paperDots)
        val pixels = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        val bytes = EscPos.image(pixels, b.width)
        if (s.printer == PrinterType.NETWORK) network(s.host, bytes) else bluetooth(c, s.bluetooth, bytes)
    }

    private fun network(host: String, bytes: ByteArray) {
        if (host.isBlank()) throw IOException("Enter the printer's address in the settings")
        val port = host.substringAfterLast(':', "9100").toIntOrNull() ?: throw IOException("Wrong printer address: $host")
        try {
            Socket().use { it.connect(InetSocketAddress(host.substringBeforeLast(':'), port), 7000); it.getOutputStream().write(bytes) }
        } catch (e: IOException) {
            throw IOException("Cannot reach the printer at $host", e)
        }
    }

    private fun bluetooth(c: Context, address: String, bytes: ByteArray) {
        if (address.isEmpty()) throw IOException("Choose a Bluetooth printer in the settings")
        val a = adapter(c) ?: throw IOException("This device has no Bluetooth")
        try {
            if (!a.isEnabled) throw IOException("Bluetooth is turned off")
            connect(a.getRemoteDevice(address)).use {
                it.outputStream.write(bytes)
                it.outputStream.flush()
                Thread.sleep(1000L + minOf(bytes.size / 20, 4000)) // closing drops what is still buffered
            }
        } catch (e: SecurityException) {
            throw IOException("Allow BitTools to use nearby devices (Bluetooth) first", e)
        }
    }

    private fun connect(d: BluetoothDevice): BluetoothSocket {
        // Cheap printers differ in which of these they accept.
        for (secure in listOf(true, false)) {
            val s = if (secure) d.createRfcommSocketToServiceRecord(SPP) else d.createInsecureRfcommSocketToServiceRecord(SPP)
            try {
                s.connect()
                return s
            } catch (_: IOException) {
                runCatching { s.close() }
            }
        }
        throw IOException("Cannot connect to the printer. Check that it is on, paired and in range.")
    }
}
