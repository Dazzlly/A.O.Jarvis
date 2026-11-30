package com.example.cloud

import android.content.Context
import androidx.credentials.GetCredentialRequest
import com.example.BuildConfig
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption

enum class OAuthClientIdSource(val displayLabel: String) {
    RUNTIME_IMPORTED_WEB("google-services.json importado (Web Client)"),
    BUILD_CONFIG_WEB("BuildConfig.GOOGLE_OAUTH_WEB_CLIENT_ID"),
    RUNTIME_IMPORTED_ANDROID("google-services.json importado (Android Client - fallback)"),
    BUILD_CONFIG_ANDROID("BuildConfig.GOOGLE_OAUTH_ANDROID_CLIENT_ID (fallback)")
}

data class ResolvedOAuthClientId(
    val clientId: String,
    val source: OAuthClientIdSource,
    val isWebClient: Boolean,
    val warning: String? = null
)

/**
 * Utilitário dedicado para carregar dinamicamente o `client_id` OAuth 2.0 a partir dos
 * campos gerados em `BuildConfig` (`GOOGLE_OAUTH_WEB_CLIENT_ID` e `GOOGLE_OAUTH_ANDROID_CLIENT_ID`)
 * ou de um `google-services.json` importado em runtime, sem qualquer referência hardcoded.
 *
 * Prioridade:
 * 1) Web Client ID (`client_type == 3`) importado em runtime (se o usuário atualizou o JSON no aparelho)
 * 2) `BuildConfig.GOOGLE_OAUTH_WEB_CLIENT_ID` (extraído no Gradle para `com.aistudio.openjarvis.vkmqrx`)
 * 3) Fallback para Android Client ID (`client_type == 1`) via runtime ou `BuildConfig.GOOGLE_OAUTH_ANDROID_CLIENT_ID`
 *    com aviso diagnóstico (o Credential Manager + Firebase Auth requerem preferencialmente um Web Client ID).
 */
object OAuthClientIdLoader {

    private const val ANDROID_CLIENT_FALLBACK_WARNING =
        "Usando GOOGLE_OAUTH_ANDROID_CLIENT_ID como fallback; para emitir ID Tokens no Firebase Auth, confirme a existência de um OAuth Web Client (client_type 3) no google-services.json."

    /**
     * Valida estruturalmente se uma string parece um OAuth 2.0 Client ID válido do Google
     * (prefixo numérico do projeto seguido por hífen e sufixo de domínio Google), sem hardcode de IDs.
     */
    fun isValidGoogleClientIdFormat(candidate: String?): Boolean {
        val value = candidate?.trim().orEmpty()
        if (value.length < 16 || value.contains(" ")) return false
        val dashIdx = value.indexOf('-')
        if (dashIdx <= 0) return false
        val projectPrefix = value.substring(0, dashIdx)
        if (!projectPrefix.all { it.isDigit() }) return false
        val suffix = value.substring(dashIdx + 1)
        return suffix.endsWith("googleusercontent.com", ignoreCase = true) && suffix.length > 24
    }

    /**
     * Resolve o `client_id` dinamicamente a partir das fontes disponíveis, priorizando o Web Client ID.
     */
    fun resolveClientId(context: Context): ResolvedOAuthClientId? {
        val appContext = context.applicationContext
        val importedWeb = FirebaseRuntimeConfig.resolveImportedOAuthWebClientId(appContext)
        val importedAndroid = FirebaseRuntimeConfig.resolveImportedOAuthAndroidClientId(appContext)
        return resolveFromSources(
            importedWebClientId = importedWeb,
            buildConfigWebClientId = readBuildConfigField("GOOGLE_OAUTH_WEB_CLIENT_ID")
                ?: BuildConfig.GOOGLE_OAUTH_WEB_CLIENT_ID,
            importedAndroidClientId = importedAndroid,
            buildConfigAndroidClientId = readBuildConfigField("GOOGLE_OAUTH_ANDROID_CLIENT_ID")
                ?: BuildConfig.GOOGLE_OAUTH_ANDROID_CLIENT_ID
        )
    }

    /**
     * Função pura e testável que resolve a prioridade entre Web Client ID e Android Client ID.
     */
    internal fun resolveFromSources(
        importedWebClientId: String?,
        buildConfigWebClientId: String?,
        importedAndroidClientId: String?,
        buildConfigAndroidClientId: String?
    ): ResolvedOAuthClientId? {
        val runtimeWeb = importedWebClientId?.trim()?.takeIf { isValidGoogleClientIdFormat(it) }
        if (runtimeWeb != null) {
            return ResolvedOAuthClientId(
                clientId = runtimeWeb,
                source = OAuthClientIdSource.RUNTIME_IMPORTED_WEB,
                isWebClient = true
            )
        }

        val bcWeb = buildConfigWebClientId?.trim()?.takeIf { isValidGoogleClientIdFormat(it) }
        if (bcWeb != null) {
            return ResolvedOAuthClientId(
                clientId = bcWeb,
                source = OAuthClientIdSource.BUILD_CONFIG_WEB,
                isWebClient = true
            )
        }

        val runtimeAndroid = importedAndroidClientId?.trim()?.takeIf { isValidGoogleClientIdFormat(it) }
        if (runtimeAndroid != null) {
            return ResolvedOAuthClientId(
                clientId = runtimeAndroid,
                source = OAuthClientIdSource.RUNTIME_IMPORTED_ANDROID,
                isWebClient = false,
                warning = ANDROID_CLIENT_FALLBACK_WARNING
            )
        }

        val bcAndroid = buildConfigAndroidClientId?.trim()?.takeIf { isValidGoogleClientIdFormat(it) }
        if (bcAndroid != null) {
            return ResolvedOAuthClientId(
                clientId = bcAndroid,
                source = OAuthClientIdSource.BUILD_CONFIG_ANDROID,
                isWebClient = false,
                warning = ANDROID_CLIENT_FALLBACK_WARNING
            )
        }

        return null
    }

    /**
     * Constrói um `GetCredentialRequest` com `GetSignInWithGoogleOption` usando o `client_id`
     * carregado dinamicamente de `BuildConfig` / configuração runtime.
     */
    fun buildSignInWithGoogleRequest(context: Context): Pair<GetCredentialRequest, ResolvedOAuthClientId>? {
        val resolved = resolveClientId(context) ?: return null
        val option = GetSignInWithGoogleOption.Builder(serverClientId = resolved.clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()
        return request to resolved
    }

    /**
     * Constrói um `GetCredentialRequest` com `GetGoogleIdOption` (para login silencioso ou fallback)
     * usando o `client_id` carregado dinamicamente de `BuildConfig` / configuração runtime.
     */
    fun buildGoogleIdRequest(
        context: Context,
        filterByAuthorizedAccounts: Boolean,
        autoSelectEnabled: Boolean
    ): Pair<GetCredentialRequest, ResolvedOAuthClientId>? {
        val resolved = resolveClientId(context) ?: return null
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(filterByAuthorizedAccounts)
            .setServerClientId(resolved.clientId)
            .setAutoSelectEnabled(autoSelectEnabled)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()
        return request to resolved
    }

    /**
     * Leitura dinâmica segura de campo String em `BuildConfig` via reflexão,
     * prevenindo falhas em variantes/ambientes onde o campo possa variar.
     */
    private fun readBuildConfigField(fieldName: String): String? {
        return runCatching {
            val field = BuildConfig::class.java.getField(fieldName)
            (field.get(null) as? String)?.trim()
        }.getOrNull()
    }
}
