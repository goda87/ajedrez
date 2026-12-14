package com.goda87.ajedrez.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android: values encrypted with AES-GCM under a key that never leaves the Android Keystore, stored in private
 * shared preferences. A value that no longer decrypts (the key is gone, e.g. after a backup restore on another
 * device) reads as absent: the device simply has to be linked again.
 */
public class KeystoreSecureStore(context: Context) : SecureStore {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val lock = Any()

    override fun getString(key: String): String? = synchronized(lock) {
        val stored = prefs.getString(key, null) ?: return null
        try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            prefs.edit().remove(key).apply()
            null
        } catch (_: ProviderException) {
            // AndroidKeyStore's own failures are unchecked and do not extend GeneralSecurityException.
            prefs.edit().remove(key).apply()
            null
        } catch (_: IllegalArgumentException) {
            prefs.edit().remove(key).apply()
            null
        }
    }

    override fun putString(key: String, value: String): Unit = synchronized(lock) {
        val sealed = try {
            seal(value)
        } catch (_: GeneralSecurityException) {
            resealWithNewKey(value)
        } catch (_: ProviderException) {
            // AndroidKeyStore's own failures are unchecked and do not extend GeneralSecurityException.
            resealWithNewKey(value)
        }
        prefs.edit().putString(key, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
    }

    /**
     * The key is broken or was invalidated: start over with a new one. Whatever it encrypted is unreadable anyway;
     * the device is linked again.
     */
    private fun resealWithNewKey(value: String): ByteArray {
        KeyStore.getInstance(KEYSTORE).apply { load(null) }.deleteEntry(ALIAS)
        prefs.edit().clear().apply()
        return seal(value)
    }

    private fun seal(value: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        return cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
    }

    override fun remove(key: String): Unit = synchronized(lock) { prefs.edit().remove(key).apply() }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val FILE = "secure_store"
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "ajedrez_secure_store"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
