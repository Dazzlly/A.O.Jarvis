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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.RoutingMode
import com.example.engine.ExternalAiProviderConfig
import com.example.extensions.ExtensionsRepository
import com.example.extensions.JarvisAgent
import com.example.extensions.JarvisPlugin
import com.example.extensions.JarvisSkill
import com.example.extensions.PluginExecutionResult
import com.example.extensions.PluginHttpMethod

@Composable
fun ExtensionsHubPanel(
    agents: List<JarvisAgent>,
    activeAgentId: String,
    skills: List<JarvisSkill>,
    plugins: List<JarvisPlugin>,
    externalProviders: List<ExternalAiProviderConfig>,
    lastPluginTestResult: PluginExecutionResult?,
    onSelectActiveAgent: (String) -> Unit,
    onSaveAgent: (
        id: String?,
        name: String,
        role: String,
        systemPrompt: String,
        preferredRoutingMode: RoutingMode?,
        preferredExternalProviderId: String?,
        preferredModel: String,
        temperature: Float,
        skillIds: List<String>,
        pluginIds: List<String>,
        isCodingAgent: Boolean
    ) -> Unit,
    onDeleteAgent: (String) -> Unit,
    onSaveSkill: (
        id: String?,
        name: String,
        description: String,
        triggerCommand: String,
        instructions: String,
        category: String
    ) -> Unit,
    onToggleSkill: (String) -> Unit,
    onDeleteSkill: (String) -> Unit,
    onSavePlugin: (
        id: String?,
        name: String,
        description: String,
        triggerKey: String,
        endpointUrl: String,
        httpMethod: PluginHttpMethod,
        authHeaderName: String,
        authTokenInput: String?,
        bodyTemplate: String
    ) -> Unit,
    onTogglePlugin: (String) -> Unit,
    onTestPlugin: (String, String) -> Unit,
    onDeletePlugin: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Agentes, 1 = Skills, 2 = Plugins
    var showCreateAgent by remember { mutableStateOf(false) }
    var showCreateSkill by remember { mutableStateOf(false) }
    var showCreatePlugin by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                SegmentedButton(
                    selected = subTab == 0,
                    onClick = { subTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 3),
                    label = { Text("Agentes (${agents.size})", maxLines = 1) }
                )
                SegmentedButton(
                    selected = subTab == 1,
                    onClick = { subTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 3),
                    label = { Text("Skills (${skills.size})", maxLines = 1) }
                )
                SegmentedButton(
                    selected = subTab == 2,
                    onClick = { subTab = 2 },
                    shape = SegmentedButtonDefaults.itemShape(2, 3),
                    label = { Text("Plugins (${plugins.size})", maxLines = 1) }
                )
            }
            FilledTonalButton(
                onClick = {
                    when (subTab) {
                        0 -> showCreateAgent = true
                        1 -> showCreateSkill = true
                        else -> showCreatePlugin = true
                    }
                },
                modifier = Modifier.testTag("extensions_add_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Adicionar", modifier = Modifier.size(18.dp))
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (subTab) {
                0 -> {
                    items(agents, key = { it.id }) { agent ->
                        val isActive = agent.id == activeAgentId
                        Card(
                            onClick = { onSelectActiveAgent(agent.id) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isActive) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                }
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("agent_card_${agent.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isActive) Icons.Rounded.CheckCircle else Icons.Rounded.Psychology,
                                        contentDescription = null,
                                        tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(agent.name, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = agent.role,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (!agent.isBuiltIn && agent.id != ExtensionsRepository.DEFAULT_AGENT_ID) {
                                        IconButton(onClick = { onDeleteAgent(agent.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Excluir agente")
                                        }
                                    }
                                }
                                if (agent.systemPrompt.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = agent.systemPrompt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val motorTag = agent.preferredRoutingMode?.label ?: "Motor Global"
                                    BadgePill(text = motorTag)
                                    if (agent.skillIds.isNotEmpty()) {
                                        BadgePill(text = "${agent.skillIds.size} skill(s)")
                                    }
                                    if (agent.pluginIds.isNotEmpty()) {
                                        BadgePill(text = "${agent.pluginIds.size} plugin(s)")
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    if (!isActive) {
                                        TextButton(onClick = { onSelectActiveAgent(agent.id) }) {
                                            Text("Ativar")
                                        }
                                    } else {
                                        Text(
                                            text = "Ativo",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    items(skills, key = { it.id }) { skill ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("skill_card_${skill.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(skill.name, style = MaterialTheme.typography.titleSmall)
                                            if (skill.triggerCommand.isNotBlank()) {
                                                BadgePill(text = skill.triggerCommand)
                                            }
                                        }
                                        if (skill.description.isNotBlank()) {
                                            Text(
                                                text = skill.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = skill.enabled,
                                        onCheckedChange = { onToggleSkill(skill.id) }
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = skill.instructions,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = { onDeleteSkill(skill.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Remover")
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    if (lastPluginTestResult != null) {
                        item(key = "plugin_test_result") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (lastPluginTestResult.success) {
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                                } else {
                                    MaterialTheme.colorScheme.errorContainer
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Teste ${lastPluginTestResult.pluginName} · HTTP ${lastPluginTestResult.statusCode} (${lastPluginTestResult.latencyMs}ms)",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = lastPluginTestResult.output.take(360),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    if (plugins.isEmpty()) {
                        item(key = "empty_plugins") {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Nenhum plugin HTTP configurado. Toque em '+' para conectar webhooks, automações n8n, Home Assistant ou APIs REST — acionáveis via /plugin <chave> ou automaticamente pelo agente.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(plugins, key = { it.id }) { plugin ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("plugin_card_${plugin.id}")
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Extension,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(plugin.name, style = MaterialTheme.typography.titleSmall)
                                                BadgePill(text = plugin.httpMethod.name)
                                                BadgePill(text = "/plugin ${plugin.triggerKey}")
                                            }
                                            Text(
                                                text = plugin.endpointUrl,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                        Switch(
                                            checked = plugin.enabled,
                                            onCheckedChange = { onTogglePlugin(plugin.id) }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { onTestPlugin(plugin.id, "teste jarvis") }) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Testar")
                                        }
                                        TextButton(onClick = { onDeletePlugin(plugin.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Remover")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateAgent) {
        CreateAgentDialog(
            skills = skills,
            plugins = plugins,
            externalProviders = externalProviders,
            onDismiss = { showCreateAgent = false },
            onSave = { name, role, prompt, routing, extId, model, skillIds, pluginIds, isCoder ->
                onSaveAgent(null, name, role, prompt, routing, extId, model, if (isCoder) 0.25f else 0.6f, skillIds, pluginIds, isCoder)
                showCreateAgent = false
            }
        )
    }

    if (showCreateSkill) {
        CreateSkillDialog(
            onDismiss = { showCreateSkill = false },
            onSave = { name, desc, trigger, instructions, category ->
                onSaveSkill(null, name, desc, trigger, instructions, category)
                showCreateSkill = false
            }
        )
    }

    if (showCreatePlugin) {
        CreatePluginDialog(
            onDismiss = { showCreatePlugin = false },
            onSave = { name, desc, trigger, url, method, header, token, body ->
                onSavePlugin(null, name, desc, trigger, url, method, header, token, body)
                showCreatePlugin = false
            }
        )
    }
}

@Composable
private fun BadgePill(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun CreateSkillDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var trigger by remember { mutableStateOf("/") }
    var category by remember { mutableStateOf("Engenharia") }
    var instructions by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nova Skill") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nome da Skill") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = trigger, onValueChange = { trigger = it }, label = { Text("Comando gatilho (ex: /sql)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Descrição curta") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = instructions, onValueChange = { instructions = it }, label = { Text("Instruções injetadas no prompt") }, minLines = 3, maxLines = 5, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, description, trigger, instructions, category) },
                enabled = name.isNotBlank() && instructions.isNotBlank()
            ) { Text("Salvar Skill") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun CreatePluginDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, PluginHttpMethod, String, String?, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var trigger by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    var method by remember { mutableStateOf(PluginHttpMethod.POST) }
    var authHeader by remember { mutableStateOf("Authorization") }
    var authToken by remember { mutableStateOf("") }
    var bodyTemplate by remember { mutableStateOf("""{"input":"{{input}}"}""") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Novo Plugin HTTP") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nome do Plugin") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = trigger, onValueChange = { trigger = it }, label = { Text("Chave (ex: clima, n8n)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL do endpoint (https:// ou LAN)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PluginHttpMethod.entries.forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m.name) })
                    }
                }
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("O que este plugin faz") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = authToken,
                    onValueChange = { authToken = it },
                    label = { Text("Token de autorização (opcional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (method != PluginHttpMethod.GET) {
                    OutlinedTextField(
                        value = bodyTemplate,
                        onValueChange = { bodyTemplate = it },
                        label = { Text("Body JSON ({{input}})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, description, trigger, url, method, authHeader, authToken.takeIf { it.isNotBlank() }, bodyTemplate) },
                enabled = name.isNotBlank() && url.length > 8
            ) { Text("Salvar Plugin") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun CreateAgentDialog(
    skills: List<JarvisSkill>,
    plugins: List<JarvisPlugin>,
    externalProviders: List<ExternalAiProviderConfig>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, RoutingMode?, String?, String, List<String>, List<String>, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("Especialista") }
    var systemPrompt by remember { mutableStateOf("") }
    var routingMode by remember { mutableStateOf<RoutingMode?>(null) }
    var selectedProviderId by remember { mutableStateOf<String?>(null) }
    var selectedSkills by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedPlugins by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isCoding by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Novo Agente") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nome do Agente") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Função / Especialidade") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = systemPrompt, onValueChange = { systemPrompt = it }, label = { Text("Prompt de sistema (personalidade e regras)") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                Text("Motor preferido:", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(selected = routingMode == null && selectedProviderId == null, onClick = { routingMode = null; selectedProviderId = null }, label = { Text("Global") })
                    FilterChip(selected = routingMode == RoutingMode.GEMINI, onClick = { routingMode = RoutingMode.GEMINI; selectedProviderId = null }, label = { Text("Gemini") })
                    FilterChip(selected = routingMode == RoutingMode.OLLAMA, onClick = { routingMode = RoutingMode.OLLAMA; selectedProviderId = null }, label = { Text("Ollama") })
                    externalProviders.forEach { ext ->
                        FilterChip(
                            selected = selectedProviderId == ext.id,
                            onClick = { routingMode = RoutingMode.EXTERNAL_API; selectedProviderId = ext.id },
                            label = { Text(ext.name) }
                        )
                    }
                }
                if (skills.isNotEmpty()) {
                    Text("Skills vinculadas:", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        skills.forEach { s ->
                            val picked = s.id in selectedSkills
                            FilterChip(
                                selected = picked,
                                onClick = { selectedSkills = if (picked) selectedSkills - s.id else selectedSkills + s.id },
                                label = { Text(s.name) }
                            )
                        }
                    }
                }
                if (plugins.isNotEmpty()) {
                    Text("Plugins vinculados:", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        plugins.forEach { p ->
                            val picked = p.id in selectedPlugins
                            FilterChip(
                                selected = picked,
                                onClick = { selectedPlugins = if (picked) selectedPlugins - p.id else selectedPlugins + p.id },
                                label = { Text(p.name) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name, role, systemPrompt, routingMode, selectedProviderId, "", selectedSkills.toList(), selectedPlugins.toList(), isCoding)
                },
                enabled = name.isNotBlank() && systemPrompt.isNotBlank()
            ) { Text("Criar Agente") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
