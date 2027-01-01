package com.example.core

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Catálogo completo de permissões do A.O.Jarvis (missão Upd-Friday, 2026-12-31).
 *
 * Reproduz as três listas das telas do Android que o Lucas pediu:
 *  1. Acesso especial (telas próprias do sistema, sem diálogo runtime);
 *  2. Gestão de permissões (runtime, pedidas em lote);
 *  3. Outras permissões (assinatura/privilegiadas e de apps terceiros —
 *     declaradas e documentadas; um app comum só recebe as que o sistema
 *     ou o app dono conceder, sem travar a instalação).
 *
 * Decisão do Lucas em 2026-12-31: READ_MEDIA_IMAGES/READ_MEDIA_VIDEO entram
 * como permissão opcional solicitável ("todos os acessos possíveis"),
 * substituindo a proibição antiga do arquivo de regras. O Photo Picker/SAF
 * continua sendo o caminho padrão de seleção de arquivos.
 */
enum class PermissionGroup(val label: String) {
    SPECIAL_ACCESS("Acesso especial"),
    RUNTIME("Gestão de permissões"),
    OTHER("Outras permissões")
}

enum class SpecialAccessAction {
    NONE,
    ALL_FILES_ACCESS,
    OVERLAY,
    DO_NOT_DISTURB,
    WRITE_SETTINGS,
    NOTIFICATION_LISTENER,
    INSTALL_UNKNOWN_APPS,
    EXACT_ALARM,
    USAGE_STATS,
    BATTERY_OPTIMIZATION,
    DEVICE_ADMIN,
    APP_SETTINGS
}

data class FullPermissionItem(
    val id: String,
    val title: String,
    val description: String,
    val group: PermissionGroup,
    val runtimePermissions: List<String> = emptyList(),
    val specialAction: SpecialAccessAction = SpecialAccessAction.NONE,
    /** true quando um app comum normalmente NÃO recebe (assinatura/root/dono). */
    val privilegedOnly: Boolean = false,
    val isGranted: Boolean = false
)

object FullPermissionsCatalog {

    /** Todas as permissões runtime que o app pode pedir em lote. */
    fun allRuntimePermissions(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.GET_ACCOUNTS,
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.WRITE_CALENDAR,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.WRITE_CALL_LOG,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_PHONE_NUMBERS,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_SMS,
            Manifest.permission.RECEIVE_MMS,
            Manifest.permission.RECEIVE_WAP_PUSH,
            Manifest.permission.BODY_SENSORS,
            Manifest.permission.ACTIVITY_RECOGNITION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list += Manifest.permission.POST_NOTIFICATIONS
            list += Manifest.permission.READ_MEDIA_IMAGES
            list += Manifest.permission.READ_MEDIA_VIDEO
            list += Manifest.permission.READ_MEDIA_AUDIO
            list += Manifest.permission.NEARBY_WIFI_DEVICES
            list += Manifest.permission.BODY_SENSORS_BACKGROUND
        } else {
            @Suppress("DEPRECATION")
            list += Manifest.permission.READ_EXTERNAL_STORAGE
            @Suppress("DEPRECATION")
            list += Manifest.permission.WRITE_EXTERNAL_STORAGE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            list += Manifest.permission.BLUETOOTH_CONNECT
            list += Manifest.permission.BLUETOOTH_SCAN
            list += Manifest.permission.BLUETOOTH_ADVERTISE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            list += Manifest.permission.ACCESS_BACKGROUND_LOCATION
            list += Manifest.permission.ACCESS_MEDIA_LOCATION
        }
        if (Build.VERSION.SDK_INT >= 34) {
            list += Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            list += "android.permission.health.READ_HEART_RATE"
            list += "android.permission.health.READ_STEPS"
            list += "android.permission.health.READ_SLEEP"
        }
        return list.distinct().toTypedArray()
    }

    fun missingRuntimePermissions(context: Context): Array<String> =
        allRuntimePermissions().filter { !isGranted(context, it) }.toTypedArray()

    fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun anyGranted(context: Context, vararg permissions: String): Boolean =
        permissions.any { isGranted(context, it) }

    private fun allGranted(context: Context, vararg permissions: String): Boolean =
        permissions.all { isGranted(context, it) }

    fun snapshot(context: Context): List<FullPermissionItem> {
        val items = mutableListOf<FullPermissionItem>()

        // ---------- 1. Acesso especial ----------
        items += FullPermissionItem(
            id = "all_files", title = "Acesso a todos os arquivos",
            description = "Ler/organizar arquivos fora da pasta do app (MANAGE_EXTERNAL_STORAGE)",
            group = PermissionGroup.SPECIAL_ACCESS,
            specialAction = SpecialAccessAction.ALL_FILES_ACCESS,
            isGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()
        )
        items += FullPermissionItem(
            id = "overlay", title = "Aparecer sobre outros",
            description = "HUD flutuante e assistente sobre qualquer app",
            group = PermissionGroup.SPECIAL_ACCESS,
            specialAction = SpecialAccessAction.OVERLAY,
            isGranted = Settings.canDrawOverlays(context)
        )
        items += FullPermissionItem(
            id = "dnd", title = "Permissão Não perturbar",
            description = "Ligar/desligar o modo Não Perturbar por comando",
            group = PermissionGroup.SPECIAL_ACCESS,
            specialAction = SpecialAccessAction.DO_NOT_DISTURB,
            isGranted = (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .isNotificationPolicyAccessGranted
        )
        items += FullPermissionItem(
            id = "write_settings", title = "Alterar configurações do sistema",
            description = "Brilho, rotação e outras configurações do aparelho",
            group = PermissionGroup.SPECIAL_ACCESS,
            specialAction = SpecialAccessAction.WRITE_SETTINGS,
            isGranted = Settings.System.canWrite(context)
        )
        items += FullPermissionItem(
            id = "notification_listener", title = "Acessar notificações",
            description = "Ler notificações recebidas para resumir e agir",
            group = PermissionGroup.SPECIAL_ACCESS,
            specialAction = SpecialAccessAction.NOTIFICATION_LISTENER,
            isGranted = NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName)
        )
        items += FullPermissionItem(
            id = "pip", title = "Picture-in-picture",
            description = "Janela flutuante de vídeo/assistente (declarada no Manifest)",
            group = PermissionGroup.SPECIAL_ACCESS,
            isGranted = true
        )
        items += FullPermissionItem(
            id = "install_unknown", title = "Instalar apps desconhecidos",
            description = "Instalar APKs de atualização (F-Droid/release própria)",
            group = PermissionGroup.SPECIAL_ACCESS,
            specialAction = SpecialAccessAction.INSTALL_UNKNOWN_APPS,
            isGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                context.packageManager.canRequestPackageInstalls()
        )
        items += FullPermissionItem(
            id = "exact_alarm", title = "Alarmes e lembretes",
            description = "Alarmes exatos e lembretes no horário certo",
            group = PermissionGroup.SPECIAL_ACCESS,
            specialAction = SpecialAccessAction.EXACT_ALARM,
            isGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
        )
        items += FullPermissionItem(
            id = "usage_stats", title = "Acessar dados de uso",
            description = "Tempo de uso de apps e app em primeiro plano",
            group = PermissionGroup.SPECIAL_ACCESS,
            specialAction = SpecialAccessAction.USAGE_STATS,
            isGranted = hasUsageStatsAccess(context)
        )
        items += FullPermissionItem(
            id = "battery", title = "Ignorar otimização de bateria",
            description = "Wake word e serviço em segundo plano sem serem mortos",
            group = PermissionGroup.SPECIAL_ACCESS,
            specialAction = SpecialAccessAction.BATTERY_OPTIMIZATION,
            isGranted = (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .isIgnoringBatteryOptimizations(context.packageName)
        )
        items += FullPermissionItem(
            id = "device_admin", title = "Apps do administrador do aparelho",
            description = "Bloquear a tela por comando (opcional, revogável)",
            group = PermissionGroup.SPECIAL_ACCESS,
            specialAction = SpecialAccessAction.DEVICE_ADMIN,
            isGranted = (context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager)
                .isAdminActive(ComponentName(context, JarvisDeviceAdminReceiver::class.java))
        )
        items += FullPermissionItem(
            id = "media_management", title = "Gerenciar mídia / saída de mídia",
            description = "Gerenciar arquivos de mídia e rota de áudio (declaradas; parte é privilegiada)",
            group = PermissionGroup.SPECIAL_ACCESS, privilegedOnly = true,
            isGranted = anyGranted(context, Manifest.permission.READ_MEDIA_AUDIO)
        )
        items += FullPermissionItem(
            id = "wifi_control", title = "Controle de Wi-Fi",
            description = "Estado e redes Wi-Fi próximas (NEARBY_WIFI_DEVICES no Android 13+)",
            group = PermissionGroup.SPECIAL_ACCESS,
            runtimePermissions = listOf(Manifest.permission.NEARBY_WIFI_DEVICES),
            isGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                isGranted(context, Manifest.permission.NEARBY_WIFI_DEVICES)
        )
        items += FullPermissionItem(
            id = "wake_screen", title = "Ativar tela / Alertas em tela cheia",
            description = "Acordar a tela e alertas urgentes em tela cheia (WAKE_LOCK, USE_FULL_SCREEN_INTENT)",
            group = PermissionGroup.SPECIAL_ACCESS, isGranted = true
        )
        items += FullPermissionItem(
            id = "nfc", title = "Iniciar via NFC",
            description = "Reagir a tags NFC (declarada no Manifest)",
            group = PermissionGroup.SPECIAL_ACCESS, isGranted = true
        )

        // ---------- 2. Gestão de permissões (runtime) ----------
        fun runtime(
            id: String, title: String, description: String,
            permissions: List<String>, granted: Boolean
        ) {
            items += FullPermissionItem(
                id = id, title = title, description = description,
                group = PermissionGroup.RUNTIME,
                runtimePermissions = permissions, isGranted = granted
            )
        }
        runtime("calendar", "Agenda", "Ler e criar compromissos",
            listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR),
            allGranted(context, Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
        runtime("activity", "Atividade física", "Passos e reconhecimento de atividade",
            listOf(Manifest.permission.ACTIVITY_RECOGNITION, Manifest.permission.BODY_SENSORS),
            anyGranted(context, Manifest.permission.ACTIVITY_RECOGNITION, Manifest.permission.BODY_SENSORS))
        runtime("camera", "Câmera", "Foto e visão sob demanda",
            listOf(Manifest.permission.CAMERA), isGranted(context, Manifest.permission.CAMERA))
        runtime("contacts", "Contatos e contas", "Encontrar pessoas para ligar/mandar mensagem",
            listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS, Manifest.permission.GET_ACCOUNTS),
            isGranted(context, Manifest.permission.READ_CONTACTS))
        runtime("nearby", "Dispositivos por perto", "Bluetooth (fones, relógio, casa inteligente)",
            listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN),
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                isGranted(context, Manifest.permission.BLUETOOTH_CONNECT))
        runtime("media", "Fotos e vídeos", "Acesso opcional à galeria (Photo Picker continua padrão)",
            listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO),
            anyGranted(context, Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO))
        runtime("location", "Localização", "Contexto local, rotas e lugares",
            listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION),
            anyGranted(context, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        runtime("microphone", "Microfone", "Voz, wake word e Live",
            listOf(Manifest.permission.RECORD_AUDIO), isGranted(context, Manifest.permission.RECORD_AUDIO))
        runtime("audio", "Música e áudio", "Arquivos de áudio do aparelho",
            listOf(Manifest.permission.READ_MEDIA_AUDIO),
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                isGranted(context, Manifest.permission.READ_MEDIA_AUDIO))
        runtime("notifications", "Notificações", "Alertas e serviço em segundo plano",
            listOf(Manifest.permission.POST_NOTIFICATIONS),
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                isGranted(context, Manifest.permission.POST_NOTIFICATIONS))
        runtime("call_log", "Registro de chamadas", "Histórico de ligações",
            listOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG),
            isGranted(context, Manifest.permission.READ_CALL_LOG))
        runtime("health", "Saúde, cond. físico e bem-estar", "Sensores corporais e Health Connect",
            listOf(Manifest.permission.BODY_SENSORS),
            isGranted(context, Manifest.permission.BODY_SENSORS))
        runtime("sms", "SMS", "Enviar e ler SMS por comando",
            listOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS),
            allGranted(context, Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS))
        runtime("phone", "Telefone", "Ligar, atender e estado da chamada",
            listOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS),
            isGranted(context, Manifest.permission.CALL_PHONE))

        // ---------- 3. Outras permissões ----------
        fun other(id: String, title: String, description: String, granted: Boolean = false) {
            items += FullPermissionItem(
                id = id, title = title, description = description,
                group = PermissionGroup.OTHER, privilegedOnly = true, isGranted = granted
            )
        }
        other("browser_history", "Histórico de navegação no app",
            "Declarada; navegadores modernos não concedem a apps comuns")
        other("files_media_other", "Arquivos e mídia",
            "Coberto por Acesso a todos os arquivos + Fotos e vídeos",
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager())
        other("wireguard", "Controlar túneis do WireGuard",
            "Declarada (com.wireguard.android.permission.CONTROL_TUNNELS); exige liberação no WireGuard")
        other("shell", "Execute shell commands",
            "Declarada; comandos rodam sem root, ou via su se o aparelho tiver root",
            JarvisDeviceTools.hasRootAccess())
        other("superuser", "Full (superuser) access",
            "Declarada; só é concedida em aparelho com root/ROM customizada",
            JarvisDeviceTools.hasRootAccess())
        other("car_info", "Informações do carro",
            "Declarada; só em Android Automotive/carros compatíveis")
        other("tasker", "Acionar e pedir tarefas ao Tasker",
            "Declaradas (net.dinglisch.android.tasker.PERMISSION_RUN_TASKS); exige Tasker instalado e liberado",
            isGranted(context, "net.dinglisch.android.tasker.PERMISSION_RUN_TASKS"))
        other("privileged", "Privileged / superuser (sistema)",
            "Declarada; reservada a apps de sistema — documentada, sem travar instalação")

        return items
    }

    private fun hasUsageStatsAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Intent da tela do sistema para conceder um acesso especial. */
    fun specialAccessIntent(context: Context, action: SpecialAccessAction): Intent? {
        val pkg = context.packageName
        val packageUri = Uri.parse("package:$pkg")
        return when (action) {
            SpecialAccessAction.ALL_FILES_ACCESS ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, packageUri)
                } else null
            SpecialAccessAction.OVERLAY ->
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
            SpecialAccessAction.DO_NOT_DISTURB ->
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            SpecialAccessAction.WRITE_SETTINGS ->
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, packageUri)
            SpecialAccessAction.NOTIFICATION_LISTENER ->
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            SpecialAccessAction.INSTALL_UNKNOWN_APPS ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
                } else null
            SpecialAccessAction.EXACT_ALARM ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri)
                } else null
            SpecialAccessAction.USAGE_STATS ->
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            SpecialAccessAction.BATTERY_OPTIMIZATION ->
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri)
            SpecialAccessAction.DEVICE_ADMIN ->
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(
                    DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                    ComponentName(context, JarvisDeviceAdminReceiver::class.java)
                ).putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Permite ao A.O.Jarvis bloquear a tela por comando de voz. Revogável a qualquer momento."
                )
            SpecialAccessAction.APP_SETTINGS ->
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
            SpecialAccessAction.NONE -> null
        }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun summaryForPrompt(context: Context): String {
        val items = snapshot(context)
        val granted = items.filter { it.isGranted }.map { it.title }
        val pending = items.filter { !it.isGranted && !it.privilegedOnly }.map { it.title }
        return buildString {
            append("Permissões concedidas (${granted.size}/${items.size}): ")
            append(if (granted.isEmpty()) "nenhuma" else granted.joinToString(", "))
            if (pending.isNotEmpty()) append(". Pendentes: ${pending.joinToString(", ")}")
        }
    }
}
