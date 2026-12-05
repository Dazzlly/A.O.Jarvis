package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.ExternalAiPlatform
import com.example.engine.ExternalAiProbeResult
import com.example.engine.ExternalAiProviderConfig

@Composable
fun ExternalAiProvidersCard(
    providers: List<ExternalAiProviderConfig>,
    activeProviderId: String?,
    probeResult: ExternalAiProbeResult?,
    probingProviderId: String?,
    onSaveProvider: (
        id: String?,
        name: String,
        platform: ExternalAiPlatform,
        baseUrl: String,
        model: String,
        apiKeyInput: String?,
        setAsActive: Boolean
    ) -> Unit,
    onSelectActiveProvider: (String) -> Unit,
    onProbeProvider: (String) -> Unit,
    onDeleteProvider: (String) -> Unit,
    onActivateExternalRouting: () -> Unit
) {
    var editingProvider by remember { mutableStateOf<ExternalAiProviderConfig?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("external_ai_providers_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "APIs Externas & Tokens",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Claude, OpenAI, DeepSeek, OpenRouter, Groq e endpoints compatíveis",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FilledTonalButton(
                    onClick = {
                        editingProvider = null
                        showAddDialog = true
                    },
                    modifier = Modifier.testTag("add_external_ai_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Adicionar")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (providers.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Nenhuma API externa conectada ainda.",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Adicione seu token da Anthropic (Claude), OpenAI, DeepSeek, Groq ou OpenRouter. As chaves ficam criptografadas apenas neste dispositivo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    providers.forEach { provider ->
                        val isActive = provider.id == activeProviderId
                        val isProbing = probingProviderId == provider.id
                        Surface(
                            onClick = { onSelectActiveProvider(provider.id) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("external_provider_${provider.id}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(
                                        selected = isActive,
                                        onClick = { onSelectActiveProvider(provider.id) }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = provider.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = provider.platform.displayName.substringBefore(" "),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${provider.model} · ${if (provider.hasApiKey) provider.maskedKey else "Sem token"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            editingProvider = provider
                                            showAddDialog = true
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Editar provedor ${provider.name}",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onDeleteProvider(provider.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remover provedor ${provider.name}",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { onProbeProvider(provider.id) },
                                        enabled = !isProbing && provider.hasApiKey,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (isProbing) {
                                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Testando…")
                                        } else {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Testar API")
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            onSelectActiveProvider(provider.id)
                                            onActivateExternalRouting()
                                        },
                                        enabled = provider.hasApiKey,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Usar Agora")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (probeResult != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (probeResult.isSuccess) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (probeResult.isSuccess) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (probeResult.isSuccess) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = probeResult.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (probeResult.isSuccess) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        ExternalAiProviderDialog(
            initial = editingProvider,
            onDismiss = { showAddDialog = false },
            onSave = { name, platform, baseUrl, model, apiKey, setActive ->
                onSaveProvider(editingProvider?.id, name, platform, baseUrl, model, apiKey, setActive)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun ExternalAiProviderDialog(
    initial: ExternalAiProviderConfig?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        platform: ExternalAiPlatform,
        baseUrl: String,
        model: String,
        apiKey: String?,
        setActive: Boolean
    ) -> Unit
) {
    var platform by remember { mutableStateOf(initial?.platform ?: ExternalAiPlatform.CLAUDE) }
    var name by remember { mutableStateOf(initial?.name ?: ExternalAiPlatform.CLAUDE.displayName) }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: ExternalAiPlatform.CLAUDE.defaultBaseUrl) }
    var model by remember { mutableStateOf(initial?.model ?: ExternalAiPlatform.CLAUDE.defaultModel) }
    var apiKey by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nova API de IA" else "Editar ${initial.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Plataforma:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExternalAiPlatform.entries.forEach { p ->
                        FilterChip(
                            selected = platform == p,
                            onClick = {
                                platform = p
                                if (initial == null) {
                                    name = p.displayName
                                    baseUrl = p.defaultBaseUrl
                                    model = p.defaultModel
                                } else {
                                    baseUrl = p.defaultBaseUrl
                                    model = p.defaultModel
                                }
                            },
                            label = { Text(p.displayName.substringBefore(" (")) }
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome de exibição") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Modelo (ID da API)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (platform.suggestedModels.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        platform.suggestedModels.forEach { suggested ->
                            AssistChip(
                                onClick = { model = suggested },
                                label = { Text(suggested, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("URL base da API") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = {
                        Text(
                            if (initial?.hasApiKey == true) {
                                "Novo Token (vazio mantém ${initial.maskedKey})"
                            } else {
                                "API Key / Token"
                            }
                        )
                    },
                    placeholder = { Text(platform.keyPlaceholder) },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showKey) "Ocultar chave" else "Mostrar chave"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name, platform, baseUrl, model, apiKey.takeIf { it.isNotBlank() }, true)
                },
                enabled = model.isNotBlank() && baseUrl.isNotBlank() && (apiKey.isNotBlank() || initial?.hasApiKey == true)
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
