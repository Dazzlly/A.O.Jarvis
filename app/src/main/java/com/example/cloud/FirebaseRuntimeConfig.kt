package com.example.cloud

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.example.ai.configureAppCheck
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

private const val TAG = "FirebaseRuntimeConfig"
private const val PREFS_NAME = "jarvis_firebase_runtime_cfg"
private const val KEY_APP_ID = "app_id"
private const val KEY_API_KEY = "api_key"
private const val KEY_PROJECT_ID = "project_id"
private const val KEY_STORAGE_BUCKET = "storage_bucket"
private const val KEY_GCM_SENDER_ID = "gcm_sender_id"
private const val KEY_OAUTH_WEB_CLIENT_ID = "oauth_web_client_id"
private const val KEY_OAUTH_ANDROID_CLIENT_ID = "oauth_android_client_id"
private const val KEY_REGISTERED_SHA1 = "registered_sha1"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

data class ParsedGoogleServicesConfig(
    val projectId: String,
    val applicationId: String,
    val apiKey: String,
    val storageBucket: String?,
    val gcmSenderId: String?,
    val oauthWebClientId: String?,
    val oauthAndroidClientId: String? = null,
    val registeredSha1: String? = null
)

data class FirebaseDiagnosticsSnapshot(
    val isFirebaseInitialized: Boolean,
    val projectId: String?,
    val hasWebClientId: Boolean,
    val oauthClientSource: String? = null,
    val apkSigningSha1: String?,
    val registeredSha1: String?,
    val sha1MatchesGoogleServices: Boolean?,
    val isDebugBuild: Boolean,
    val appCheckMode: String,
    val appCheckDebugToken: String?,
    val isCrashlyticsActive: Boolean,
    val hasImportedRuntimeConfig: Boolean
)

/**
 * Gerencia a inicialização segura do Firebase e a leitura do `client_id` OAuth 2.0 específico
 * para o pacote `com.aistudio.openjarvis.vkmqrx` diretamente do `google-services.json`
 * (extraído no build via BuildConfig ou importado em runtime pelo usuário), sem depender de
 * `R.string.default_web_client_id` nem de valores fixos no código-fonte.
 */
object FirebaseRuntimeConfig {

    private val _configRevision = MutableStateFlow(0)
    val configRevision: StateFlow<Int> = _configRevision.asStateFlow()

    @Volatile
    private var appCheckEnsuredForRevision = -1

    @Synchronized
    fun ensureFirebaseInitialized(context: Context): Boolean {
        val appContext = context.applicationContext
        val alreadyRunning = FirebaseApp.getApps(appContext).isNotEmpty()
        val initialized = if (alreadyRunning) {
            true
        } else {
            // 1) Try standard build-time FirebaseApp initialization from google-services.json
            val defaultApp = runCatching { FirebaseApp.initializeApp(appContext) }.getOrNull()
            if (defaultApp != null || FirebaseApp.getApps(appContext).isNotEmpty()) {
                true
            } else {
                // 2) Fallback: load user-imported google-services.json stored privately on device
                val saved = readSavedConfig(appContext)
                if (saved != null) initializeFromConfig(appContext, saved) else false
            }
        }

        if (initialized && appCheckEnsuredForRevision != _configRevision.value) {
            appCheckEnsuredForRevision = _configRevision.value
            runCatching { configureAppCheck(appContext, null) }
        }
        return initialized
    }

    fun isFirebaseAvailable(context: Context): Boolean {
        return ensureFirebaseInitialized(context)
    }

    fun resolveImportedOAuthWebClientId(context: Context): String? {
        return readSavedConfig(context.applicationContext)?.oauthWebClientId?.takeIf { it.isNotBlank() }
    }

    fun resolveImportedOAuthAndroidClientId(context: Context): String? {
        return readSavedConfig(context.applicationContext)?.oauthAndroidClientId?.takeIf { it.isNotBlank() }
    }

    /**
     * Resolve o `client_id` OAuth 2.0 Web (client_type == 3) vinculado ao pacote
     * `com.aistudio.openjarvis.vkmqrx` no `google-services.json`.
     * Prioriza um `google-services.json` importado em runtime; caso contrário, usa o valor
     * extraído diretamente de `app/google-services.json` no Gradle via `BuildConfig`.
     */
    fun resolveOAuthWebClientId(context: Context): String? {
        val resolved = OAuthClientIdLoader.resolveClientId(context)
        if (resolved != null && resolved.isWebClient) {
            return resolved.clientId
        }
        val appContext = context.applicationContext
        val importedClientId = resolveImportedOAuthWebClientId(appContext)
        if (importedClientId != null) {
            return importedClientId
        }
        return BuildConfig.GOOGLE_OAUTH_WEB_CLIENT_ID.trim().takeIf { it.isNotBlank() }
    }

    fun resolveOAuthAndroidClientId(context: Context): String? {
        val appContext = context.applicationContext
        val imported = resolveImportedOAuthAndroidClientId(appContext)
        if (imported != null) return imported
        return BuildConfig.GOOGLE_OAUTH_ANDROID_CLIENT_ID.trim().takeIf { it.isNotBlank() }
    }

    fun resolveRegisteredSha1(context: Context): String? {
        val appContext = context.applicationContext
        val imported = readSavedConfig(appContext)?.registeredSha1?.takeIf { it.isNotBlank() }
        if (imported != null) return imported
        return BuildConfig.FIREBASE_REGISTERED_SHA1.trim().takeIf { it.isNotBlank() }
    }

    fun getActiveProjectId(context: Context): String? {
        val appContext = context.applicationContext
        if (ensureFirebaseInitialized(appContext)) {
            val fromApp = runCatching { FirebaseApp.getInstance().options.projectId }.getOrNull()
            if (!fromApp.isNullOrBlank()) return fromApp
        }
        return readSavedConfig(appContext)?.projectId
    }

    fun hasImportedRuntimeConfig(context: Context): Boolean {
        return readSavedConfig(context.applicationContext) != null
    }

    /**
     * Calcula a impressão digital SHA-1 real do certificado que assinou este APK instalado.
     */
    fun getAppSigningSha1(context: Context): String? {
        val appContext = context.applicationContext
        return runCatching {
            val pm = appContext.packageManager
            val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo
                val sigs = if (signingInfo?.hasMultipleSigners() == true) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo?.signingCertificateHistory
                }
                sigs?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?.firstOrNull()?.toByteArray()
            }

            if (certBytes == null) return@runCatching null
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { byte ->
                String.format(Locale.US, "%02X", byte)
            }
        }.getOrNull()
    }

    fun getAppCheckDebugToken(context: Context): String? {
        if (!BuildConfig.DEBUG) return null
        val appContext = context.applicationContext
        if (!ensureFirebaseInitialized(appContext)) return null
        return runCatching {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = appContext.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            prefs.getString(DEBUG_SECRET_KEY, null)?.trim()?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun inspectDiagnostics(context: Context): FirebaseDiagnosticsSnapshot {
        val appContext = context.applicationContext
        val initialized = ensureFirebaseInitialized(appContext)
        val apkSha1 = getAppSigningSha1(appContext)
        val registeredSha1 = resolveRegisteredSha1(appContext)
        val shaMatches = if (!apkSha1.isNullOrBlank() && !registeredSha1.isNullOrBlank()) {
            apkSha1.replace(":", "").equals(registeredSha1.replace(":", ""), ignoreCase = true)
        } else {
            null
        }
        val resolvedClient = OAuthClientIdLoader.resolveClientId(appContext)
        return FirebaseDiagnosticsSnapshot(
            isFirebaseInitialized = initialized,
            projectId = getActiveProjectId(appContext),
            hasWebClientId = resolvedClient != null,
            oauthClientSource = resolvedClient?.source?.displayLabel,
            apkSigningSha1 = apkSha1,
            registeredSha1 = registeredSha1,
            sha1MatchesGoogleServices = shaMatches,
            isDebugBuild = BuildConfig.DEBUG,
            appCheckMode = if (BuildConfig.DEBUG) "Debug Provider" else "reCAPTCHA Enterprise",
            appCheckDebugToken = getAppCheckDebugToken(appContext),
            isCrashlyticsActive = initialized,
            hasImportedRuntimeConfig = hasImportedRuntimeConfig(appContext)
        )
    }

    @Synchronized
    fun importGoogleServicesJson(context: Context, rawJson: String): Result<String> {
        val appContext = context.applicationContext
        val parsed = parseGoogleServicesJson(rawJson, appContext.packageName)
            .getOrElse { return Result.failure(it) }

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_PROJECT_ID, parsed.projectId)
            .putString(KEY_APP_ID, parsed.applicationId)
            .putString(KEY_API_KEY, parsed.apiKey)
            .putString(KEY_STORAGE_BUCKET, parsed.storageBucket.orEmpty())
            .putString(KEY_GCM_SENDER_ID, parsed.gcmSenderId.orEmpty())
            .putString(KEY_OAUTH_WEB_CLIENT_ID, parsed.oauthWebClientId.orEmpty())
            .putString(KEY_OAUTH_ANDROID_CLIENT_ID, parsed.oauthAndroidClientId.orEmpty())
            .putString(KEY_REGISTERED_SHA1, parsed.registeredSha1.orEmpty())
            .commit()

        val needsReinit = if (FirebaseApp.getApps(appContext).isNotEmpty()) {
            val currentOpts = runCatching { FirebaseApp.getInstance().options }.getOrNull()
            val changed = currentOpts == null ||
                currentOpts.projectId != parsed.projectId ||
                currentOpts.applicationId != parsed.applicationId ||
                currentOpts.apiKey != parsed.apiKey
            if (changed) {
                runCatching { FirebaseApp.getInstance().delete() }
            }
            changed
        } else {
            true
        }

        val initialized = if (!needsReinit) {
            true
        } else {
            initializeFromConfig(appContext, parsed)
        }

        if (!initialized) {
            return Result.failure(IllegalStateException("Não foi possível inicializar o Firebase com os dados informados."))
        }

        runCatching { configureAppCheck(appContext, null) }
        runCatching { CrashlyticsLogger.initialize(appContext) }
        appCheckEnsuredForRevision = _configRevision.value + 1
        _configRevision.value = _configRevision.value + 1
        return Result.success(parsed.projectId)
    }

    fun parseGoogleServicesJson(rawJson: String, packageName: String): Result<ParsedGoogleServicesConfig> {
        return runCatching {
            val root = JSONObject(rawJson.trim())
            val projectInfo = root.optJSONObject("project_info")
                ?: throw IllegalArgumentException("Campo project_info ausente no google-services.json.")

            val projectId = projectInfo.optString("project_id").trim()
            val gcmSenderId = projectInfo.optString("project_number").trim().ifBlank { null }
            val storageBucket = projectInfo.optString("storage_bucket").trim().ifBlank { null }

            val clients = root.optJSONArray("client")
                ?: throw IllegalArgumentException("Campo client ausente no google-services.json.")
            if (clients.length() == 0) {
                throw IllegalArgumentException("Nenhum cliente Android encontrado no google-services.json.")
            }

            // Strictly prefer client matching our exact package name (com.aistudio.openjarvis.vkmqrx)
            var selectedClient: JSONObject? = null
            for (i in 0 until clients.length()) {
                val c = clients.optJSONObject(i) ?: continue
                val pkg = c.optJSONObject("client_info")
                    ?.optJSONObject("android_client_info")
                    ?.optString("package_name")
                    ?.trim()
                if (pkg == packageName) {
                    selectedClient = c
                    break
                }
            }
            if (selectedClient == null) {
                selectedClient = clients.optJSONObject(0)
            }

            val client = selectedClient
                ?: throw IllegalArgumentException("Cliente Android inválido no google-services.json.")

            val appId = client.optJSONObject("client_info")
                ?.optString("mobilesdk_app_id")
                ?.trim()
                .orEmpty()

            val apiKeyArray = client.optJSONArray("api_key")
            val apiKey = (0 until (apiKeyArray?.length() ?: 0))
                .asSequence()
                .mapNotNull { idx -> apiKeyArray?.optJSONObject(idx)?.optString("current_key")?.trim() }
                .firstOrNull { it.isNotBlank() }
                .orEmpty()

            var webClientId: String? = null
            var androidClientId: String? = null
            var registeredSha1: String? = null
            val oauthClients = client.optJSONArray("oauth_client")
            if (oauthClients != null) {
                for (i in 0 until oauthClients.length()) {
                    val oc = oauthClients.optJSONObject(i) ?: continue
                    val clientType = oc.optInt("client_type")
                    val cid = oc.optString("client_id").trim()
                    if (clientType == 3 && webClientId == null && cid.isNotBlank()) {
                        webClientId = cid
                    } else if (clientType == 1 && androidClientId == null) {
                        val aInfo = oc.optJSONObject("android_info")
                        val pkg = aInfo?.optString("package_name")?.trim()
                        if (pkg.isNullOrBlank() || pkg == packageName) {
                            if (cid.isNotBlank()) androidClientId = cid
                            val certHash = aInfo?.optString("certificate_hash")?.trim().orEmpty()
                            if (certHash.length == 40) {
                                registeredSha1 = certHash.uppercase(Locale.US).chunked(2).joinToString(":")
                            } else if (certHash.isNotBlank()) {
                                registeredSha1 = certHash.uppercase(Locale.US)
                            }
                        }
                    }
                }
            }
            if (webClientId == null) {
                val otherOauth = client.optJSONObject("services")
                    ?.optJSONObject("appinvite_service")
                    ?.optJSONArray("other_platform_oauth_client")
                if (otherOauth != null) {
                    for (i in 0 until otherOauth.length()) {
                        val oc = otherOauth.optJSONObject(i) ?: continue
                        if (oc.optInt("client_type") == 3) {
                            val cid = oc.optString("client_id").trim()
                            if (cid.isNotBlank()) {
                                webClientId = cid
                                break
                            }
                        }
                    }
                }
            }

            require(projectId.isNotBlank()) { "project_id ausente no google-services.json." }
            require(appId.isNotBlank()) { "mobilesdk_app_id ausente no google-services.json." }
            require(apiKey.isNotBlank()) { "api_key.current_key ausente no google-services.json." }

            ParsedGoogleServicesConfig(
                projectId = projectId,
                applicationId = appId,
                apiKey = apiKey,
                storageBucket = storageBucket,
                gcmSenderId = gcmSenderId,
                oauthWebClientId = webClientId,
                oauthAndroidClientId = androidClientId,
                registeredSha1 = registeredSha1
            )
        }
    }

    private fun readSavedConfig(appContext: Context): ParsedGoogleServicesConfig? {
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val projectId = prefs.getString(KEY_PROJECT_ID, "").orEmpty().trim()
        val appId = prefs.getString(KEY_APP_ID, "").orEmpty().trim()
        val apiKey = prefs.getString(KEY_API_KEY, "").orEmpty().trim()
        if (projectId.isBlank() || appId.isBlank() || apiKey.isBlank()) return null

        return ParsedGoogleServicesConfig(
            projectId = projectId,
            applicationId = appId,
            apiKey = apiKey,
            storageBucket = prefs.getString(KEY_STORAGE_BUCKET, "")?.trim()?.ifBlank { null },
            gcmSenderId = prefs.getString(KEY_GCM_SENDER_ID, "")?.trim()?.ifBlank { null },
            oauthWebClientId = prefs.getString(KEY_OAUTH_WEB_CLIENT_ID, "")?.trim()?.ifBlank { null },
            oauthAndroidClientId = prefs.getString(KEY_OAUTH_ANDROID_CLIENT_ID, "")?.trim()?.ifBlank { null },
            registeredSha1 = prefs.getString(KEY_REGISTERED_SHA1, "")?.trim()?.ifBlank { null }
        )
    }

    private fun initializeFromConfig(
        appContext: Context,
        config: ParsedGoogleServicesConfig
    ): Boolean {
        return runCatching {
            val builder = FirebaseOptions.Builder()
                .setApplicationId(config.applicationId)
                .setApiKey(config.apiKey)
                .setProjectId(config.projectId)
            config.storageBucket?.let { builder.setStorageBucket(it) }
            config.gcmSenderId?.let { builder.setGcmSenderId(it) }
            FirebaseApp.initializeApp(appContext, builder.build())
            Log.i(TAG, "Firebase initialized dynamically for project=${config.projectId}")
            true
        }.onFailure { err ->
            Log.e(TAG, "Dynamic FirebaseApp initialization failed", err)
        }.getOrDefault(false)
    }
}
