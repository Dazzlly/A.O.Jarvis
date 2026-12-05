package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.automation.AppApiConnector
import com.example.automation.AppApiProvider
import com.example.automation.WhatsAppCloudConfig
import com.example.automation.WhatsAppInboxMessage
import com.example.voice.LanServerState

/**
 * Panel 4: Integração Oficial Meta WhatsApp Cloud API (leitura via Webhook/Relay + envio)
 * e Conectores de APIs Abertas de outros Apps (Telegram, Notion, Discord, Slack, Spotify, GitHub, REST).
 */
@Composable
fun AutomationIntegrationsPanel(
    whatsAppConfig: WhatsAppCloudConfig,
    whatsAppMessages: List<WhatsAppInboxMessage>,
    appApiConnectors: List<AppApiConnector>,
    lanServerState: LanServerState,
    onSaveWhatsAppConfig: (String, String, String, String, String?, Boolean, Boolean) -> Unit,
    onVerifyWhatsApp: () -> Unit,
    onSendWhatsAppMessage: (String, String) -> Unit,
    onSyncWhatsAppInbox: () -> Unit,
    onSummarizeWhatsAppInbox: () -> Unit,
    onClearWhatsAppMessages: () -> Unit,
    onSaveAppApiConnector: (String?, String, AppApiProvider, String, String, String, String, String?) -> Unit,
    onProbeAppApiConnector: (String) -> Unit,
    onDeleteAppApiConnector: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var phoneNumberId by remember { mutableStateOf(whatsAppConfig.phoneNumberId) }
    var wabaId by remember { mutableStateOf(whatsAppConfig.wabaId) }
    var verifyToken by remember { mutableStateOf(whatsAppConfig.verifyToken) }
    var relayInboxUrl by remember { mutableStateOf(whatsAppConfig.relayInboxUrl) }
    var accessTokenInput by remember { mutableStateOf("") }
    var waEnabled by remember { mutableStateOf(whatsAppConfig.enabled) }
    var autoTriggerFlows by remember { mutableStateOf(whatsAppConfig.autoTriggerFlows) }

    LaunchedEffect(whatsAppConfig) {
        phoneNumberId = whatsAppConfig.phoneNumberId
        wabaId = whatsAppConfig.wabaId
        verifyToken = whatsAppConfig.verifyToken
        relayInboxUrl = whatsAppConfig.relayInboxUrl
        waEnabled = whatsAppConfig.enabled
        autoTriggerFlows = whatsAppConfig.autoTriggerFlows
    }

    var showSendWaDialog by remember { mutableStateOf(false) }
    var editingConnector by remember { mutableStateOf<AppApiConnector?>(null) }
    var presetProvider by remember { mutableStateOf<AppApiProvider?>(null) }
    var showConnectorDialog by remember { mutableStateOf(false) }

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copiado", Toast.LENGTH_SHORT).show()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Meta WhatsApp Cloud API Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (whatsAppConfig.verifiedDisplayPhone.isNotBlank()) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whatsapp_meta_config_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Chat,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("WhatsApp Business (Meta Cloud API)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Envie e leia mensagens oficialmente via Graph API v21.0 + Webhook Meta",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = waEnabled, onCheckedChange = { waEnabled = it })
                    }

                    if (whatsAppConfig.verifiedDisplayPhone.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Número verificado: ${whatsAppConfig.verifiedDisplayPhone}",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = phoneNumberId,
                        onValueChange = { phoneNumberId = it },
                        label = { Text("Phone Number ID (Meta Developers)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = wabaId,
                        onValueChange = { wabaId = it },
                        label = { Text("WhatsApp Business Account ID (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = accessTokenInput,
                        onValueChange = { accessTokenInput = it },
                        label = {
                            Text(
                                if (whatsAppConfig.hasAccessToken) {
                                    "Access Token Meta (salvo: ${whatsAppConfig.maskedAccessToken})"
                                } else {
                                    "Permanent Access Token (Meta Cloud API)"
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = verifyToken,
                        onValueChange = { verifyToken = it },
                        label = { Text("Webhook Verify Token (hub.verify_token)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = relayInboxUrl,
                        onValueChange = { relayInboxUrl = it },
                        label = { Text("URL Relay HTTPS para puxar mensagens (opcional)") },
                        placeholder = { Text("https://seu-relay.exemplo.com/whatsapp/inbox") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Disparar fluxos n8n ao receber mensagem", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = autoTriggerFlows, onCheckedChange = { autoTriggerFlows = it })
                    }

                    // Local Webhook Endpoint Info for Meta Developers Console / Tunnel
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Endpoint Webhook Meta local:", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    text = lanServerState.whatsAppWebhookUrl,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { copyText("Webhook Meta", lanServerState.whatsAppWebhookUrl) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar URL Webhook Meta", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onSaveWhatsAppConfig(
                                    phoneNumberId,
                                    wabaId,
                                    verifyToken,
                                    relayInboxUrl,
                                    accessTokenInput.ifBlank { null },
                                    waEnabled,
                                    autoTriggerFlows
                                )
                                accessTokenInput = ""
                                Toast.makeText(context, "Configuração Meta WhatsApp salva", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_whatsapp_config_button")
                        ) {
                            Text("Salvar")
                        }
                        FilledTonalButton(
                            onClick = {
                                onSaveWhatsAppConfig(
                                    phoneNumberId,
                                    wabaId,
                                    verifyToken,
                                    relayInboxUrl,
                                    accessTokenInput.ifBlank { null },
                                    waEnabled,
                                    autoTriggerFlows
                                )
                                accessTokenInput = ""
                                onVerifyWhatsApp()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("verify_whatsapp_button")
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Testar Meta")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showSendWaDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Enviar Msg")
                        }
                        OutlinedButton(
                            onClick = onSyncWhatsAppInbox,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ler Inbox")
                        }
                    }

                    // Inbox preview
                    if (whatsAppMessages.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Mensagens Recentes (${whatsAppMessages.size})", style = MaterialTheme.typography.titleSmall)
                            Row {
                                TextButton(onClick = onSummarizeWhatsAppInbox) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Resumir IA")
                                }
                                TextButton(onClick = onClearWhatsAppMessages) {
                                    Text("Limpar")
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            whatsAppMessages.take(6).forEach { msg ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = "${if (msg.direction == "OUTBOUND") "Enviada" else "Recebida"} · ${msg.senderName} (${msg.fromNumber})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = msg.body,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Open App APIs Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("APIs Abertas de Outros Apps", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Conecte Telegram, Notion, Discord, Slack, Spotify, GitHub ou qualquer API REST",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        editingConnector = null
                        presetProvider = null
                        showConnectorDialog = true
                    },
                    modifier = Modifier.testTag("add_app_api_connector_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("API")
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppApiProvider.entries.forEach { provider ->
                    AssistChip(
                        onClick = {
                            editingConnector = null
                            presetProvider = provider
                            showConnectorDialog = true
                        },
                        label = { Text("+ ${provider.displayName}") }
                    )
                }
            }
        }

        if (appApiConnectors.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Toque em um dos provedores acima (Telegram, Notion, Discord, Slack, Spotify, GitHub ou REST) para cadastrar sua chave criptografada no aparelho.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(appApiConnectors.size, key = { appApiConnectors[it].id }) { idx ->
                val connector = appApiConnectors[idx]
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_api_connector_card_${connector.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(connector.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${connector.provider.displayName} · ${if (connector.hasApiKey) connector.maskedApiKey else "Sem chave"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                editingConnector = connector
                                presetProvider = connector.provider
                                showConnectorDialog = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Editar API", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteAppApiConnector(connector.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Excluir API", modifier = Modifier.size(18.dp))
                            }
                        }

                        if (connector.lastStatusMessage.isNotBlank()) {
                            Text(
                                text = connector.lastStatusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (connector.lastStatusMessage.startsWith("Conectado")) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                            )
                        }

                        OutlinedButton(
                            onClick = { onProbeAppApiConnector(connector.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Testar Conexão (${connector.testPath})")
                        }
                    }
                }
            }
        }
    }

    if (showSendWaDialog) {
        var recipient by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSendWaDialog = false },
            title = { Text("Enviar WhatsApp (Meta Cloud API)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = recipient,
                        onValueChange = { recipient = it },
                        label = { Text("Número com DDI/DDD (ex: 5511999998888)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Mensagem") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSendWhatsAppMessage(recipient, body)
                    showSendWaDialog = false
                }) {
                    Text("Enviar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSendWaDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showConnectorDialog) {
        AppApiConnectorDialog(
            initial = editingConnector,
            initialProvider = presetProvider ?: editingConnector?.provider ?: AppApiProvider.TELEGRAM,
            onDismiss = { showConnectorDialog = false },
            onSave = { name, provider, baseUrl, authHeader, authPrefix, testPath, apiKey ->
                onSaveAppApiConnector(editingConnector?.id, name, provider, baseUrl, authHeader, authPrefix, testPath, apiKey)
                showConnectorDialog = false
            }
        )
    }
}

@Composable
private fun AppApiConnectorDialog(
    initial: AppApiConnector?,
    initialProvider: AppApiProvider,
    onDismiss: () -> Unit,
    onSave: (String, AppApiProvider, String, String, String, String, String?) -> Unit
) {
    var provider by remember { mutableStateOf(initial?.provider ?: initialProvider) }
    var name by remember { mutableStateOf(initial?.name ?: initialProvider.displayName) }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: initialProvider.defaultBaseUrl) }
    var authHeader by remember { mutableStateOf(initial?.authHeaderName ?: initialProvider.defaultAuthHeader) }
    var authPrefix by remember { mutableStateOf(initial?.authPrefix ?: initialProvider.defaultAuthPrefix) }
    var testPath by remember { mutableStateOf(initial?.testPath ?: initialProvider.defaultTestPath) }
    var apiKey by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Conectar API Aberta" else "Editar Conector API") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppApiProvider.entries.forEach { p ->
                        FilterChip(
                            selected = provider == p,
                            onClick = {
                                provider = p
                                if (initial == null) {
                                    name = p.displayName
                                    baseUrl = p.defaultBaseUrl
                                    authHeader = p.defaultAuthHeader
                                    authPrefix = p.defaultAuthPrefix
                                    testPath = p.defaultTestPath
                                }
                            },
                            label = { Text(p.displayName) }
                        )
                    }
                }
                Text(
                    provider.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome da integração") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = testPath,
                    onValueChange = { testPath = it },
                    label = { Text("Rota de teste (GET)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = authHeader,
                    onValueChange = { authHeader = it },
                    label = { Text("Header Auth (vazio p/ Telegram na URL)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = {
                        Text(
                            if (initial?.hasApiKey == true) "Chave/Token (salvo: ${initial.maskedApiKey})"
                            else "Token / API Key"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name, provider, baseUrl, authHeader, authPrefix, testPath, apiKey.ifBlank { null })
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
