package io.github.valerio_vaccaro.bittools.data

import android.content.Context
import android.os.Build
import android.security.KeyPairGeneratorSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Calendar
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.security.auth.x500.X500Principal

/**
 * Encrypts mnemonics with a key from the Android Keystore. Android 5 has only RSA keys in there, so
 * on it a random AES key is stored next to the data, wrapped with an RSA key.
 */
class Vault(private val context: Context) {
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun encrypt(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance(AES)
        c.init(Cipher.ENCRYPT_MODE, key(create = true))
        return byteArrayOf(c.iv.size.toByte()) + c.iv + c.doFinal(plain)
    }

    fun decrypt(data: ByteArray): ByteArray {
        val n = data[0].toInt()
        val c = Cipher.getInstance(AES)
        c.init(Cipher.DECRYPT_MODE, key(create = false), GCMParameterSpec(128, data, 1, n))
        return c.doFinal(data, 1 + n, data.size - 1 - n)
    }

    /** Never makes a new key while reading: that would only hide that the old one is gone. */
    private fun key(create: Boolean): SecretKey = if (Build.VERSION.SDK_INT >= 23) key23(create) else key21(create)

    @androidx.annotation.RequiresApi(23)
    private fun key23(create: Boolean): SecretKey {
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        check(create) { LOST }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
    }

    @Suppress("DEPRECATION")
    private fun key21(create: Boolean): SecretKey {
        val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)
        val wrapped = prefs.getString("key", null)
        val rsa = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        val entry = store.getEntry(ALIAS, null) as? KeyStore.PrivateKeyEntry
        if (wrapped != null && entry != null) {
            rsa.init(Cipher.DECRYPT_MODE, entry.privateKey)
            return SecretKeySpec(rsa.doFinal(Base64.decode(wrapped, Base64.NO_WRAP)), "AES")
        }
        check(create) { LOST }
        val end = Calendar.getInstance().apply { add(Calendar.YEAR, 50) }
        val pair = KeyPairGenerator.getInstance("RSA", "AndroidKeyStore").run {
            initialize(KeyPairGeneratorSpec.Builder(context).setAlias(ALIAS).setSubject(X500Principal("CN=bittools"))
                .setSerialNumber(BigInteger.ONE).setStartDate(Calendar.getInstance().time).setEndDate(end.time).build())
            generateKeyPair()
        }
        val aes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        rsa.init(Cipher.ENCRYPT_MODE, pair.public)
        check(prefs.edit().putString("key", Base64.encodeToString(rsa.doFinal(aes), Base64.NO_WRAP)).commit())
        return SecretKeySpec(aes, "AES")
    }

    private companion object {
        const val ALIAS = "bittools-mnemonics"
        const val AES = "AES/GCM/NoPadding"
        const val LOST = "Android no longer has the key for the saved mnemonics. Restore them from paper."
    }
}
