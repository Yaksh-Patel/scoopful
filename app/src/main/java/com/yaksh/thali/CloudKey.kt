package com.yaksh.thali

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.crypto.AEADBadTagException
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

    /**
     * Reads the saved key. The blob is removed only when it can never be read again ([unrecoverable]:
     * a tag mismatch, or the Keystore key gone or invalidated); a passing Keystore hiccup is retried once,
     * then left saved for the next launch, so a flaky moment never costs the user their key.
     */
    suspend fun load() = withContext(Dispatchers.IO) {
        for (attempt in 1..LOAD_TRIES) {
            try {
                plain = decrypt()
                break
            } catch (e: Exception) {
                if (unrecoverable(e)) {
                    prefs.edit().remove(prefName).apply()
                    break
                }
                if (attempt < LOAD_TRIES) delay(RETRY_MS)  // the Keystore may just be slow to come up
            }
        }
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
        // A blob with no Keystore key to open it (a restore onto a new phone, data cleared): gone for good.
        val secret = secret(create = false) ?: throw KeyPermanentlyInvalidatedException("no keystore key for the saved blob")
        cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, blob, 0, IV_BYTES))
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
        /**
         * Whether a failed decrypt means the saved blob can never be read: the tag doesn't match
         * (wrong key or corrupt blob), the Keystore key is gone or invalidated, or the blob isn't valid
         * base64 / is too short. Anything else (a Keystore service error, an UnrecoverableKeyException,
         * a ProviderException) may pass, so the blob is kept. Pure on the exception's type, for [CloudKeyErrorsTest].
         */
        internal fun unrecoverable(e: Throwable): Boolean = when (e) {
            is AEADBadTagException, is KeyPermanentlyInvalidatedException, is IllegalArgumentException -> true
            // Kept: these and every other error can be a Keystore that isn't ready (just after boot, a
            // busy keystore daemon), and a key that really is lost stays unreadable, never wrong.
            else -> false
        }

        /** Named in res/xml/backup_rules.xml and data_extraction_rules.xml: keep in step. */
        /** One file for every provider's key. */
        const val PREFS = "cloud"
        private const val ALIAS = "thali_cloud_key"
        private const val TRANSFORM = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val LOAD_TRIES = 2
        private const val RETRY_MS = 500L
    }
}
