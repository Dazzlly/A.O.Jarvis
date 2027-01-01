package com.example.cloud

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Interruptor manual do Firebase (missão Upd-Friday).
 *
 * O A.O.Jarvis funciona 100% sem Firebase: sem google-services.json o plugin
 * nem é aplicado no build, e em runtime nada do Firebase é inicializado se
 * este toggle estiver desligado — o app abre direto no modo local.
 *
 * Padrão: DESLIGADO (decisão do Lucas, 2026-12-31). O app abre 100% local
 * e o Firebase só entra se ele ativar manualmente em
 * Configurações > Firebase (opcional). A leitura é síncrona (SharedPreferences)
 * porque a decisão acontece antes da UI, na abertura do app.
 */
object FirebaseToggle {

    private const val PREFS_NAME = "firebase_toggle"
    private const val KEY_ENABLED = "firebase_enabled"

    private val _enabled = MutableStateFlow<Boolean?>(null)
    val enabled: StateFlow<Boolean?> = _enabled.asStateFlow()

    fun isEnabled(context: Context): Boolean {
        val value = prefs(context).getBoolean(KEY_ENABLED, false)
        if (_enabled.value == null) _enabled.value = value
        return value
    }

    fun setEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, value).apply()
        _enabled.value = value
        FirebaseRuntimeConfig.notifyAuthStateChanged()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
