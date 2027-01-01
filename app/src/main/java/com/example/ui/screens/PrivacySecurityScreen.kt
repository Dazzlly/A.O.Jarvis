package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.KeyOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.PrivacyDataCategoryInfo
import com.example.core.PrivacyDataInventory
import com.example.core.PrivacyExportFormatter
import com.example.data.AppThemeMode
import com.example.ui.theme.LocalAppThemeMode

private enum class PendingDeleteAction(
    val title: String,
    val description: String,
    val confirmLabel: String
) {
    CONVERSATIONS(
        title = "Apagar conversas e histórico?",
        description = "Remove todas as sessões de chat, mensagens, histórico de voz e telemetria local deste aparelho.",
        confirmLabel = "Apagar Conversas"
    ),
    MEMORIES(
        title = "Apagar memórias salvas?",
        description = "Remove todas as memórias locais armazenadas no banco do A.O.Jarvis.",
        confirmLabel = "Apagar Memórias"
    ),
    SECRETS(
        title = "Apagar chaves de API e tokens?",
        description = "Remove todas as API keys externas (Claude, OpenAI, DeepSeek, Groq) e o token GitHub criptografados no Android Keystore.",
        confirmLabel = "Apagar Chaves"
    ),
    AUTOMATIONS(
        title = "Apagar automações e WhatsApp?",
        description = "Remove dispositivos de Casa Inteligente, rotinas, fluxos n8n, webhooks, conectores de API e mensagens da caixa WhatsApp Meta.",
        confirmLabel = "Apagar Automações"
    ),
    CLOUD_ONLY(
        title = "Apagar backup na nuvem (Firestore)?",
        description = "Exclui permanentemente seu perfil, memórias, comandos de voz e sessões sincronizados no Cloud Firestore (LGPD Art. 18, VI). Seus dados locais permanecem até que você decida removê-los.",
        confirmLabel = "Apagar Nuvem"
    ),
    EVERYTHING(
        title = "Apagar TODOS os seus dados?",
        description = "Ação irreversível em conformidade com a LGPD (Art. 18, VI): apaga todas as conversas, memórias, comandos, chaves criptografadas, automações, modelos offline (.gguf), preferências locais e, se conectado, todos os documentos no Cloud Firestore.",
        confirmLabel = "Apagar Tudo Permanentemente"
    )
}

private data class LgpdRightItem(
    val article: String,
    val title: String,
    val howAppComplies: String
)

private val LGPD_RIGHTS_LIST = listOf(
    LgpdRightItem(
        article = "Art. 18, I e II",
        title = "Confirmação e Acesso aos Dados",
        howAppComplies = "Inventário ao vivo acima com contagem exata de registros locais, permissões ativas e transparência total por categoria de dado."
    ),
    LgpdRightItem(
        article = "Art. 18, III",
        title = "Correção de Dados Incompletos ou Desatualizados",
        howAppComplies = "Você pode editar ou remover livremente memórias, comandos, agentes, integrações e preferências em tempo real dentro do app."
    ),
    LgpdRightItem(
        article = "Art. 18, IV e VI",
        title = "Anonimização, Bloqueio ou Eliminação",
        howAppComplies = "Botões imediatos abaixo para exclusão seletiva por categoria ou eliminação total definitiva (local + Cloud Firestore)."
    ),
    LgpdRightItem(
        article = "Art. 18, V",
        title = "Portabilidade dos Dados",
        howAppComplies = "Exportação direta em formato aberto JSON estruturado (UTF-8) via seletor nativo do Android (SAF), sem exigir permissões amplas de armazenamento."
    ),
    LgpdRightItem(
        article = "Art. 18, IX",
        title = "Revogação do Consentimento & Modo Local",
        howAppComplies = "Uso 100% funcional sem conta Google, modelos locais offline (Ollama/.gguf) e revogação instantânea de qualquer permissão do Android."
    ),
    LgpdRightItem(
        article = "Art. 46 · Privacy by Design",
        title = "Segurança Técnica e Criptografia",
        howAppComplies = "Tokens e API keys cifrados com AES-256-GCM no Android Keystore, tráfego HTTPS/TLS, Bridge LAN com HMAC-SHA256 e regras zero-trust no Firestore."
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrivacySecurityScreen(
    inventory: PrivacyDataInventory,
    isBusy: Boolean,
    statusBanner: String?,
    onRefreshInventory: () -> Unit,
    onDismissStatusBanner: () -> Unit,
    onExportDataToUri: (Uri) -> Unit,
    onDeleteConversations: () -> Unit,
    onDeleteMemories: () -> Unit,
    onDeleteSecrets: () -> Unit,
    onDeleteAutomations: () -> Unit,
    onDeleteCloudBackup: () -> Unit,
    onDeleteAllData: (Boolean) -> Unit,
    onOpenDrawer: () -> Unit,
    wakeWordEnabled: Boolean = false,
    wakeWordMonitoring: Boolean = false,
    onToggleWakeWord: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeTheme = LocalAppThemeMode.current
    val borderColor = if (activeTheme == AppThemeMode.TRON) {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    var expandedCategoryId by remember { mutableStateOf<String?>(PrivacyExportFormatter.DATA_CATEGORIES.first().id) }
    var pendingDelete by remember { mutableStateOf<PendingDeleteAction?>(null) }

    // Zero-permission Android Storage Access Framework (SAF) file exporter
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            onExportDataToUri(uri)
        }
    }

    LaunchedEffect(Unit) {
        onRefreshInventory()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_drawer_privacy")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = stringResource(R.string.cd_open_navigation_drawer),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Privacidade e Segurança",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "LGPD (Lei 13.709/2018) · Portabilidade · Controle Total",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onRefreshInventory,
                        enabled = !isBusy,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("privacy_refresh_inventory")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Atualizar inventário de dados",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // DECIDIDO 12: autonomia e confirmações configuráveis
            item {
                PrivacyActionCard(
                    wakeWordEnabled = wakeWordEnabled,
                    wakeWordMonitoring = wakeWordMonitoring,
                    onToggleWakeWord = onToggleWakeWord
                )
            }

            // Status Banner (export / delete feedback)
            if (!statusBanner.isNullOrBlank()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("privacy_status_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = statusBanner,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismissStatusBanner, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Fechar aviso",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 1. Live Data Inventory & Security Posture
            item {
                PrivacyInventorySummaryCard(
                    inventory = inventory,
                    borderColor = borderColor
                )
            }

            // 2. Download (Portability) & Deletion Controls (LGPD Art. 18)
            item {
                DataPortabilityAndDeletionCard(
                    inventory = inventory,
                    isBusy = isBusy,
                    borderColor = borderColor,
                    onDownloadMyData = {
                        exportLauncher.launch(PrivacyExportFormatter.suggestedExportFileName())
                    },
                    onRequestDelete = { action -> pendingDelete = action }
                )
            }

            // 3. Transparency: All Shared Data & How It Is Used
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "TRANSPARÊNCIA DE DADOS COMPARTILHADOS",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Toque em cada categoria para ver exatamente quais dados são usados, para onde vão, base legal na LGPD e prazo de retenção.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(PrivacyExportFormatter.DATA_CATEGORIES, key = { it.id }) { category ->
                DataCategoryTransparencyCard(
                    category = category,
                    expanded = expandedCategoryId == category.id,
                    borderColor = borderColor,
                    onToggle = {
                        expandedCategoryId = if (expandedCategoryId == category.id) null else category.id
                    }
                )
            }

            // 4. LGPD, GDPR & Marco Civil Legal Compliance Card
            item {
                LgpdComplianceCard(borderColor = borderColor)
            }

            // 5. Licenses, Official Policies & GitHub Documentation Links
            item {
                LegalDocumentsAndLicensesCard(
                    borderColor = borderColor,
                    onOpenUrl = { url -> openPrivacyExternalUrl(context, url) }
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    pendingDelete?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(action.title) },
            text = { Text(action.description) },
            confirmButton = {
                Button(
                    onClick = {
                        val selected = action
                        pendingDelete = null
                        when (selected) {
                            PendingDeleteAction.CONVERSATIONS -> onDeleteConversations()
                            PendingDeleteAction.MEMORIES -> onDeleteMemories()
                            PendingDeleteAction.SECRETS -> onDeleteSecrets()
                            PendingDeleteAction.AUTOMATIONS -> onDeleteAutomations()
                            PendingDeleteAction.CLOUD_ONLY -> onDeleteCloudBackup()
                            PendingDeleteAction.EVERYTHING -> onDeleteAllData(inventory.isCloudSignedIn)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("privacy_confirm_delete_button")
                ) {
                    Text(action.confirmLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrivacyInventorySummaryCard(
    inventory: PrivacyDataInventory,
    borderColor: Color
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, primary.copy(alpha = 0.6f)),
        tonalElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("privacy_inventory_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, primary.copy(alpha = 0.55f)),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "COFRE & INVENTÁRIO DE DADOS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = primary
                    )
                    Text(
                        text = if (inventory.isCloudSignedIn) {
                            "Nuvem conectada (${inventory.cloudAccountEmail ?: "Google"})"
                        } else {
                            "Modo Local-First (Sem Conta Google)"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Criptografia Android Keystore AES-256-GCM ativa · Zero venda de dados",
                        style = MaterialTheme.typography.bodySmall,
                        color = tertiary
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                InventoryStatBadge("Conversas", "${inventory.sessionsCount}")
                InventoryStatBadge("Mensagens", "${inventory.messagesCount}")
                InventoryStatBadge("Memórias", "${inventory.memoriesCount}")
                InventoryStatBadge("Logs Voz", "${inventory.voiceLogsCount}")
                InventoryStatBadge("APIs Externas", "${inventory.externalProvidersCount}")
                InventoryStatBadge("Automações", "${inventory.automationsTotalCount}")
                InventoryStatBadge("Modelos Offline", "${inventory.downloadedOfflineModelsCount}")
                InventoryStatBadge("Permissões", "${inventory.grantedPermissionsCount}/${inventory.totalPermissionsCount}")
            }
        }
    }
}

@Composable
private fun InventoryStatBadge(label: String, value: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DataPortabilityAndDeletionCard(
    inventory: PrivacyDataInventory,
    isBusy: Boolean,
    borderColor: Color,
    onDownloadMyData: () -> Unit,
    onRequestDelete: (PendingDeleteAction) -> Unit
) {
    val tertiary = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("privacy_actions_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "PORTABILIDADE & EXCLUSÃO DOS SEUS DADOS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = tertiary
            )
            Text(
                text = "Baixe uma cópia completa dos seus dados em JSON estruturado (LGPD Art. 18, V) ou apague categorias específicas ou tudo de uma vez (LGPD Art. 18, VI). Por segurança, senhas e chaves privadas são omitidas do arquivo exportado.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = onDownloadMyData,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("privacy_download_data_button")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Baixar Meus Dados (JSON)", fontWeight = FontWeight.SemiBold)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Exclusão Seletiva",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { onRequestDelete(PendingDeleteAction.CONVERSATIONS) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("privacy_delete_conversations")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Conversas & Logs")
                }
                OutlinedButton(
                    onClick = { onRequestDelete(PendingDeleteAction.MEMORIES) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("privacy_delete_memories")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Memórias")
                }
                OutlinedButton(
                    onClick = { onRequestDelete(PendingDeleteAction.SECRETS) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("privacy_delete_secrets")
                ) {
                    Icon(Icons.Rounded.KeyOff, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Chaves & Tokens")
                }
                OutlinedButton(
                    onClick = { onRequestDelete(PendingDeleteAction.AUTOMATIONS) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("privacy_delete_automations")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Automações & WhatsApp")
                }
                if (inventory.isCloudSignedIn) {
                    OutlinedButton(
                        onClick = { onRequestDelete(PendingDeleteAction.CLOUD_ONLY) },
                        enabled = !isBusy,
                        border = BorderStroke(1.dp, errorColor.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = errorColor),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("privacy_delete_cloud")
                    ) {
                        Icon(Icons.Rounded.CloudOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Backup na Nuvem")
                    }
                }
            }

            Button(
                onClick = { onRequestDelete(PendingDeleteAction.EVERYTHING) },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = errorColor,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("privacy_delete_all_button")
            ) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Apagar Todos os Meus Dados (Local + Nuvem)", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DataCategoryTransparencyCard(
    category: PrivacyDataCategoryInfo,
    expanded: Boolean,
    borderColor: Color,
    onToggle: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (expanded) 1.2.dp else 1.dp,
            color = if (expanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else borderColor
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .testTag("privacy_category_${category.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = category.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (category.isOptional) "Opcional · Sob seu controle" else "Essencial para o chat",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Recolher detalhes" else "Expandir detalhes",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LabeledDetailLine("Quais dados:", category.collectedData)
                    LabeledDetailLine("Destino / Compartilhamento:", category.destination)
                    LabeledDetailLine("Finalidade:", category.purpose)
                    LabeledDetailLine("Base Legal (LGPD):", category.lgpdLegalBasis)
                    LabeledDetailLine("Retenção:", category.retention)
                }
            }
        }
    }
}

@Composable
private fun LgpdComplianceCard(borderColor: Color) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("privacy_lgpd_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Gavel,
                    contentDescription = null,
                    tint = secondary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "CONFORMIDADE LEGAL · LGPD, GDPR & MARCO CIVIL",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = secondary
                    )
                    Text(
                        text = "Como o A.O.Jarvis atende à Lei nº 13.709/2018",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Text(
                text = "O A.O.Jarvis adota arquitetura Local-First e Privacy by Design: não exibimos anúncios, não vendemos nem compartilhamos dados com corretores (data brokers) e não coletamos dados sensíveis sem ação explícita do titular.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LGPD_RIGHTS_LIST.forEach { right ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${right.article} — ${right.title}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = primary
                        )
                        Text(
                            text = right.howAppComplies,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LegalDocumentsAndLicensesCard(
    borderColor: Color,
    onOpenUrl: (String) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("privacy_legal_links_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "DOCUMENTOS LEGAIS, SEGURANÇA & LICENÇAS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = "Código distribuído sob Licença MIT (Open Source). Consulte a Política de Privacidade completa, o relatório de Segurança e as licenças de bibliotecas e modelos abertos no GitHub e no GitHub Pages:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { onOpenUrl(AboutProjectLinks.GITHUB_PAGES_PRIVACY_URL) },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Portal LGPD (Pages)")
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                }
                OutlinedButton(
                    onClick = { onOpenUrl(AboutProjectLinks.GITHUB_PRIVACY_MD_URL) },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("PRIVACY.md")
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                }
                OutlinedButton(
                    onClick = { onOpenUrl(AboutProjectLinks.GITHUB_SECURITY_MD_URL) },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("SECURITY.md")
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                }
                OutlinedButton(
                    onClick = { onOpenUrl(AboutProjectLinks.GITHUB_LICENSE_URL) },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Licença MIT")
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                }
                OutlinedButton(
                    onClick = { onOpenUrl(AboutProjectLinks.GITHUB_THIRD_PARTY_URL) },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Licenças de Terceiros")
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

@Composable
private fun LabeledDetailLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun openPrivacyExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Não foi possível abrir: $url", Toast.LENGTH_SHORT).show()
    }
}
