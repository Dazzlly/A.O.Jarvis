package com.example.cloud

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.example.ai.configureAppCheck
import com.example.ai.isAppCheckConfigured
import com.example.ai.resetAppCheckConfiguredState
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.auth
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
private const val KEY_REGISTERED_SHA1S = "registered_sha1s"
private const val KEY_OTHER_PACKAGE_SHA1S = "other_package_sha1s"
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
    val registeredSha1: String? = null,
    val registeredSha1s: List<String> = listOfNotNull(registeredSha1),
    val otherPackageSha1s: Map<String, List<String>> = emptyMap(),
    val matchedPackageName: String? = null
)

data class FirebaseDiagnosticsSnapshot(
    val isFirebaseInitialized: Boolean,
    val projectId: String?,
    val hasWebClientId: Boolean,
    val oauthClientSource: String? = null,
    val apkSigningSha1: String?,
    val apkSigningSha256: String? = null,
    val registeredSha1: String?,
    val registeredSha1s: List<String> = listOfNotNull(registeredSha1),
    val sha1MatchesGoogleServices: Boolean?,
    val sha1RegisteredUnderWrongPackage: String? = null,
    val missingPackageInBuildJson: Boolean = false,
    val foundPackagesInBuildJson: List<String> = emptyList(),
    val isDebugBuild: Boolean,
    val appCheckMode: String,
    val appCheckDebugToken: String?,
    val isCrashlyticsActive: Boolean,
    val hasImportedRuntimeConfig: Boolean,
    val isAuthSignedIn: Boolean = false,
    val signedInEmail: String? = null
)

/**
 * Gerencia a inicialização segura do Firebase, verificação de múltiplos certificados SHA-1/SHA-256,
 * detecção de cadastro de SHA-1 no pacote errado no Firebase Console e leitura dinâmica do `client_id`
 * OAuth 2.0 específico para `com.aistudio.openjarvis.vkmqrx` a partir de `google-services.json`
 * (extraído no build via BuildConfig ou importado em runtime pelo usuário).
 */
object FirebaseRuntimeConfig {

    private val _configRevision = MutableStateFlow(0)
    val configRevision: StateFlow<Int> = _configRevision.asStateFlow()

    private val _authStateRevision = MutableStateFlow(0)
    val authStateRevision: StateFlow<Int> = _authStateRevision.asStateFlow()

    fun notifyAuthStateChanged() {
        _authStateRevision.value = _authStateRevision.value + 1
    }

    @Synchronized
    fun initializeFromSavedConfigOnly(context: Context): Boolean {
        if (!FirebaseToggle.isEnabled(context)) return false
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isNotEmpty()) return true
        val saved = readSavedConfig(appContext) ?: return false
        val ok = initializeFromConfig(appContext, saved)
        if (ok) {
            _configRevision.value = _configRevision.value + 1
        }
        return ok
    }

    @Synchronized
    fun ensureFirebaseInitialized(context: Context, appCheckIntent: Intent? = null): Boolean {
        // Firebase opcional: toggle desligado = nunca inicializa.
        if (!FirebaseToggle.isEnabled(context)) return false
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

        if (initialized && (!isAppCheckConfigured() || appCheckIntent != null)) {
            runCatching { configureAppCheck(appContext, appCheckIntent) }
        }
        if (!alreadyRunning && initialized) {
            _configRevision.value = _configRevision.value + 1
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

    fun resolveRegisteredSha1s(context: Context): List<String> {
        val appContext = context.applicationContext
        val importedList = readSavedConfig(appContext)?.registeredSha1s.orEmpty().filter { it.isNotBlank() }
        if (importedList.isNotEmpty()) return importedList

        val fromMulti = parseSha1List(BuildConfig.FIREBASE_REGISTERED_SHA1S)
        if (fromMulti.isNotEmpty()) return fromMulti

        return listOfNotNull(
            BuildConfig.FIREBASE_REGISTERED_SHA1.trim().takeIf { it.isNotBlank() }?.let(::normalizeSha1)
        )
    }

    fun resolveRegisteredSha1(context: Context): String? {
        return resolveRegisteredSha1s(context).firstOrNull()
    }

    fun resolveOtherPackageSha1s(context: Context): Map<String, List<String>> {
        val appContext = context.applicationContext
        val imported = readSavedConfig(appContext)?.otherPackageSha1s
        if (!imported.isNullOrEmpty()) return imported
        return parseOtherPackageSha1Map(BuildConfig.FIREBASE_OTHER_PACKAGE_SHA1S)
    }

    fun getActiveProjectId(context: Context): String? {
        val appContext = context.applicationContext
        if (ensureFirebaseInitialized(appContext)) {
            val fromApp = runCatching { FirebaseApp.getInstance().options.projectId }.getOrNull()
            if (!fromApp.isNullOrBlank()) return fromApp
        }
        return readSavedConfig(appContext)?.projectId
            ?: BuildConfig.FIREBASE_PROJECT_ID.trim().takeIf { it.isNotBlank() }
    }

    fun hasImportedRuntimeConfig(context: Context): Boolean {
        return readSavedConfig(context.applicationContext) != null
    }

    /**
     * Calcula a impressão digital SHA-1 real do certificado que assinou este APK instalado.
     */
    fun getAppSigningSha1(context: Context): String? {
        return getAppSigningDigest(context, "SHA-1")
    }

    /**
     * Calcula a impressão digital SHA-256 real do certificado que assinou este APK instalado.
     */
    fun getAppSigningSha256(context: Context): String? {
        return getAppSigningDigest(context, "SHA-256")
    }

    private fun getAppSigningDigest(context: Context, algorithm: String): String? {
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
            val digest = MessageDigest.getInstance(algorithm).digest(certBytes)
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
        val apkSha256 = getAppSigningSha256(appContext)
        val registeredSha1s = resolveRegisteredSha1s(appContext)
        val otherPackageSha1s = resolveOtherPackageSha1s(appContext)

        val shaMatches = if (!apkSha1.isNullOrBlank() && registeredSha1s.isNotEmpty()) {
            val cleanApkSha1 = apkSha1.replace(":", "")
            registeredSha1s.any { it.replace(":", "").equals(cleanApkSha1, ignoreCase = true) }
        } else {
            null
        }

        val wrongPackageMatch = if (!apkSha1.isNullOrBlank() && shaMatches != true) {
            findWrongPackageForSha1(apkSha1, otherPackageSha1s)
        } else {
            null
        }

        val foundBuildPackages = BuildConfig.FIREBASE_FOUND_PACKAGES_IN_JSON
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val missingPackageInBuildJson = !BuildConfig.FIREBASE_HAS_MATCHING_PACKAGE_CLIENT &&
            foundBuildPackages.isNotEmpty() &&
            !hasImportedRuntimeConfig(appContext)

        val resolvedClient = OAuthClientIdLoader.resolveClientId(appContext)
        val liveAuthUser = if (initialized) runCatching { Firebase.auth.currentUser }.getOrNull() else null
        return FirebaseDiagnosticsSnapshot(
            isFirebaseInitialized = initialized,
            projectId = getActiveProjectId(appContext),
            hasWebClientId = resolvedClient != null,
            oauthClientSource = resolvedClient?.source?.displayLabel,
            apkSigningSha1 = apkSha1,
            apkSigningSha256 = apkSha256,
            registeredSha1 = registeredSha1s.firstOrNull(),
            registeredSha1s = registeredSha1s,
            sha1MatchesGoogleServices = shaMatches,
            sha1RegisteredUnderWrongPackage = wrongPackageMatch,
            missingPackageInBuildJson = missingPackageInBuildJson,
            foundPackagesInBuildJson = foundBuildPackages,
            isDebugBuild = BuildConfig.DEBUG,
            appCheckMode = if (BuildConfig.DEBUG) "Debug Provider" else "reCAPTCHA Enterprise",
            appCheckDebugToken = getAppCheckDebugToken(appContext),
            isCrashlyticsActive = initialized,
            hasImportedRuntimeConfig = hasImportedRuntimeConfig(appContext),
            isAuthSignedIn = liveAuthUser != null,
            signedInEmail = liveAuthUser?.email?.takeIf { it.isNotBlank() }
                ?: liveAuthUser?.displayName?.takeIf { it.isNotBlank() }
                ?: liveAuthUser?.uid
        )
    }

    internal fun findWrongPackageForSha1(
        apkSha1: String,
        otherPackageSha1s: Map<String, List<String>>
    ): String? {
        val cleanApk = apkSha1.replace(":", "")
        return otherPackageSha1s.entries.firstOrNull { (_, hashes) ->
            hashes.any { it.replace(":", "").equals(cleanApk, ignoreCase = true) }
        }?.key
    }

    @Synchronized
    fun importGoogleServicesJson(context: Context, rawJson: String): Result<String> {
        val appContext = context.applicationContext
        val parsed = parseGoogleServicesJson(rawJson, appContext.packageName)
            .getOrElse { return Result.failure(it) }
        if (!parsed.matchedPackageName.isNullOrBlank() && parsed.matchedPackageName != appContext.packageName) {
            return Result.failure(
                IllegalArgumentException(
                    "Este google-services.json contém apenas o pacote \"${parsed.matchedPackageName}\", mas este APK usa \"${appContext.packageName}\". Cadastre o app Android \"${appContext.packageName}\" no Firebase Console e baixe o arquivo atualizado."
                )
            )
        }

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
            .putString(KEY_REGISTERED_SHA1S, parsed.registeredSha1s.joinToString(","))
            .putString(KEY_OTHER_PACKAGE_SHA1S, serializeOtherPackageSha1Map(parsed.otherPackageSha1s))
            .commit()

        val needsReinit = if (FirebaseApp.getApps(appContext).isNotEmpty()) {
            val currentOpts = runCatching { FirebaseApp.getInstance().options }.getOrNull()
            val changed = currentOpts == null ||
                currentOpts.projectId != parsed.projectId ||
                currentOpts.applicationId != parsed.applicationId ||
                currentOpts.apiKey != parsed.apiKey
            if (changed) {
                runCatching { FirebaseApp.getInstance().delete() }
                resetAppCheckConfiguredState()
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
            // and collect SHA-1s of other package entries to detect accidental cross-package registrations
            var selectedClient: JSONObject? = null
            var matchedPkg: String? = null
            val otherPackageSha1s = linkedMapOf<String, MutableList<String>>()

            for (i in 0 until clients.length()) {
                val c = clients.optJSONObject(i) ?: continue
                val pkg = c.optJSONObject("client_info")
                    ?.optJSONObject("android_client_info")
                    ?.optString("package_name")
                    ?.trim()
                    .orEmpty()
                if (pkg == packageName) {
                    selectedClient = c
                    matchedPkg = pkg
                } else if (pkg.isNotBlank()) {
                    val oAuthArr = c.optJSONArray("oauth_client")
                    if (oAuthArr != null) {
                        for (j in 0 until oAuthArr.length()) {
                            val oc = oAuthArr.optJSONObject(j) ?: continue
                            if (oc.optInt("client_type") == 1) {
                                val hash = normalizeSha1(
                                    oc.optJSONObject("android_info")?.optString("certificate_hash").orEmpty()
                                )
                                if (hash.isNotBlank()) {
                                    otherPackageSha1s.getOrPut(pkg) { mutableListOf() }.add(hash)
                                }
                            }
                        }
                    }
                }
            }

            if (selectedClient == null) {
                selectedClient = clients.optJSONObject(0)
                matchedPkg = selectedClient?.optJSONObject("client_info")
                    ?.optJSONObject("android_client_info")
                    ?.optString("package_name")
                    ?.trim()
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
            val registeredSha1s = mutableListOf<String>()
            val oauthClients = client.optJSONArray("oauth_client")
            if (oauthClients != null) {
                for (i in 0 until oauthClients.length()) {
                    val oc = oauthClients.optJSONObject(i) ?: continue
                    val clientType = oc.optInt("client_type")
                    val cid = oc.optString("client_id").trim()
                    if (clientType == 3 && webClientId == null && cid.isNotBlank()) {
                        webClientId = cid
                    } else if (clientType == 1) {
                        val aInfo = oc.optJSONObject("android_info")
                        val pkg = aInfo?.optString("package_name")?.trim()
                        if (pkg.isNullOrBlank() || pkg == packageName || pkg == matchedPkg) {
                            if (androidClientId == null && cid.isNotBlank()) {
                                androidClientId = cid
                            }
                            val formatted = normalizeSha1(aInfo?.optString("certificate_hash").orEmpty())
                            if (formatted.isNotBlank() && formatted !in registeredSha1s) {
                                registeredSha1s.add(formatted)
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
                registeredSha1 = registeredSha1s.firstOrNull(),
                registeredSha1s = registeredSha1s.toList(),
                otherPackageSha1s = otherPackageSha1s.mapValues { it.value.distinct() },
                matchedPackageName = matchedPkg
            )
        }
    }

    private fun readSavedConfig(appContext: Context): ParsedGoogleServicesConfig? {
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val projectId = prefs.getString(KEY_PROJECT_ID, "").orEmpty().trim()
        val appId = prefs.getString(KEY_APP_ID, "").orEmpty().trim()
        val apiKey = prefs.getString(KEY_API_KEY, "").orEmpty().trim()
        if (projectId.isBlank() || appId.isBlank() || apiKey.isBlank()) return null

        val singleSha1 = prefs.getString(KEY_REGISTERED_SHA1, "")?.trim()?.ifBlank { null }
        val multiSha1s = parseSha1List(prefs.getString(KEY_REGISTERED_SHA1S, "").orEmpty())
            .ifEmpty { listOfNotNull(singleSha1?.let(::normalizeSha1)) }

        return ParsedGoogleServicesConfig(
            projectId = projectId,
            applicationId = appId,
            apiKey = apiKey,
            storageBucket = prefs.getString(KEY_STORAGE_BUCKET, "")?.trim()?.ifBlank { null },
            gcmSenderId = prefs.getString(KEY_GCM_SENDER_ID, "")?.trim()?.ifBlank { null },
            oauthWebClientId = prefs.getString(KEY_OAUTH_WEB_CLIENT_ID, "")?.trim()?.ifBlank { null },
            oauthAndroidClientId = prefs.getString(KEY_OAUTH_ANDROID_CLIENT_ID, "")?.trim()?.ifBlank { null },
            registeredSha1 = multiSha1s.firstOrNull() ?: singleSha1,
            registeredSha1s = multiSha1s,
            otherPackageSha1s = parseOtherPackageSha1Map(prefs.getString(KEY_OTHER_PACKAGE_SHA1S, "").orEmpty())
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

    internal fun normalizeSha1(raw: String): String {
        val cleaned = raw.trim().replace(":", "").uppercase(Locale.US)
        if (cleaned.isBlank()) return ""
        return if (cleaned.length == 40) {
            cleaned.chunked(2).joinToString(":")
        } else {
            cleaned
        }
    }

    private fun parseSha1List(raw: String): List<String> {
        return raw.split(",")
            .map { normalizeSha1(it) }
            .filter { it.isNotBlank() }
            .distinct()
    }

    private fun serializeOtherPackageSha1Map(map: Map<String, List<String>>): String {
        return map.entries.flatMap { (pkg, hashes) ->
            hashes.map { "$pkg=$it" }
        }.distinct().joinToString(";")
    }

    internal fun parseOtherPackageSha1Map(raw: String): Map<String, List<String>> {
        if (raw.isBlank()) return emptyMap()
        val result = linkedMapOf<String, MutableList<String>>()
        raw.split(";").forEach { entry ->
            val idx = entry.indexOf('=')
            if (idx > 0) {
                val pkg = entry.substring(0, idx).trim()
                val hash = normalizeSha1(entry.substring(idx + 1))
                if (pkg.isNotBlank() && hash.isNotBlank()) {
                    result.getOrPut(pkg) { mutableListOf() }.add(hash)
                }
            }
        }
        return result.mapValues { it.value.distinct() }
    }
}
