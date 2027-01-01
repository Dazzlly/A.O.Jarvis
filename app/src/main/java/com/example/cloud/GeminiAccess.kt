package com.example.cloud

import android.content.Context
import com.example.core.SecureTokenStore

/**
 * Via de acesso ao Gemini (decisão do Lucas, ponto 10 — 2027-01-01).
 *
 * - Chave própria: o usuário cadastra a chave da API do Google no app e o
 *   Gemini funciona direto, com Firebase desligado ou ligado.
 * - Firebase com Google: via Firebase AI Logic, só com Firebase ligado.
 * Com Firebase ligado, o usuário opta entre as duas; a escolha persiste.
 * Isso é só sobre a chave do Google — APIs de terceiros não mudam.
 */
enum class GeminiAccessMode(val label: String) {
    OWN_API_KEY("Minha chave de API"),
    FIREBASE("Firebase com Google")
}

enum class GeminiRoute { OWN_API_KEY, FIREBASE, UNAVAILABLE }

object GeminiAccess {

    private const val PREFS_NAME = "gemini_access"
    private const val KEY_MODE = "gemini_access_mode"

    fun preferredMode(context: Context): GeminiAccessMode {
        val raw = prefs(context).getString(KEY_MODE, null)
        return runCatching { GeminiAccessMode.valueOf(raw.orEmpty()) }
            .getOrDefault(GeminiAccessMode.OWN_API_KEY)
    }

    fun setPreferredMode(context: Context, mode: GeminiAccessMode) {
        prefs(context).edit().putString(KEY_MODE, mode.name).apply()
    }

    fun hasOwnApiKey(context: Context): Boolean =
        SecureTokenStore(context).hasGeminiApiKey()

    fun ownApiKey(context: Context): String? =
        SecureTokenStore(context).getGeminiApiKey()

    /** Rota efetiva agora, sem fingir: sem chave e sem Firebase = indisponível. */
    fun resolveRoute(context: Context): GeminiRoute = resolveRoute(
        firebaseEnabled = FirebaseToggle.isEnabled(context),
        hasOwnApiKey = hasOwnApiKey(context),
        preferred = preferredMode(context)
    )

    /** Lógica pura (testável). */
    fun resolveRoute(
        firebaseEnabled: Boolean,
        hasOwnApiKey: Boolean,
        preferred: GeminiAccessMode
    ): GeminiRoute = when {
        !firebaseEnabled ->
            if (hasOwnApiKey) GeminiRoute.OWN_API_KEY else GeminiRoute.UNAVAILABLE
        preferred == GeminiAccessMode.FIREBASE -> GeminiRoute.FIREBASE
        hasOwnApiKey -> GeminiRoute.OWN_API_KEY
        else -> GeminiRoute.FIREBASE
    }

    fun unavailableMessage(): String =
        "Gemini indisponível: cadastre sua chave da API do Google em " +
            "Configurações > Chave Gemini, ou ligue o Firebase e escolha " +
            "\"Firebase com Google\"."

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
