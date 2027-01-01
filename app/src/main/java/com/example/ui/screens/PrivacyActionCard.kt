package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.ActionKind
import com.example.core.ConfirmationMode
import com.example.core.JarvisNotificationStore
import com.example.core.PrivacyActionPolicy
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * DECIDIDO 12: interruptores separados (wake word / notificações), pausa do
 * microfone, matriz de confirmação por tipo de ação, sugestão negociável de
 * liberação e histórico auditável — tudo na aba Privacidade e Segurança.
 */
@Composable
fun PrivacyActionCard(
    wakeWordEnabled: Boolean,
    wakeWordMonitoring: Boolean,
    onToggleWakeWord: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val revision by PrivacyActionPolicy.revision.collectAsState()
    val pending by PrivacyActionPolicy.pending.collectAsState()
    val audit by PrivacyActionPolicy.audit.collectAsState()
    val notifications by JarvisNotificationStore.items.collectAsState()
    val listenerConnected by JarvisNotificationStore.connected.collectAsState()

    LaunchedEffect(Unit) { PrivacyActionPolicy.loadAudit(context) }

    // `revision` força reler as preferências após cada mudança.
    @Suppress("UNUSED_EXPRESSION") revision
    val micPaused = PrivacyActionPolicy.isMicPaused(context)
    val notificationReading = PrivacyActionPolicy.notificationReadingEnabled(context)
    val allowedApps = PrivacyActionPolicy.allowedNotificationApps(context)
    val seenPackages = notifications.map { it.packageName }.distinct()

    Card(modifier = modifier.fillMaxWidth().testTag("privacy_action_card")) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Autonomia e confirmações",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            // Indicador visual do microfone
            Text(
                when {
                    micPaused -> "🎙 Microfone pausado por você"
                    wakeWordMonitoring -> "🎙 Microfone ativo — ouvindo a wake word (processamento local)"
                    wakeWordEnabled -> "🎙 Wake word ligada — microfone em standby"
                    else -> "🎙 Wake word desligada"
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("privacy_mic_indicator")
            )
            Text(
                "A escuta da wake word é processada no aparelho; áudio só sai daqui " +
                    "depois que ele acorda. Estado honesto: o detector atual é local " +
                    "(energia/cadência via AudioRecord + confirmação); escuta contínua " +
                    "dedicada em segundo plano depende do serviço de fundo estar ativo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Wake word", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Ouvir \"Hey Jarvis\" sem abrir o app",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = wakeWordEnabled,
                    onCheckedChange = onToggleWakeWord,
                    modifier = Modifier.testTag("privacy_toggle_wake_word")
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Leitura de notificações", fontWeight = FontWeight.SemiBold)
                    Text(
                        if (listenerConnected) "Acesso concedido e conectado"
                        else "Acesso especial ainda não concedido nas Configurações do Android",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = notificationReading,
                    onCheckedChange = { PrivacyActionPolicy.setNotificationReadingEnabled(context, it) },
                    modifier = Modifier.testTag("privacy_toggle_notifications")
                )
            }

            if (notificationReading && seenPackages.isNotEmpty()) {
                Text(
                    "Apps cujas notificações podem ser lidas — ligue/desligue cada um, ou tudo de uma vez:",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { PrivacyActionPolicy.allowAllNotificationApps(context) },
                        modifier = Modifier.testTag("privacy_notif_allow_all")
                    ) { Text("Ativar tudo") }
                    OutlinedButton(
                        onClick = { PrivacyActionPolicy.denyAllNotificationApps(context) },
                        modifier = Modifier.testTag("privacy_notif_deny_all")
                    ) { Text("Desativar tudo") }
                }
                seenPackages.forEach { pkg ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(pkg, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = allowedApps == null || pkg in allowedApps,
                            onCheckedChange = { checked ->
                                PrivacyActionPolicy.setNotificationAppAllowed(
                                    context, pkg, checked, seenPackages
                                )
                            },
                            modifier = Modifier.testTag("privacy_notif_app_$pkg")
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (micPaused) {
                    Button(
                        onClick = { PrivacyActionPolicy.resumeMic(context) },
                        modifier = Modifier.testTag("privacy_mic_resume")
                    ) { Text("Retomar microfone") }
                } else {
                    OutlinedButton(
                        onClick = { PrivacyActionPolicy.pauseMic(context, 60 * 60 * 1000L) },
                        modifier = Modifier.testTag("privacy_mic_pause_1h")
                    ) { Text("Silêncio por 1h") }
                }
            }

            pending?.let { action ->
                Card(modifier = Modifier.fillMaxWidth().testTag("privacy_pending_action")) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Confirmação pendente", fontWeight = FontWeight.Bold)
                        Text("${action.kind.label}: ${action.detail}")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { PrivacyActionPolicy.confirmPending(context) },
                                modifier = Modifier.testTag("privacy_pending_confirm")
                            ) { Text("Confirmar") }
                            OutlinedButton(
                                onClick = { PrivacyActionPolicy.cancelPending(context) },
                                modifier = Modifier.testTag("privacy_pending_cancel")
                            ) { Text("Cancelar") }
                        }
                    }
                }
            }

            Text(
                "Confirmação por tipo de ação",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            ActionKind.entries.forEach { kind ->
                val mode = PrivacyActionPolicy.modeFor(context, kind)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(kind.label, fontWeight = FontWeight.SemiBold)
                    Text(
                        kind.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ConfirmationMode.entries.forEach { option ->
                            FilterChip(
                                selected = mode == option,
                                onClick = { PrivacyActionPolicy.setMode(context, kind, option) },
                                label = { Text(option.label) },
                                modifier = Modifier.testTag("privacy_mode_${kind.name}_${option.name}")
                            )
                        }
                    }
                    if (PrivacyActionPolicy.shouldSuggestAllow(context, kind)) {
                        val count = PrivacyActionPolicy.confirmedCount(context, kind)
                        Text(
                            "Você já confirmou \"${kind.label}\" $count vezes e ele acertou. " +
                                "Quer liberar direto, sem perguntar?",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    PrivacyActionPolicy.setMode(context, kind, ConfirmationMode.ALLOW)
                                },
                                modifier = Modifier.testTag("privacy_suggest_allow_${kind.name}")
                            ) { Text("Liberar direto") }
                            TextButton(
                                onClick = { PrivacyActionPolicy.dismissSuggestion(context, kind) },
                                modifier = Modifier.testTag("privacy_suggest_dismiss_${kind.name}")
                            ) { Text("Continuar perguntando") }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Histórico auditável",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (audit.isNotEmpty()) {
                    TextButton(
                        onClick = { PrivacyActionPolicy.clearAudit(context) },
                        modifier = Modifier.testTag("privacy_audit_clear")
                    ) { Text("Limpar") }
                }
            }
            Text(
                "O que ele ouviu, como transcreveu e o que fez — confira se escreveu certo. " +
                    "Transcrições de voz também ficam na aba Telemetria.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (audit.isEmpty()) {
                Text(
                    "Nenhuma ação registrada ainda.",
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                val format = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR"))
                audit.take(30).forEach { entry ->
                    Column {
                        Text(
                            "${format.format(Date(entry.timestampMs))} · ${entry.kind}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(entry.detail, style = MaterialTheme.typography.bodySmall)
                        Text(
                            entry.result,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
