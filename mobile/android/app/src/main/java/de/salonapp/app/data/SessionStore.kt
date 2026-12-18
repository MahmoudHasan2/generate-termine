package de.salonapp.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface SessionStore {
    var token: String?
    fun clear() { token = null }
}

/** Nur für Tests */
class InMemorySessionStore(override var token: String? = null) : SessionStore

/**
 * Speichert das Anmelde-Token verschlüsselt (AES-GCM, Schlüssel im Android Keystore,
 * nicht exportierbar). Backup ist für diese Daten im Manifest ausgeschlossen.
 */
class KeystoreSessionStore(context: Context) : SessionStore {
    private val prefs = context.getSharedPreferences("sa_session", Context.MODE_PRIVATE)
    @Volatile private var cached: String? = null
    @Volatile private var loaded = false

    override var token: String?
        get() {
            if (!loaded) {
                cached = prefs.getString(KEY, null)?.let { decrypt(it) }
                loaded = true
            }
            return cached
        }
        set(value) {
            cached = value
            loaded = true
            if (value == null) prefs.edit().remove(KEY).apply()
            else prefs.edit().putString(KEY, encrypt(value)).apply()
        }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val out = c.iv + c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String? = try {
        val raw = Base64.decode(stored, Base64.NO_WRAP)
        val c = Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12)) }
        String(c.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
    } catch (e: Exception) {
        // Schlüssel verloren (z.B. nach Wiederherstellung) -> neu anmelden
        prefs.edit().remove(KEY).apply()
        null
    }

    private companion object {
        const val KEY = "token"
        const val ALIAS = "sa_session_key"
        const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
