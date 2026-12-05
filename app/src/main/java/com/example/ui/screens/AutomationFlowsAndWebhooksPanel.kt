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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.automation.AutomationFlow
import com.example.automation.AutomationFlowNode
import com.example.automation.AutomationWebhook
import com.example.automation.FlowConditionOperator
import com.example.automation.FlowNodeType
import com.example.automation.FlowRunLog
import com.example.automation.FlowTriggerType
import com.example.automation.SmartHomeDevice
import com.example.automation.WebhookHttpMethod
import com.example.voice.LanServerState
import java.util.UUID

// ===========================================================================
// Panel 0: n8n-Style Visual Workflow Builder & Execution Trace
// ===========================================================================

@Composable
fun AutomationFlowsPanel(
    flows: List<AutomationFlow>,
    flowRunLogs: List<FlowRunLog>,
    isExecutingFlow: Boolean,
    smartHomeDevices: List<SmartHomeDevice>,
    webhooks: List<AutomationWebhook>,
    onSaveFlow: (AutomationFlow) -> Unit,
    onToggleFlowEnabled: (String) -> Unit,
    onRunFlow: (String, String) -> Unit,
    onDeleteFlow: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingFlow by remember { mutableStateOf<AutomationFlow?>(null) }
    var showFlowDialog by remember { mutableStateOf(false) }
    var runInputDialogFlow by remember { mutableStateOf<AutomationFlow?>(null) }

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
                    Text("Fluxos Visuais (Estilo n8n)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Encadeie Gatilho → Condição (IF) → IA → HTTP/Webhook → Casa Inteligente → WhatsApp",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        editingFlow = null
                        showFlowDialog = true
                    },
                    modifier = Modifier.testTag("add_n8n_flow_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Fluxo")
                }
            }
        }

        items(flows.size, key = { flows[it].id }) { idx ->
            val flow = flows[idx]
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (flow.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("n8n_flow_card_${flow.id}")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(flow.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Gatilho: ${flow.triggerType.label}${if (flow.triggerFilter.isNotBlank()) " · Filtro: ${flow.triggerFilter}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Switch(
                            checked = flow.enabled,
                            onCheckedChange = { onToggleFlowEnabled(flow.id) }
                        )
                        IconButton(onClick = {
                            editingFlow = flow
                            showFlowDialog = true
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Editar fluxo", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onDeleteFlow(flow.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Excluir fluxo", modifier = Modifier.size(18.dp))
                        }
                    }

                    if (flow.description.isNotBlank()) {
                        Text(
                            flow.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Visual Node Pipeline
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        flow.nodes.forEachIndexed { nIdx, node ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = node.type.badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${nIdx + 1}. ${node.title}",
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val detail = when (node.type) {
                                            FlowNodeType.CONDITION -> "${node.conditionOperator.label} ${node.conditionValue}".trim()
                                            else -> node.configPrimary.ifBlank { node.type.label }
                                        }
                                        Text(
                                            text = detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (nIdx < flow.nodes.lastIndex) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    if (flow.lastRunSummary.isNotBlank()) {
                        Text(
                            text = flow.lastRunSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (flow.lastRunSuccess == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onRunFlow(flow.id, "") },
                            enabled = !isExecutingFlow && flow.nodes.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("run_n8n_flow_${flow.id}")
                        ) {
                            if (isExecutingFlow) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Executando…")
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Executar Fluxo")
                            }
                        }
                        OutlinedButton(
                            onClick = { runInputDialogFlow = flow },
                            enabled = !isExecutingFlow && flow.nodes.isNotEmpty()
                        ) {
                            Text("Com Entrada")
                        }
                    }
                }
            }
        }

        // Execution Logs Section
        if (flowRunLogs.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text("Histórico de Execuções (Trace por Nó)", style = MaterialTheme.typography.titleSmall)
            }
            items(flowRunLogs.take(6).size) { idx ->
                val log = flowRunLogs[idx]
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (log.success) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (log.success) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${log.flowName} (${log.finishedAt - log.startedAt} ms)",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        Text(
                            text = log.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        log.nodeResults.forEach { nr ->
                            val tag = when {
                                nr.skipped -> "SKIP"
                                nr.success -> "OK"
                                else -> "ERRO"
                            }
                            Text(
                                text = "• [$tag · ${nr.durationMs}ms] ${nr.nodeTitle}: ${nr.outputPreview}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFlowDialog) {
        FlowEditorDialog(
            initial = editingFlow,
            smartHomeDevices = smartHomeDevices,
            webhooks = webhooks,
            onDismiss = { showFlowDialog = false },
            onSave = { flow ->
                onSaveFlow(flow)
                showFlowDialog = false
            }
        )
    }

    val targetRunFlow = runInputDialogFlow
    if (targetRunFlow != null) {
        var sampleInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { runInputDialogFlow = null },
            title = { Text("Executar '${targetRunFlow.name}'") },
            text = {
                OutlinedTextField(
                    value = sampleInput,
                    onValueChange = { sampleInput = it },
                    label = { Text("Valor para {{input}}") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRunFlow(targetRunFlow.id, sampleInput)
                    runInputDialogFlow = null
                }) {
                    Text("Executar")
                }
            },
            dismissButton = {
                TextButton(onClick = { runInputDialogFlow = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun FlowEditorDialog(
    initial: AutomationFlow?,
    smartHomeDevices: List<SmartHomeDevice>,
    webhooks: List<AutomationWebhook>,
    onDismiss: () -> Unit,
    onSave: (AutomationFlow) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var triggerType by remember { mutableStateOf(initial?.triggerType ?: FlowTriggerType.MANUAL) }
    var triggerFilter by remember { mutableStateOf(initial?.triggerFilter.orEmpty()) }
    var nodes by remember { mutableStateOf(initial?.nodes.orEmpty()) }

    var newNodeType by remember { mutableStateOf(FlowNodeType.AI_PROMPT) }
    var newNodeTitle by remember { mutableStateOf("") }
    var newNodePrimary by remember { mutableStateOf("") }
    var newNodeSecondary by remember { mutableStateOf("") }
    var newCondOp by remember { mutableStateOf(FlowConditionOperator.CONTAINS) }
    var newCondVal by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Novo Fluxo n8n" else "Editar Fluxo n8n") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome do Fluxo") },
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
                Text("Gatilho (Trigger):", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FlowTriggerType.entries.forEach { t ->
                        FilterChip(
                            selected = triggerType == t,
                            onClick = { triggerType = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                if (triggerType == FlowTriggerType.WEBHOOK || triggerType == FlowTriggerType.WHATSAPP_MESSAGE) {
                    OutlinedTextField(
                        value = triggerFilter,
                        onValueChange = { triggerFilter = it },
                        label = { Text("Filtro de tag/palavra-chave (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text("Nós do Pipeline (${nodes.size}):", style = MaterialTheme.typography.labelLarge)
                nodes.forEachIndexed { i, n ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${i + 1}. [${n.type.badge}] ${n.title}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { nodes = nodes.filterIndexed { idx, _ -> idx != i } },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remover nó", modifier = Modifier.size(15.dp))
                        }
                    }
                }

                Text("Adicionar Nó:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FlowNodeType.entries.forEach { nt ->
                        FilterChip(
                            selected = newNodeType == nt,
                            onClick = { newNodeType = nt },
                            label = { Text(nt.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = newNodeTitle,
                    onValueChange = { newNodeTitle = it },
                    label = { Text("Título do Nó") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                when (newNodeType) {
                    FlowNodeType.CONDITION -> {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FlowConditionOperator.entries.forEach { op ->
                                FilterChip(
                                    selected = newCondOp == op,
                                    onClick = { newCondOp = op },
                                    label = { Text(op.label) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = newCondVal,
                            onValueChange = { newCondVal = it },
                            label = { Text("Valor da condição (texto, regex ou % bateria)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    FlowNodeType.SMART_HOME -> {
                        if (smartHomeDevices.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                smartHomeDevices.forEach { d ->
                                    AssistChip(
                                        onClick = {
                                            newNodePrimary = d.id
                                            if (newNodeTitle.isBlank()) newNodeTitle = d.name
                                        },
                                        label = { Text(d.name) }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = newNodeSecondary,
                            onValueChange = { newNodeSecondary = it },
                            label = { Text("Ação: on, off ou toggle") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    FlowNodeType.HTTP_REQUEST -> {
                        if (webhooks.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                webhooks.forEach { w ->
                                    AssistChip(
                                        onClick = {
                                            newNodePrimary = w.id
                                            if (newNodeTitle.isBlank()) newNodeTitle = w.name
                                        },
                                        label = { Text("Webhook: ${w.name}") }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = newNodePrimary,
                            onValueChange = { newNodePrimary = it },
                            label = { Text("ID do Webhook salvo ou URL HTTPS") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newNodeSecondary,
                            onValueChange = { newNodeSecondary = it },
                            label = { Text("Body JSON opcional (suporta {{prev_output}})") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    FlowNodeType.WHATSAPP_SEND -> {
                        OutlinedTextField(
                            value = newNodePrimary,
                            onValueChange = { newNodePrimary = it },
                            label = { Text("Número destino com DDI (ex: 5511999998888)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newNodeSecondary,
                            onValueChange = { newNodeSecondary = it },
                            label = { Text("Mensagem (ex: {{prev_output}})") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    else -> {
                        OutlinedTextField(
                            value = newNodePrimary,
                            onValueChange = { newNodePrimary = it },
                            label = {
                                Text(
                                    when (newNodeType) {
                                        FlowNodeType.AI_PROMPT -> "Prompt IA (use {{input}} ou {{prev_output}})"
                                        FlowNodeType.DEVICE_CONTROL -> "Comando (ex: brightness=40, dnd=on, wifi=on)"
                                        FlowNodeType.SPEAK_OR_MEMORY -> "Modo: speak, save ou speak_and_save"
                                        else -> "Configuração"
                                    }
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        nodes = nodes + AutomationFlowNode(
                            id = "nd_${UUID.randomUUID().toString().take(6)}",
                            title = newNodeTitle.ifBlank { newNodeType.label },
                            type = newNodeType,
                            configPrimary = newNodePrimary,
                            configSecondary = newNodeSecondary,
                            conditionOperator = newCondOp,
                            conditionValue = newCondVal
                        )
                        newNodeTitle = ""
                        newNodePrimary = ""
                        newNodeSecondary = ""
                        newCondVal = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Adicionar Nó ao Fluxo")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        (initial ?: AutomationFlow(id = "", name = "")).copy(
                            name = name.ifBlank { "Fluxo n8n" },
                            description = description,
                            triggerType = triggerType,
                            triggerFilter = triggerFilter.trim(),
                            nodes = nodes
                        )
                    )
                }
            ) {
                Text("Salvar Fluxo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

// ===========================================================================
// Panel 3: Webhooks (Incoming LAN + Outgoing HTTP)
// ===========================================================================

@Composable
fun AutomationWebhooksPanel(
    webhooks: List<AutomationWebhook>,
    lanServerState: LanServerState,
    onSaveWebhook: (String?, String, String, WebhookHttpMethod, String, String, String, String?) -> Unit,
    onTriggerWebhook: (String, String) -> Unit,
    onDeleteWebhook: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<AutomationWebhook?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copiado", Toast.LENGTH_SHORT).show()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Incoming LAN Webhook Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Webhooks de Entrada (n8n / Make / Home Assistant → Jarvis)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (lanServerState.isRunning) {
                            "Servidor LAN ativo na porta ${lanServerState.port}. Envie POST JSON autenticado com X-Jarvis-Token para disparar fluxos:"
                        } else {
                            "Ative o Serviço em Background + Servidor LAN em Configurações para receber chamadas externas."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = lanServerState.flowWebhookUrl,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = { copyText("URL Webhook Fluxos", lanServerState.flowWebhookUrl) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar URL Webhook", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Outgoing Webhooks Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Webhooks de Saída", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Dispare requisições HTTP/JSON para n8n, Zapier, IFTTT, Discord ou servidores próprios",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        editing = null
                        showDialog = true
                    },
                    modifier = Modifier.testTag("add_webhook_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Webhook")
                }
            }
        }

        if (webhooks.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Nenhum webhook de saída cadastrado. Crie um para conectar o Jarvis ao seu n8n, Home Assistant, Discord ou API própria.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(webhooks.size, key = { webhooks[it].id }) { idx ->
                val hook = webhooks[idx]
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("webhook_card_${hook.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = hook.method.verb,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(hook.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    hook.url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = {
                                editing = hook
                                showDialog = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Editar webhook", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteWebhook(hook.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Excluir webhook", modifier = Modifier.size(18.dp))
                            }
                        }

                        if (hook.lastStatusCode > 0 || hook.lastResponsePreview.isNotBlank()) {
                            Text(
                                text = "Última resposta (HTTP ${hook.lastStatusCode}): ${hook.lastResponsePreview}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hook.lastStatusCode in 200..299) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = { onTriggerWebhook(hook.id, "Teste disparado pelo A.O.Jarvis") },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Testar Webhook")
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        WebhookEditorDialog(
            initial = editing,
            onDismiss = { showDialog = false },
            onSave = { name, url, method, headersJson, bodyTemplate, authHeader, token ->
                onSaveWebhook(editing?.id, name, url, method, headersJson, bodyTemplate, authHeader, token)
                showDialog = false
            }
        )
    }
}

@Composable
private fun WebhookEditorDialog(
    initial: AutomationWebhook?,
    onDismiss: () -> Unit,
    onSave: (String, String, WebhookHttpMethod, String, String, String, String?) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var url by remember { mutableStateOf(initial?.url.orEmpty()) }
    var method by remember { mutableStateOf(initial?.method ?: WebhookHttpMethod.POST) }
    var headersJson by remember { mutableStateOf(initial?.headersJson ?: "{}") }
    var bodyTemplate by remember { mutableStateOf(initial?.bodyTemplate ?: "{\"source\":\"aojarvis\",\"message\":\"{{input}}\"}") }
    var authHeader by remember { mutableStateOf(initial?.authHeaderName ?: "Authorization") }
    var authToken by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Novo Webhook" else "Editar Webhook") },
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
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WebhookHttpMethod.entries.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m.verb) }
                        )
                    }
                }
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL (HTTPS ou rede local)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = authHeader,
                    onValueChange = { authHeader = it },
                    label = { Text("Header de Autenticação") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = authToken,
                    onValueChange = { authToken = it },
                    label = {
                        Text(
                            if (initial?.hasAuthToken == true) "Token (salvo: ${initial.maskedToken})"
                            else "Valor do Token (ex: Bearer ...)"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = headersJson,
                    onValueChange = { headersJson = it },
                    label = { Text("Headers extras (JSON)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bodyTemplate,
                    onValueChange = { bodyTemplate = it },
                    label = { Text("Body JSON ({{input}}, {{prev_output}}, {{battery}})") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name, url, method, headersJson, bodyTemplate, authHeader, authToken.ifBlank { null })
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
