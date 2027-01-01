package com.example.core

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.CallLog
import android.provider.ContactsContract
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Ferramentas de dispositivo ligadas às permissões completas, para a IA do
 * Jarvis agir de verdade (SMS, ligação, localização, notificações, Tasker,
 * shell/root, bloqueio de tela). Toda função confere a permissão antes e
 * devolve texto claro em pt-BR — nunca finge que executou.
 */
object JarvisDeviceTools {

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun missing(permissionLabel: String): String =
        "Permissão não concedida: $permissionLabel. Conceda em Configurações > Central de Permissões."

    fun sendSms(context: Context, phoneNumber: String, message: String): String =
        PrivacyActionPolicy.gateSync(context, ActionKind.SEND_MESSAGE, "SMS direto para $phoneNumber: $message") {
            sendSmsDirect(context, phoneNumber, message)
        }

    private fun sendSmsDirect(context: Context, phoneNumber: String, message: String): String {
        if (!granted(context, Manifest.permission.SEND_SMS)) return missing("SMS")
        if (phoneNumber.isBlank() || message.isBlank()) return "Número ou mensagem vazios."
        return runCatching {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            val parts = smsManager.divideMessage(message)
            smsManager.sendMultipartTextMessage(phoneNumber, null, parts, null, null)
            "SMS enviado para $phoneNumber."
        }.getOrElse { "Falha ao enviar SMS: ${it.message}" }
    }

    fun readRecentSms(context: Context, limit: Int = 5): String {
        if (!granted(context, Manifest.permission.READ_SMS)) return missing("SMS (ler)")
        return runCatching {
            val cursor = context.contentResolver.query(
                Uri.parse("content://sms/inbox"),
                arrayOf("address", "body", "date"),
                null, null, "date DESC"
            ) ?: return "Caixa de SMS indisponível."
            val lines = mutableListOf<String>()
            cursor.use {
                while (it.moveToNext() && lines.size < limit) {
                    lines += "- ${it.getString(0)}: ${it.getString(1)}"
                }
            }
            if (lines.isEmpty()) "Nenhum SMS na caixa de entrada." else lines.joinToString("\n")
        }.getOrElse { "Falha ao ler SMS: ${it.message}" }
    }

    fun callPhone(context: Context, phoneNumber: String): String =
        PrivacyActionPolicy.gateSync(context, ActionKind.CALL, "Ligar para $phoneNumber") {
            callPhoneDirect(context, phoneNumber)
        }

    private fun callPhoneDirect(context: Context, phoneNumber: String): String {
        if (phoneNumber.isBlank()) return "Número vazio."
        val direct = granted(context, Manifest.permission.CALL_PHONE)
        val intent = Intent(
            if (direct) Intent.ACTION_CALL else Intent.ACTION_DIAL,
            Uri.parse("tel:$phoneNumber")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            if (direct) "Ligando para $phoneNumber." else "Discador aberto para $phoneNumber (sem permissão de ligação direta)."
        }.getOrElse { "Falha ao ligar: ${it.message}" }
    }

    fun readRecentCalls(context: Context, limit: Int = 5): String {
        if (!granted(context, Manifest.permission.READ_CALL_LOG)) return missing("Registro de chamadas")
        return runCatching {
            val cursor = context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DURATION),
                null, null, "${CallLog.Calls.DATE} DESC"
            ) ?: return "Registro de chamadas indisponível."
            val lines = mutableListOf<String>()
            cursor.use {
                while (it.moveToNext() && lines.size < limit) {
                    val type = when (it.getInt(1)) {
                        CallLog.Calls.INCOMING_TYPE -> "recebida"
                        CallLog.Calls.OUTGOING_TYPE -> "feita"
                        CallLog.Calls.MISSED_TYPE -> "perdida"
                        else -> "outra"
                    }
                    lines += "- ${it.getString(0)} ($type, ${it.getLong(2)}s)"
                }
            }
            if (lines.isEmpty()) "Nenhuma chamada registrada." else lines.joinToString("\n")
        }.getOrElse { "Falha ao ler chamadas: ${it.message}" }
    }

    fun findContactPhone(context: Context, nameQuery: String): String {
        if (!granted(context, Manifest.permission.READ_CONTACTS)) return missing("Contatos")
        return runCatching {
            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$nameQuery%"),
                null
            ) ?: return "Contatos indisponíveis."
            val lines = mutableListOf<String>()
            cursor.use {
                while (it.moveToNext() && lines.size < 5) {
                    lines += "- ${it.getString(0)}: ${it.getString(1)}"
                }
            }
            if (lines.isEmpty()) "Nenhum contato encontrado para \"$nameQuery\"." else lines.joinToString("\n")
        }.getOrElse { "Falha ao buscar contato: ${it.message}" }
    }

    fun lastKnownLocation(context: Context): String {
        if (!granted(context, Manifest.permission.ACCESS_FINE_LOCATION) &&
            !granted(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        ) return missing("Localização")
        return runCatching {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val location = manager.getProviders(true)
                .mapNotNull { provider ->
                    @Suppress("MissingPermission")
                    manager.getLastKnownLocation(provider)
                }
                .maxByOrNull { it.time }
                ?: return "Sem localização conhecida ainda (GPS/rede sem fix recente)."
            "Localização: ${location.latitude}, ${location.longitude} " +
                "(precisão ~${location.accuracy.toInt()} m, provedor ${location.provider})."
        }.getOrElse { "Falha ao ler localização: ${it.message}" }
    }

    fun wifiSummary(context: Context): String = runCatching {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        val info = wifi.connectionInfo
        if (!wifi.isWifiEnabled) return "Wi-Fi desligado."
        @Suppress("DEPRECATION")
        "Wi-Fi ligado. Rede atual: ${info?.ssid ?: "desconhecida"} (sinal ${info?.rssi ?: "?"} dBm)."
    }.getOrElse { "Falha ao ler Wi-Fi: ${it.message}" }

    fun recentNotifications(limit: Int = 10): String =
        JarvisNotificationStore.summarizeForPrompt(limit)

    /** Dispara uma tarefa do Tasker (exige Tasker + permissão liberada nele). */
    fun runTaskerTask(context: Context, taskName: String): String =
        PrivacyActionPolicy.gateSync(context, ActionKind.AUTOMATION, "Tarefa Tasker: $taskName") {
            runTaskerTaskDirect(context, taskName)
        }

    private fun runTaskerTaskDirect(context: Context, taskName: String): String {
        if (taskName.isBlank()) return "Nome da tarefa vazio."
        val intent = Intent("net.dinglisch.android.tasker.ACTION_TASK").apply {
            putExtra("version_number", "1.1")
            putExtra("task_name", taskName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.sendBroadcast(intent)
            "Tarefa do Tasker disparada: $taskName (se o Tasker estiver instalado e liberado)."
        }.getOrElse { "Falha ao disparar Tasker: ${it.message}" }
    }

    fun lockScreen(context: Context): String =
        PrivacyActionPolicy.gateSync(context, ActionKind.LOCK_SCREEN, "Bloquear a tela") {
            lockScreenDirect(context)
        }

    private fun lockScreenDirect(context: Context): String {
        val policy = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ComponentName(context, JarvisDeviceAdminReceiver::class.java)
        if (!policy.isAdminActive(admin)) {
            return "Administrador do aparelho não ativado. Ative em Configurações > Central de Permissões > Acesso especial."
        }
        return runCatching {
            policy.lockNow()
            "Tela bloqueada."
        }.getOrElse { "Falha ao bloquear tela: ${it.message}" }
    }

    fun hasRootAccess(): Boolean =
        listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/data/local/xbin/su")
            .any { File(it).exists() }

    /**
     * Executa comando shell. Sem root roda no sandbox do app; com
     * [asRoot]=true usa `su` (só funciona em aparelho com root).
     * Timeout curto e saída truncada — pensado para comandos de diagnóstico.
     */
    fun runShellCommandGated(context: Context, command: String, asRoot: Boolean = false): String =
        PrivacyActionPolicy.gateSync(
            context, ActionKind.SHELL,
            if (asRoot) "Shell root: $command" else "Shell: $command"
        ) { runShellCommand(command, asRoot) }

    fun runShellCommand(command: String, asRoot: Boolean = false, timeoutSec: Long = 15): String {
        if (command.isBlank()) return "Comando vazio."
        if (asRoot && !hasRootAccess()) return "Root não disponível neste aparelho (binário su não encontrado)."
        return runCatching {
            val process = if (asRoot) {
                ProcessBuilder("su", "-c", command)
            } else {
                ProcessBuilder("sh", "-c", command)
            }.redirectErrorStream(true).start()
            val finished = process.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return "Comando excedeu ${timeoutSec}s e foi interrompido."
            }
            val output = process.inputStream.bufferedReader().readText().trim()
            val shown = if (output.length > 4000) output.take(4000) + "\n…(truncado)" else output
            "exit=${process.exitValue()}\n$shown".trim()
        }.getOrElse { "Falha ao executar comando: ${it.message}" }
    }

    /** Resumo das ferramentas disponíveis conforme permissões atuais (para o prompt da IA). */
    fun toolsSummaryForPrompt(context: Context): String {
        val tools = mutableListOf<String>()
        if (granted(context, Manifest.permission.SEND_SMS)) tools += "enviar SMS"
        if (granted(context, Manifest.permission.READ_SMS)) tools += "ler SMS"
        if (granted(context, Manifest.permission.CALL_PHONE)) tools += "ligar direto"
        if (granted(context, Manifest.permission.READ_CALL_LOG)) tools += "registro de chamadas"
        if (granted(context, Manifest.permission.READ_CONTACTS)) tools += "buscar contatos"
        if (granted(context, Manifest.permission.ACCESS_FINE_LOCATION)) tools += "localização"
        if (JarvisNotificationStore.connected.value) tools += "ler notificações"
        if (hasRootAccess()) tools += "shell root (su)"
        tools += "shell do app"
        tools += "disparar tarefa do Tasker"
        return "Ferramentas de dispositivo disponíveis: ${tools.joinToString(", ")}."
    }
}
