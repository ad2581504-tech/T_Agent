package tr.tubitak.tagent.data.store

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** NVIDIA API anahtarı gibi gizli değerlerin deposu. */
interface SecretStore {
    /** Anahtar kayıtlı mı (değerin kendisi arayüze hiç verilmez). */
    val hasApiKey: Flow<Boolean>
    suspend fun saveApiKey(key: String)
    suspend fun readApiKey(): String?
    suspend fun clearApiKey()

    /** Google Gemini anahtarı (isteğe bağlı; ana servis ya da yedek olarak). */
    val hasGeminiKey: Flow<Boolean>
    suspend fun saveGeminiKey(key: String)
    suspend fun readGeminiKey(): String?
    suspend fun clearGeminiKey()

    /** ElevenLabs anahtarı (isteğe bağlı; yalnızca "Doğal ses: ElevenLabs" seçiliyse kullanılır). */
    val hasElevenKey: Flow<Boolean>
    suspend fun saveElevenKey(key: String)
    suspend fun readElevenKey(): String?
    suspend fun clearElevenKey()
}

private val Context.secretStore by preferencesDataStore(name = "secrets")

/**
 * Android Keystore'da üretilen, cihazdan dışarı aktarılamayan bir AES-256
 * anahtarıyla (AES/GCM) şifreleyip yalnızca şifreli metni DataStore'a yazar.
 */
class KeystoreSecretStore(private val context: Context) : SecretStore {

    private val apiKeyPref = stringPreferencesKey("nim_api_key")
    private val geminiKeyPref = stringPreferencesKey("gemini_api_key")
    private val elevenKeyPref = stringPreferencesKey("elevenlabs_api_key")

    override val hasApiKey: Flow<Boolean> = context.secretStore.data.map { it[apiKeyPref] != null }
    override val hasGeminiKey: Flow<Boolean> = context.secretStore.data.map { it[geminiKeyPref] != null }
    override val hasElevenKey: Flow<Boolean> = context.secretStore.data.map { it[elevenKeyPref] != null }

    override suspend fun saveApiKey(key: String) = save(apiKeyPref, key)
    override suspend fun readApiKey(): String? = read(apiKeyPref)
    override suspend fun saveGeminiKey(key: String) = save(geminiKeyPref, key)
    override suspend fun readGeminiKey(): String? = read(geminiKeyPref)
    override suspend fun clearGeminiKey() {
        context.secretStore.edit { it.remove(geminiKeyPref) }
    }
    override suspend fun saveElevenKey(key: String) = save(elevenKeyPref, key)
    override suspend fun readElevenKey(): String? = read(elevenKeyPref)
    override suspend fun clearElevenKey() {
        context.secretStore.edit { it.remove(elevenKeyPref) }
    }

    private suspend fun save(pref: androidx.datastore.preferences.core.Preferences.Key<String>, key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            context.secretStore.edit { it.remove(pref) }
            return
        }
        val encrypted = runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
            Base64.encodeToString(cipher.iv + cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        }.getOrElse {
            // Bazı telefonlarda donanım anahtar deposu bozuk olabilir: anahtar yine uygulamanın kendi özel
            // alanında (diğer uygulamaların okuyamadığı yerde) saklanır, yalnızca şifrelenmeden.
            android.util.Log.w("TAgent", "anahtar deposu kullanılamadı", it)
            PLAIN_PREFIX + Base64.encodeToString(trimmed.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }
        context.secretStore.edit { it[pref] = encrypted }
    }

    private suspend fun read(pref: androidx.datastore.preferences.core.Preferences.Key<String>): String? {
        val stored = context.secretStore.data.first()[pref] ?: return null
        if (stored.startsWith(PLAIN_PREFIX)) {
            return runCatching { String(Base64.decode(stored.removePrefix(PLAIN_PREFIX), Base64.NO_WRAP), Charsets.UTF_8) }.getOrNull()
        }
        return runCatching {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val iv = bytes.copyOfRange(0, IV_BYTES)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
        }.getOrNull() // Anahtar silinmiş/bozulmuşsa kullanıcıdan yeniden istenir.
    }

    override suspend fun clearApiKey() {
        context.secretStore.edit { it.remove(apiKeyPref) }
    }

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "tagent_api_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        const val PLAIN_PREFIX = "p1:"
    }
}
