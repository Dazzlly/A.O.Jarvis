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
    APP_SETTINGS,
    HEALTH_CONNECT,
    OPEN_EXTERNAL_APP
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
    val isGranted: Boolean = false,
    /** Rótulo do botão quando há uma ação real; null = sem botão. */
    val actionLabel: String? = null,
    /**
     * Por que não dá para conceder neste aparelho e o que destravaria.
     * Quando preenchido, a tela mostra "Não concedível neste aparelho"
     * com esta explicação — sem botão que só gera erro.
     */
    val unavailableReason: String? = null,
    /** Pacote do app dono, para abrir e liberar lá dentro (WireGuard/Tasker). */
    val externalPackage: String? = null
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
            // Permissões android.permission.health.* NÃO entram no lote runtime:
            // quem concede é a tela do Health Connect (ação HEALTH_CONNECT).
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
            isGranted = anyGranted(context, Manifest.permission.READ_MEDIA_AUDIO),
            unavailableReason = "MANAGE_MEDIA/MEDIA_CONTENT_CONTROL são de sistema; " +
                "só destrava como app de sistema/privilegiado. O acesso normal a mídia já está em Fotos e vídeos."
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
        items += FullPermissionItem(
            id = "health", title = "Saúde, cond. físico e bem-estar",
            description = "Sensores corporais e Health Connect — a concessão é feita na tela do Health Connect",
            group = PermissionGroup.RUNTIME,
            specialAction = SpecialAccessAction.HEALTH_CONNECT,
            actionLabel = "Abrir Health Connect",
            isGranted = isGranted(context, Manifest.permission.BODY_SENSORS) ||
                (Build.VERSION.SDK_INT >= 34 && anyGranted(
                    context,
                    "android.permission.health.READ_HEART_RATE",
                    "android.permission.health.READ_STEPS",
                    "android.permission.health.READ_SLEEP"
                ))
        )
        runtime("sms", "SMS", "Enviar e ler SMS por comando",
            listOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS),
            allGranted(context, Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS))
        runtime("phone", "Telefone", "Ligar, atender e estado da chamada",
            listOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS),
            isGranted(context, Manifest.permission.CALL_PHONE))

        // ---------- 3. Outras permissões ----------
        fun other(
            id: String, title: String, description: String, granted: Boolean = false,
            unavailableReason: String? = null, externalPackage: String? = null,
            actionLabel: String? = null, specialAction: SpecialAccessAction = SpecialAccessAction.NONE
        ) {
            items += FullPermissionItem(
                id = id, title = title, description = description,
                group = PermissionGroup.OTHER, privilegedOnly = true, isGranted = granted,
                unavailableReason = if (granted) null else unavailableReason,
                externalPackage = externalPackage, actionLabel = actionLabel,
                specialAction = specialAction
            )
        }
        other("browser_history", "Histórico de navegação no app",
            "Declarada; navegadores modernos não concedem a apps comuns",
            unavailableReason = "Navegadores atuais não expõem histórico a outros apps. " +
                "Só destravaria com navegador que conceda essa permissão ou acesso de sistema.")
        other("files_media_other", "Arquivos e mídia",
            "Coberto por Acesso a todos os arquivos + Fotos e vídeos",
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager(),
            actionLabel = "Conceder", specialAction = SpecialAccessAction.ALL_FILES_ACCESS)
        other("wireguard", "Controlar túneis do WireGuard",
            "A liberação é feita dentro do WireGuard (configurações do app)",
            isGranted(context, "com.wireguard.android.permission.CONTROL_TUNNELS"),
            externalPackage = "com.wireguard.android", actionLabel = "Abrir WireGuard",
            specialAction = SpecialAccessAction.OPEN_EXTERNAL_APP)
        other("shell", "Execute shell commands",
            "Declarado e ativo sem concessão: sem root roda no sandbox do app; com root, via su",
            granted = true)
        other("superuser", "Full (superuser) access",
            "Declarada; só é concedida em aparelho com root/ROM customizada",
            JarvisDeviceTools.hasRootAccess(),
            unavailableReason = "Este aparelho não tem root (su não encontrado). " +
                "Destrava com root/ROM customizada; sem isso, o shell limitado já funciona.")
        other("car_info", "Informações do carro",
            "Declarada; só em Android Automotive/carros compatíveis",
            unavailableReason = "Este aparelho não é Android Automotive. " +
                "Destrava num carro/head unit com Android Automotive.")
        other("tasker", "Acionar e pedir tarefas ao Tasker",
            "A liberação é feita dentro do Tasker (acesso externo)",
            isGranted(context, "net.dinglisch.android.tasker.PERMISSION_RUN_TASKS"),
            externalPackage = "net.dinglisch.android.taskerm", actionLabel = "Abrir Tasker",
            specialAction = SpecialAccessAction.OPEN_EXTERNAL_APP)
        other("privileged", "Privileged / superuser (sistema)",
            "Declarada; reservada a apps de sistema — documentada, sem travar instalação",
            unavailableReason = "Reservada a apps de sistema/assinados pela plataforma. " +
                "Destrava só instalando como app de sistema (root/ROM).")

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
            SpecialAccessAction.HEALTH_CONNECT -> healthConnectIntent(context)
            // OPEN_EXTERNAL_APP é resolvido na tela com o pacote do item.
            SpecialAccessAction.OPEN_EXTERNAL_APP -> null
            SpecialAccessAction.NONE -> null
        }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /**
     * Tela do Health Connect onde as permissões de saúde são concedidas.
     * Android 14+: ação oficial; antes, o app Health Connect; se nenhum
     * existir, volta null e a tela explica que não está disponível.
     */
    fun healthConnectIntent(context: Context): Intent? {
        val candidates = listOf(
            Intent("android.health.connect.action.HEALTH_CONNECT_SETTINGS"),
            Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS")
                .putExtra("android.intent.extra.PACKAGE_NAME", context.packageName),
            context.packageManager.getLaunchIntentForPackage("com.google.android.apps.healthdata")
        )
        return candidates.firstOrNull { intent ->
            intent != null && intent.resolveActivity(context.packageManager) != null
        }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Intent para abrir o app dono da permissão (WireGuard/Tasker). */
    fun externalAppIntent(context: Context, packageName: String): Intent? =
        context.packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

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
