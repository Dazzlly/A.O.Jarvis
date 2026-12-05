package com.example.engine

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TAG = "ExternalAiRepository"
private const val PREFS_PROVIDERS = "jarvis_external_ai_providers"
private const val KEY_PROVIDERS_JSON = "providers_json"
private const val KEY_ACTIVE_PROVIDER_ID = "active_provider_id"
private const val KEY_SECRET_PREFIX = "api_key_enc_"
private const val KEY_SECRET_IV_PREFIX = "api_key_iv_"
private const val KEY_SECRET_PLAIN_PREFIX = "api_key_priv_"
private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val KEY_ALIAS = "openjarvis_external_ai_aes_key"

/**
 * Repositório local privado para provedores de IA externos (Claude, OpenAI, DeepSeek,
 * OpenRouter, Groq e endpoints compatíveis com OpenAI).
 *
 * Chaves de API ficam armazenadas exclusivamente no dispositivo, criptografadas com
 * AES-GCM via Android Keystore (com fallback em SharedPreferences MODE_PRIVATE caso o
 * Keystore esteja indisponível) e nunca são sincronizadas com o Firestore nem gravadas em logs.
 */
class ExternalAiRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_PROVIDERS, Context.MODE_PRIVATE)

    private val _providers = MutableStateFlow<List<ExternalAiProviderConfig>>(emptyList())
    val providers: StateFlow<List<ExternalAiProviderConfig>> = _providers.asStateFlow()

    private val _activeProviderId = MutableStateFlow<String?>(null)
    val activeProviderId: StateFlow<String?> = _activeProviderId.asStateFlow()

    init {
        loadFromPrefs()
    }

    fun getActiveProvider(): ExternalAiProviderConfig? {
        val currentId = _activeProviderId.value
        val list = _providers.value
        return list.firstOrNull { it.id == currentId && it.enabled }
            ?: list.firstOrNull { it.enabled && it.hasApiKey }
    }

    fun getProviderById(id: String?): ExternalAiProviderConfig? {
        if (id.isNullOrBlank()) return null
        return _providers.value.firstOrNull { it.id == id }
    }

    fun getApiKey(providerId: String): String? {
        val encB64 = prefs.getString("$KEY_SECRET_PREFIX$providerId", null)
        val ivB64 = prefs.getString("$KEY_SECRET_IV_PREFIX$providerId", null)
        if (!encB64.isNullOrBlank() && !ivB64.isNullOrBlank()) {
            val decrypted = runCatching {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                val iv = Base64.decode(ivB64, Base64.NO_WRAP)
                val encrypted = Base64.decode(encB64, Base64.NO_WRAP)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
                String(cipher.doFinal(encrypted), Charsets.UTF_8)
            }.getOrNull()
            if (!decrypted.isNullOrBlank()) return decrypted
        }
        return prefs.getString("$KEY_SECRET_PLAIN_PREFIX$providerId", null)?.takeIf { it.isNotBlank() }
    }

    fun saveProvider(
        id: String?,
        name: String,
        platform: ExternalAiPlatform,
        baseUrl: String,
        model: String,
        apiKeyInput: String?,
        enabled: Boolean = true,
        setAsActive: Boolean = false
    ): ExternalAiProviderConfig {
        val resolvedId = id?.takeIf { it.isNotBlank() } ?: "ext_${UUID.randomUUID().toString().take(8)}"
        val cleanName = name.trim().ifBlank { platform.displayName }
        val cleanBaseUrl = baseUrl.trim().ifBlank { platform.defaultBaseUrl }.trimEnd('/')
        val cleanModel = model.trim().ifBlank { platform.defaultModel }

        val cleanKey = apiKeyInput?.trim()
        if (!cleanKey.isNullOrBlank()) {
            storeApiKey(resolvedId, cleanKey)
        }

        val currentKey = getApiKey(resolvedId)
        val config = ExternalAiProviderConfig(
            id = resolvedId,
            name = cleanName,
            platform = platform,
            baseUrl = cleanBaseUrl,
            model = cleanModel,
            hasApiKey = !currentKey.isNullOrBlank(),
            maskedKey = ExternalAiEndpointResolver.maskApiKey(currentKey),
            enabled = enabled
        )

        val updated = _providers.value.toMutableList()
        val existingIdx = updated.indexOfFirst { it.id == resolvedId }
        if (existingIdx >= 0) {
            updated[existingIdx] = config
        } else {
            updated.add(config)
        }
        persistProviders(updated)

        if (setAsActive || _activeProviderId.value.isNullOrBlank()) {
            setActiveProvider(resolvedId)
        }
        return config
    }

    fun setActiveProvider(providerId: String?) {
        val valid = providerId?.takeIf { id -> _providers.value.any { it.id == id } }
        _activeProviderId.value = valid
        prefs.edit().putString(KEY_ACTIVE_PROVIDER_ID, valid ?: "").apply()
    }

    fun toggleProviderEnabled(providerId: String) {
        val updated = _providers.value.map { p ->
            if (p.id == providerId) p.copy(enabled = !p.enabled) else p
        }
        persistProviders(updated)
    }

    fun deleteProvider(providerId: String) {
        clearApiKey(providerId)
        val updated = _providers.value.filterNot { it.id == providerId }
        persistProviders(updated)
        if (_activeProviderId.value == providerId) {
            setActiveProvider(updated.firstOrNull { it.enabled && it.hasApiKey }?.id)
        }
    }

    fun clearAllData(): Int {
        val count = _providers.value.size
        prefs.edit().clear().apply()
        _providers.value = emptyList()
        _activeProviderId.value = null
        return count
    }

    private fun loadFromPrefs() {
        val rawJson = prefs.getString(KEY_PROVIDERS_JSON, null)
        val loaded = mutableListOf<ExternalAiProviderConfig>()
        if (!rawJson.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(rawJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { continue }
                    val platform = runCatching {
                        ExternalAiPlatform.valueOf(obj.optString("platform", ExternalAiPlatform.OPENAI.name))
                    }.getOrDefault(ExternalAiPlatform.OPENAI)
                    val key = getApiKey(id)
                    loaded.add(
                        ExternalAiProviderConfig(
                            id = id,
                            name = obj.optString("name", platform.displayName),
                            platform = platform,
                            baseUrl = obj.optString("baseUrl", platform.defaultBaseUrl),
                            model = obj.optString("model", platform.defaultModel),
                            hasApiKey = !key.isNullOrBlank(),
                            maskedKey = ExternalAiEndpointResolver.maskApiKey(key),
                            enabled = obj.optBoolean("enabled", true)
                        )
                    )
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed to parse external AI providers: ${err.message}")
            }
        }
        _providers.value = loaded
        val savedActive = prefs.getString(KEY_ACTIVE_PROVIDER_ID, null)?.takeIf { it.isNotBlank() }
        _activeProviderId.value = savedActive?.takeIf { id -> loaded.any { it.id == id } }
            ?: loaded.firstOrNull { it.enabled && it.hasApiKey }?.id
    }

    private fun persistProviders(list: List<ExternalAiProviderConfig>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("platform", p.platform.name)
                    .put("baseUrl", p.baseUrl)
                    .put("model", p.model)
                    .put("enabled", p.enabled)
            )
        }
        prefs.edit().putString(KEY_PROVIDERS_JSON, arr.toString()).apply()
        _providers.value = list
    }

    private fun storeApiKey(providerId: String, rawKey: String) {
        val encryptedOk = runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val encrypted = cipher.doFinal(rawKey.toByteArray(Charsets.UTF_8))
            prefs.edit()
                .putString("$KEY_SECRET_PREFIX$providerId", Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString("$KEY_SECRET_IV_PREFIX$providerId", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .remove("$KEY_SECRET_PLAIN_PREFIX$providerId")
                .apply()
            true
        }.getOrDefault(false)

        if (!encryptedOk) {
            prefs.edit()
                .putString("$KEY_SECRET_PLAIN_PREFIX$providerId", rawKey)
                .apply()
        }
    }

    private fun clearApiKey(providerId: String) {
        prefs.edit()
            .remove("$KEY_SECRET_PREFIX$providerId")
            .remove("$KEY_SECRET_IV_PREFIX$providerId")
            .remove("$KEY_SECRET_PLAIN_PREFIX$providerId")
            .apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}
