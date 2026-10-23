package com.yaksh.thali

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * One provider's API key ([com.yaksh.thali.parse.CloudProvider.prefKey]), encrypted with an AES-GCM key that lives in the Android Keystore
 * (never leaves it). The prefs file is excluded from backups (res/xml); a restored copy couldn't
 * be decrypted anyway, since Keystore keys aren't backed up, and is then treated as no key.
 * Never logged.
 */
class CloudKey(context: Context, private val prefName: String) {
    private val prefs by lazy { context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    private val _saved = MutableStateFlow(false)
    /** Whether a key is saved. Drives the parser choice and the Settings section. */
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    @Volatile private var plain: String? = null

    suspend fun load() = withContext(Dispatchers.IO) {
        plain = runCatching { decrypt() }.getOrNull()
        if (plain == null && prefs.contains(prefName)) prefs.edit().remove(prefName).apply()  // undecryptable
        _saved.value = plain != null
    }

    /** The key, for that provider's parser. Null until loaded or saved. */
    fun get(): String? = plain

    suspend fun save(key: String) = withContext(Dispatchers.IO) {
        val k = key.trim()
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, secret()) }
        val blob = cipher.iv + cipher.doFinal(k.toByteArray())
        prefs.edit().putString(prefName, Base64.encodeToString(blob, Base64.NO_WRAP)).apply()
        plain = k
        _saved.value = true
    }

    suspend fun remove() = withContext(Dispatchers.IO) {
        prefs.edit().remove(prefName).apply()
        plain = null
        _saved.value = false
    }

    private fun decrypt(): String? {
        val blob = prefs.getString(prefName, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return null
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, secret(create = false) ?: return null, GCMParameterSpec(128, blob, 0, IV_BYTES))
        return String(cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES))
    }

    private fun secret(create: Boolean = true): SecretKey? {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) return null
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
    }

    companion object {
        /** Named in res/xml/backup_rules.xml and data_extraction_rules.xml: keep in step. */
        /** One file for every provider's key. */
        const val PREFS = "cloud"
        private const val ALIAS = "thali_cloud_key"
        private const val TRANSFORM = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
    }
}
