package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Webhook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.automation.AiAutomationConditions
import com.example.automation.AiAutomationRuntimeState
import com.example.automation.AiAutomationScheduleType
import com.example.automation.AppApiConnector
import com.example.automation.AppApiProvider
import com.example.automation.AutomationFlow
import com.example.automation.AutomationWebhook
import com.example.automation.FlowRunLog
import com.example.automation.RoutineStep
import com.example.automation.RoutineStepType
import com.example.automation.ScheduledAiAutomation
import com.example.automation.SmartHomeDevice
import com.example.automation.SmartHomePlatform
import com.example.automation.SmartHomeRoutine
import com.example.automation.WebhookHttpMethod
import com.example.automation.WhatsAppCloudConfig
import com.example.automation.WhatsAppInboxMessage
import com.example.data.AppThemeMode
import com.example.ui.theme.LocalAppThemeMode
import com.example.voice.LanServerState
import java.util.UUID

@Composable
fun AutomationsScreen(
    smartHomeDevices: List<SmartHomeDevice>,
    routines: List<SmartHomeRoutine>,
    aiAutomations: List<ScheduledAiAutomation>,
    aiRuntimeState: AiAutomationRuntimeState,
    webhooks: List<AutomationWebhook>,
    flows: List<AutomationFlow>,
    flowRunLogs: List<FlowRunLog>,
    isExecutingFlow: Boolean,
    whatsAppConfig: WhatsAppCloudConfig,
    whatsAppMessages: List<WhatsAppInboxMessage>,
    appApiConnectors: List<AppApiConnector>,
    lanServerState: LanServerState,
    lastActionBanner: String?,
    onDismissActionBanner: () -> Unit,
    // Smart Home & Routines
    onSaveSmartHomeDevice: (String?, String, String, SmartHomePlatform, String, String, String, String, String, String, String?) -> Unit,
    onControlSmartHomeDevice: (String, Boolean?) -> Unit,
    onDeleteSmartHomeDevice: (String) -> Unit,
    onSaveRoutine: (SmartHomeRoutine) -> Unit,
    onRunRoutine: (String) -> Unit,
    onDeleteRoutine: (String) -> Unit,
    // Scheduled AI & Continuity
    onSaveAiAutomation: (ScheduledAiAutomation) -> Unit,
    onStartAiAutomation: (String) -> Unit,
    onStopAiAutomation: (String) -> Unit,
    onStopAllAiAutomations: () -> Unit,
    onRunAiAutomationOnce: (String) -> Unit,
    onDeleteAiAutomation: (String) -> Unit,
    // Webhooks
    onSaveWebhook: (String?, String, String, WebhookHttpMethod, String, String, String, String?) -> Unit,
    onTriggerWebhook: (String, String) -> Unit,
    onDeleteWebhook: (String) -> Unit,
    // n8n Flows
    onSaveFlow: (AutomationFlow) -> Unit,
    onToggleFlowEnabled: (String) -> Unit,
    onRunFlow: (String, String) -> Unit,
    onDeleteFlow: (String) -> Unit,
    // Meta WhatsApp & Open App APIs
    onSaveWhatsAppConfig: (String, String, String, String, String?, Boolean, Boolean) -> Unit,
    onVerifyWhatsApp: () -> Unit,
    onSendWhatsAppMessage: (String, String) -> Unit,
    onSyncWhatsAppInbox: () -> Unit,
    onSummarizeWhatsAppInbox: () -> Unit,
    onClearWhatsAppMessages: () -> Unit,
    onSaveAppApiConnector: (String?, String, AppApiProvider, String, String, String, String, String?) -> Unit,
    onProbeAppApiConnector: (String) -> Unit,
    onDeleteAppApiConnector: (String) -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by rememberSaveable { mutableIntStateOf(0) }
    val activeTheme = LocalAppThemeMode.current
    val cardBorder = if (activeTheme == AppThemeMode.TRON) {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 820.dp)
            .testTag("automations_screen")
    ) {
        // Header with # Drawer Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("open_side_drawer_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tag,
                    contentDescription = stringResource(R.string.cd_open_navigation_drawer),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Automações",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Fluxos n8n, Casa Inteligente, IA Contínua, Webhooks e APIs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (aiRuntimeState.runningAutomationIds.isNotEmpty()) {
                FilledTonalButton(
                    onClick = onStopAllAiAutomations,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier.testTag("stop_all_ai_automations_button")
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Parar (${aiRuntimeState.runningAutomationIds.size})")
                }
            }
        }

        // Section Filter Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                Triple(0, "Fluxos n8n", Icons.Rounded.AccountTree),
                Triple(1, "Casa Inteligente", Icons.Rounded.Home),
                Triple(2, "IA Contínua", Icons.Rounded.AutoMode),
                Triple(3, "Webhooks", Icons.Rounded.Webhook),
                Triple(4, "APIs & WhatsApp", Icons.Rounded.Api)
            ).forEach { (index, label, icon) ->
                FilterChip(
                    selected = selectedSection == index,
                    onClick = { selectedSection = index },
                    leadingIcon = {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(label) },
                    modifier = Modifier.testTag("automations_tab_$index")
                )
            }
        }

        // Feedback Banner
        val bannerText = lastActionBanner ?: aiRuntimeState.activeStatusMessage.takeIf { it.isNotBlank() }
        if (!bannerText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (lastActionBanner != null) {
                        TextButton(onClick = onDismissActionBanner) {
                            Text("OK")
                        }
                    }
                }
            }
        }

        when (selectedSection) {
            0 -> AutomationFlowsPanel(
                flows = flows,
                flowRunLogs = flowRunLogs,
                isExecutingFlow = isExecutingFlow,
                smartHomeDevices = smartHomeDevices,
                webhooks = webhooks,
                onSaveFlow = onSaveFlow,
                onToggleFlowEnabled = onToggleFlowEnabled,
                onRunFlow = onRunFlow,
                onDeleteFlow = onDeleteFlow,
                modifier = Modifier.weight(1f)
            )

            1 -> SmartHomeAndRoutinesPanel(
                devices = smartHomeDevices,
                routines = routines,
                webhooks = webhooks,
                onSaveDevice = onSaveSmartHomeDevice,
                onControlDevice = onControlSmartHomeDevice,
                onDeleteDevice = onDeleteSmartHomeDevice,
                onSaveRoutine = onSaveRoutine,
                onRunRoutine = onRunRoutine,
                onDeleteRoutine = onDeleteRoutine,
                modifier = Modifier.weight(1f)
            )

            2 -> ScheduledAiContinuityPanel(
                automations = aiAutomations,
                runtimeState = aiRuntimeState,
                webhooks = webhooks,
                onSaveAutomation = onSaveAiAutomation,
                onStartAutomation = onStartAiAutomation,
                onStopAutomation = onStopAiAutomation,
                onRunOnce = onRunAiAutomationOnce,
                onDeleteAutomation = onDeleteAiAutomation,
                modifier = Modifier.weight(1f)
            )

            3 -> AutomationWebhooksPanel(
                webhooks = webhooks,
                lanServerState = lanServerState,
                onSaveWebhook = onSaveWebhook,
                onTriggerWebhook = onTriggerWebhook,
                onDeleteWebhook = onDeleteWebhook,
                modifier = Modifier.weight(1f)
            )

            4 -> AutomationIntegrationsPanel(
                whatsAppConfig = whatsAppConfig,
                whatsAppMessages = whatsAppMessages,
                appApiConnectors = appApiConnectors,
                lanServerState = lanServerState,
                onSaveWhatsAppConfig = onSaveWhatsAppConfig,
                onVerifyWhatsApp = onVerifyWhatsApp,
                onSendWhatsAppMessage = onSendWhatsAppMessage,
                onSyncWhatsAppInbox = onSyncWhatsAppInbox,
                onSummarizeWhatsAppInbox = onSummarizeWhatsAppInbox,
                onClearWhatsAppMessages = onClearWhatsAppMessages,
                onSaveAppApiConnector = onSaveAppApiConnector,
                onProbeAppApiConnector = onProbeAppApiConnector,
                onDeleteAppApiConnector = onDeleteAppApiConnector,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

// ===========================================================================
// Panel 1: Casa Inteligente & Rotinas
// ===========================================================================

@Composable
private fun SmartHomeAndRoutinesPanel(
    devices: List<SmartHomeDevice>,
    routines: List<SmartHomeRoutine>,
    webhooks: List<AutomationWebhook>,
    onSaveDevice: (String?, String, String, SmartHomePlatform, String, String, String, String, String, String, String?) -> Unit,
    onControlDevice: (String, Boolean?) -> Unit,
    onDeleteDevice: (String) -> Unit,
    onSaveRoutine: (SmartHomeRoutine) -> Unit,
    onRunRoutine: (String) -> Unit,
    onDeleteRoutine: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingDevice by remember { mutableStateOf<SmartHomeDevice?>(null) }
    var showDeviceDialog by remember { mutableStateOf(false) }
    var editingRoutine by remember { mutableStateOf<SmartHomeRoutine?>(null) }
    var showRoutineDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Smart Home Devices Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dispositivos de Casa Inteligente", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Home Assistant, Philips Hue, Tuya/IFTTT, ESPHome/HTTP ou apps de terceiros",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        editingDevice = null
                        showDeviceDialog = true
                    },
                    modifier = Modifier.testTag("add_smart_home_device_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Dispositivo")
                }
            }
        }

        if (devices.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Nenhum dispositivo conectado ainda", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Adicione sua Bridge Philips Hue, servidor Home Assistant, tomada Tasmota/ESPHome, Webhook Tuya/IFTTT ou atalho para Google Home/SmartThings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(devices.size, key = { devices[it].id }) { idx ->
                val device = devices[idx]
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (device.isOn) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smart_home_device_card_${device.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${device.name} · ${device.room}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${device.platform.displayName}${if (device.entityId.isNotBlank()) " · ${device.entityId}" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                editingDevice = device
                                showDeviceDialog = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Editar dispositivo", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteDevice(device.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Excluir dispositivo", modifier = Modifier.size(18.dp))
                            }
                        }

                        if (device.lastStatusMessage.isNotBlank()) {
                            Text(
                                text = device.lastStatusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (device.platform == SmartHomePlatform.APP_LAUNCH) {
                                Button(
                                    onClick = { onControlDevice(device.id, true) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Abrir App")
                                }
                            } else {
                                Button(
                                    onClick = { onControlDevice(device.id, true) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ligar")
                                }
                                OutlinedButton(
                                    onClick = { onControlDevice(device.id, false) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Desligar")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Routines Section
        item {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Rotinas & Cenas", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Combine casa inteligente, controles do Android, prompts de IA e webhooks em 1 toque",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        editingRoutine = null
                        showRoutineDialog = true
                    },
                    modifier = Modifier.testTag("add_routine_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Rotina")
                }
            }
        }

        items(routines.size, key = { routines[it].id }) { idx ->
            val routine = routines[idx]
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("routine_card_${routine.id}")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(routine.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            if (routine.description.isNotBlank()) {
                                Text(
                                    routine.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = {
                            editingRoutine = routine
                            showRoutineDialog = true
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Editar rotina", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onDeleteRoutine(routine.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Excluir rotina", modifier = Modifier.size(18.dp))
                        }
                    }

                    routine.steps.forEachIndexed { sIdx, step ->
                        Text(
                            text = "${sIdx + 1}. [${step.type.label}] ${step.label} ${if (step.parameter.isNotBlank()) "· ${step.parameter}" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (routine.lastRunSummary.isNotBlank()) {
                        Text(
                            text = "Última execução: ${routine.lastRunSummary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = { onRunRoutine(routine.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("run_routine_${routine.id}")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Executar Rotina (${routine.steps.size} etapas)")
                    }
                }
            }
        }
    }

    if (showDeviceDialog) {
        SmartHomeDeviceDialog(
            initial = editingDevice,
            onDismiss = { showDeviceDialog = false },
            onSave = { name, room, platform, url, entity, onP, offP, pkg, authHeader, token ->
                onSaveDevice(editingDevice?.id, name, room, platform, url, entity, onP, offP, pkg, authHeader, token)
                showDeviceDialog = false
            }
        )
    }

    if (showRoutineDialog) {
        RoutineEditorDialog(
            initial = editingRoutine,
            devices = devices,
            webhooks = webhooks,
            onDismiss = { showRoutineDialog = false },
            onSave = { routine ->
                onSaveRoutine(routine)
                showRoutineDialog = false
            }
        )
    }
}

@Composable
private fun SmartHomeDeviceDialog(
    initial: SmartHomeDevice?,
    onDismiss: () -> Unit,
    onSave: (String, String, SmartHomePlatform, String, String, String, String, String, String, String?) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var room by remember { mutableStateOf(initial?.room ?: "Sala") }
    var platform by remember { mutableStateOf(initial?.platform ?: SmartHomePlatform.HOME_ASSISTANT) }
    var endpointUrl by remember { mutableStateOf(initial?.endpointUrl.orEmpty()) }
    var entityId by remember { mutableStateOf(initial?.entityId.orEmpty()) }
    var onPayload by remember { mutableStateOf(initial?.onPayload.orEmpty()) }
    var offPayload by remember { mutableStateOf(initial?.offPayload.orEmpty()) }
    var appPkg by remember { mutableStateOf(initial?.appPackageName.orEmpty()) }
    var authHeader by remember { mutableStateOf(initial?.authHeaderName ?: "Authorization") }
    var authToken by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Novo Dispositivo Inteligente" else "Editar Dispositivo") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmartHomePlatform.entries.forEach { p ->
                        FilterChip(
                            selected = platform == p,
                            onClick = { platform = p },
                            label = { Text(p.displayName) }
                        )
                    }
                }
                Text(
                    platform.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome (ex: Luz da Sala)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text("Cômodo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (platform == SmartHomePlatform.APP_LAUNCH) {
                    OutlinedTextField(
                        value = appPkg,
                        onValueChange = { appPkg = it },
                        label = { Text("Pacote Android (ex: com.google.android.apps.chromecast.app)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = endpointUrl,
                        onValueChange = { endpointUrl = it },
                        label = { Text("URL / Endpoint") },
                        placeholder = { Text(platform.defaultUrlHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = entityId,
                        onValueChange = { entityId = it },
                        label = { Text("Entity ID / Alvo") },
                        placeholder = { Text(platform.defaultEntityHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = authToken,
                        onValueChange = { authToken = it },
                        label = {
                            Text(
                                if (initial?.hasAuthToken == true) "Token (salvo: ${initial.maskedToken} · deixe vazio p/ manter)"
                                else "Token Bearer / Chave API (opcional)"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = onPayload,
                        onValueChange = { onPayload = it },
                        label = { Text("Payload JSON Ligar (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = offPayload,
                        onValueChange = { offPayload = it },
                        label = { Text("Payload JSON Desligar (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        name, room, platform, endpointUrl, entityId, onPayload, offPayload,
                        appPkg, authHeader, authToken.ifBlank { null }
                    )
                }
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun RoutineEditorDialog(
    initial: SmartHomeRoutine?,
    devices: List<SmartHomeDevice>,
    webhooks: List<AutomationWebhook>,
    onDismiss: () -> Unit,
    onSave: (SmartHomeRoutine) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var steps by remember { mutableStateOf(initial?.steps.orEmpty()) }
    var newStepType by remember { mutableStateOf(RoutineStepType.DEVICE_CONTROL) }
    var newStepLabel by remember { mutableStateOf("") }
    var newStepTarget by remember { mutableStateOf("") }
    var newStepParam by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nova Rotina" else "Editar Rotina") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome da Rotina") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descrição") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Etapas (${steps.size}):", style = MaterialTheme.typography.labelLarge)
                steps.forEachIndexed { idx, step ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${idx + 1}. ${step.type.label}: ${step.label}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { steps = steps.filterIndexed { i, _ -> i != idx } },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remover etapa", modifier = Modifier.size(15.dp))
                        }
                    }
                }

                Text("Adicionar etapa:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RoutineStepType.entries.forEach { t ->
                        FilterChip(
                            selected = newStepType == t,
                            onClick = { newStepType = t },
                            label = { Text(t.label) }
                        )
                    }
                }

                if (newStepType in setOf(RoutineStepType.SMART_HOME_ON, RoutineStepType.SMART_HOME_OFF, RoutineStepType.SMART_HOME_TOGGLE) && devices.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        devices.forEach { d ->
                            AssistChip(
                                onClick = {
                                    newStepTarget = d.id
                                    newStepLabel = d.name
                                },
                                label = { Text(d.name) }
                            )
                        }
                    }
                } else if (newStepType == RoutineStepType.WEBHOOK_CALL && webhooks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        webhooks.forEach { w ->
                            AssistChip(
                                onClick = {
                                    newStepTarget = w.id
                                    newStepLabel = w.name
                                },
                                label = { Text(w.name) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = newStepLabel,
                    onValueChange = { newStepLabel = it },
                    label = { Text("Rótulo da etapa") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newStepParam,
                    onValueChange = { newStepParam = it },
                    label = {
                        Text(
                            when (newStepType) {
                                RoutineStepType.DEVICE_CONTROL -> "Comando (ex: brightness=25, wifi=on, dnd=on, torch=off)"
                                RoutineStepType.AI_PROMPT -> "Prompt para o Jarvis"
                                RoutineStepType.WAIT_SECONDS -> "Segundos (ex: 3)"
                                RoutineStepType.LAUNCH_APP -> "Pacote Android"
                                else -> "Parâmetro / Mensagem (opcional)"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        steps = steps + RoutineStep(
                            id = "st_${UUID.randomUUID().toString().take(6)}",
                            type = newStepType,
                            label = newStepLabel.ifBlank { newStepType.label },
                            targetId = newStepTarget,
                            parameter = newStepParam
                        )
                        newStepLabel = ""
                        newStepParam = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Adicionar etapa à rotina")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        (initial ?: SmartHomeRoutine(id = "", name = "")).copy(
                            name = name.ifBlank { "Nova Rotina" },
                            description = description,
                            steps = steps
                        )
                    )
                }
            ) {
                Text("Salvar Rotina")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

// ===========================================================================
// Panel 2: Automações de IA Agendadas & Modo Continuidade Automática
// ===========================================================================

@Composable
private fun ScheduledAiContinuityPanel(
    automations: List<ScheduledAiAutomation>,
    runtimeState: AiAutomationRuntimeState,
    webhooks: List<AutomationWebhook>,
    onSaveAutomation: (ScheduledAiAutomation) -> Unit,
    onStartAutomation: (String) -> Unit,
    onStopAutomation: (String) -> Unit,
    onRunOnce: (String) -> Unit,
    onDeleteAutomation: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var editing by remember { mutableStateOf<ScheduledAiAutomation?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("IA Agendada & Continuidade Automática", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Execute prompts em ciclos contínuos com condições de parada (palavra-chave, bateria, Wi-Fi, limite de ciclos)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        editing = null
                        showDialog = true
                    },
                    modifier = Modifier.testTag("add_ai_automation_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Nova IA")
                }
            }
        }

        items(automations.size, key = { automations[it].id }) { idx ->
            val item = automations[idx]
            val isRunning = item.id in runtimeState.runningAutomationIds
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_automation_card_${item.id}")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (item.autoContinuity) Icons.Rounded.AutoMode else Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            val scheduleLabel = if (item.scheduleType == AiAutomationScheduleType.INTERVAL_MINUTES) {
                                "A cada ${item.intervalMinutes} min"
                            } else {
                                "Diariamente às %02d:%02d".format(item.dailyHour, item.dailyMinute)
                            }
                            Text(
                                text = "$scheduleLabel · ${if (item.autoContinuity) "Continuidade ON" else "Execução única"} · Ciclos: ${item.cycleCount}/${item.conditions.maxCycles}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = {
                            editing = item
                            showDialog = true
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Editar automação IA", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = {
                            onStopAutomation(item.id)
                            onDeleteAutomation(item.id)
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Excluir automação IA", modifier = Modifier.size(18.dp))
                        }
                    }

                    Text(
                        text = item.prompt,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Guard condition chips
                    val guards = buildList {
                        if (item.conditions.stopIfResponseContains.isNotBlank()) {
                            add("Parar se conter: \"${item.conditions.stopIfResponseContains}\"")
                        }
                        if (item.conditions.stopIfBatteryBelowPercent > 0) {
                            add("Bateria >= ${item.conditions.stopIfBatteryBelowPercent}%")
                        }
                        if (item.conditions.onlyOnWifi) add("Somente Wi-Fi")
                        if (item.conditions.onlyWhenCharging) add("Somente carregando")
                        if (item.speakResponse) add("Ler em voz alta")
                    }
                    if (guards.isNotEmpty()) {
                        Text(
                            text = "Condições: ${guards.joinToString(" · ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }

                    if (item.lastStopReason.isNotBlank()) {
                        Text(
                            text = "Status: ${item.lastStopReason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (item.lastOutputPreview.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = item.lastOutputPreview,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp),
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isRunning) {
                            Button(
                                onClick = { onStopAutomation(item.id) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stop_ai_automation_${item.id}")
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Parar Loop")
                            }
                        } else {
                            Button(
                                onClick = { onStartAutomation(item.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("start_ai_automation_${item.id}")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (item.autoContinuity) "Iniciar Contínuo" else "Agendar")
                            }
                        }
                        OutlinedButton(
                            onClick = { onRunOnce(item.id) },
                            modifier = Modifier.weight(0.85f)
                        ) {
                            Text("Rodar 1x")
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        AiAutomationEditorDialog(
            initial = editing,
            webhooks = webhooks,
            onDismiss = { showDialog = false },
            onSave = { saved ->
                onSaveAutomation(saved)
                showDialog = false
            }
        )
    }
}

@Composable
private fun AiAutomationEditorDialog(
    initial: ScheduledAiAutomation?,
    webhooks: List<AutomationWebhook>,
    onDismiss: () -> Unit,
    onSave: (ScheduledAiAutomation) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var prompt by remember { mutableStateOf(initial?.prompt.orEmpty()) }
    var scheduleType by remember { mutableStateOf(initial?.scheduleType ?: AiAutomationScheduleType.INTERVAL_MINUTES) }
    var intervalMin by remember { mutableStateOf((initial?.intervalMinutes ?: 15).toString()) }
    var dailyHour by remember { mutableStateOf((initial?.dailyHour ?: 8).toString()) }
    var dailyMin by remember { mutableStateOf((initial?.dailyMinute ?: 0).toString()) }
    var autoContinuity by remember { mutableStateOf(initial?.autoContinuity ?: true) }
    var speakResponse by remember { mutableStateOf(initial?.speakResponse ?: false) }
    var stopKeyword by remember { mutableStateOf(initial?.conditions?.stopIfResponseContains ?: "CONCLUIDO") }
    var minBattery by remember { mutableStateOf((initial?.conditions?.stopIfBatteryBelowPercent ?: 15).toString()) }
    var maxCycles by remember { mutableStateOf((initial?.conditions?.maxCycles ?: 10).toString()) }
    var onlyWifi by remember { mutableStateOf(initial?.conditions?.onlyOnWifi ?: false) }
    var onlyCharging by remember { mutableStateOf(initial?.conditions?.onlyWhenCharging ?: false) }
    var notifyWebhookId by remember { mutableStateOf(initial?.notifyWebhookId.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nova Automação de IA" else "Editar Automação de IA") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Comando / Prompt para o Jarvis") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiAutomationScheduleType.entries.forEach { st ->
                        FilterChip(
                            selected = scheduleType == st,
                            onClick = { scheduleType = st },
                            label = { Text(st.label) }
                        )
                    }
                }
                if (scheduleType == AiAutomationScheduleType.INTERVAL_MINUTES) {
                    OutlinedTextField(
                        value = intervalMin,
                        onValueChange = { intervalMin = it.filter { c -> c.isDigit() } },
                        label = { Text("Intervalo entre ciclos (minutos)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = dailyHour,
                            onValueChange = { dailyHour = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("Hora (0-23)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dailyMin,
                            onValueChange = { dailyMin = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("Min (0-59)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Modo Continuidade Automática", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoContinuity, onCheckedChange = { autoContinuity = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Responder em voz alta (TTS)", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = speakResponse, onCheckedChange = { speakResponse = it })
                }

                Text("Condições de Parada & Segurança", style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(
                    value = stopKeyword,
                    onValueChange = { stopKeyword = it },
                    label = { Text("Parar se resposta conter (ex: CONCLUIDO)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minBattery,
                        onValueChange = { minBattery = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Bateria mín. (%)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxCycles,
                        onValueChange = { maxCycles = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text("Máx. ciclos") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Somente no Wi-Fi", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = onlyWifi, onCheckedChange = { onlyWifi = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Somente carregando", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = onlyCharging, onCheckedChange = { onlyCharging = it })
                }
                if (webhooks.isNotEmpty()) {
                    Text("Enviar resultado para Webhook (opcional):", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = notifyWebhookId.isBlank(),
                            onClick = { notifyWebhookId = "" },
                            label = { Text("Nenhum") }
                        )
                        webhooks.forEach { w ->
                            FilterChip(
                                selected = notifyWebhookId == w.id,
                                onClick = { notifyWebhookId = w.id },
                                label = { Text(w.name) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        (initial ?: ScheduledAiAutomation(id = "", name = "", prompt = "")).copy(
                            name = name.ifBlank { "Automação de IA" },
                            prompt = prompt,
                            scheduleType = scheduleType,
                            intervalMinutes = intervalMin.toIntOrNull()?.coerceIn(1, 1440) ?: 15,
                            dailyHour = dailyHour.toIntOrNull()?.coerceIn(0, 23) ?: 8,
                            dailyMinute = dailyMin.toIntOrNull()?.coerceIn(0, 59) ?: 0,
                            autoContinuity = autoContinuity,
                            speakResponse = speakResponse,
                            notifyWebhookId = notifyWebhookId,
                            conditions = AiAutomationConditions(
                                stopIfResponseContains = stopKeyword.trim(),
                                stopIfBatteryBelowPercent = minBattery.toIntOrNull()?.coerceIn(0, 95) ?: 15,
                                onlyOnWifi = onlyWifi,
                                onlyWhenCharging = onlyCharging,
                                maxCycles = maxCycles.toIntOrNull()?.coerceIn(1, 500) ?: 10
                            )
                        )
                    )
                }
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
