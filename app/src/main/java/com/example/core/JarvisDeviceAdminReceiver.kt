package com.example.core

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Administrador do aparelho (opcional e revogável).
 * Uso previsto: bloquear a tela por comando de voz ("Jarvis, bloqueia a tela").
 */
class JarvisDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        Toast.makeText(
            context,
            "A.O.Jarvis: administrador do aparelho ativado (bloqueio de tela por comando).",
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Toast.makeText(
            context,
            "A.O.Jarvis: administrador do aparelho desativado.",
            Toast.LENGTH_LONG
        ).show()
    }
}
