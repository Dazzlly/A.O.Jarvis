package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppThemeMode
import com.example.data.JarvisSettings
import com.example.data.RoutingMode
import com.example.engine.NetworkEngineState
import com.example.engine.OllamaHealthStatus
import com.example.localmodels.ActiveLocalModelDownload
import com.example.localmodels.DeviceRamSnapshot
import com.example.localmodels.DownloadedLocalModelFile
import com.example.localmodels.LocalModelCapability
import com.example.localmodels.LocalModelCatalog
import com.example.localmodels.LocalModelCatalogHelper
import com.example.localmodels.LocalModelSpec
import com.example.localmodels.LocalModelTier
import com.example.ui.theme.LocalAppThemeMode
import com.example.vision.ScreenShareState
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalModelsScreen(
    settings: JarvisSettings,
    networkState: NetworkEngineState,
    ollamaHealth: OllamaHealthStatus?,
    isProbingOllama: Boolean,
    customModels: List<LocalModelSpec>,
    downloadedFiles: List<DownloadedLocalModelFile>,
    activeDownload: ActiveLocalModelDownload?,
    pendingDefaultPrompt: LocalModelSpec?,
    statusBanner: String?,
    deviceRam: DeviceRamSnapshot,
    freeStorageBytes: Long,
    screenShareState: ScreenShareState,
    onDismissStatusBanner: () -> Unit,
    onDismissDefaultPrompt: () -> Unit,
    onUpdateRoutingMode: (RoutingMode) -> Unit,
    onUpdateOllamaConfig: (String, String) -> Unit,
    onUpdateTemperature: (Float) -> Unit,
    onProbeOllama: (String) -> Unit,
    onPullOllamaModel: (LocalModelSpec, String) -> Unit,
    onDownloadDirectModelFile: (LocalModelSpec, String?) -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteModelAndFreeSpace: (LocalModelSpec, String, String?, Long, Boolean) -> Unit,
    onAddCustomModel: (String, String, String, String, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onDeleteCustomModel: (String) -> Unit,
    onSetModelAsDefault: (LocalModelSpec, String, Boolean, String?) -> Unit,
    lastModelTestResult: com.example.engine.OllamaModelTestResult? = null,
    isTestingModel: Boolean = false,
    onTestSelectedModel: (String, String) -> Unit = { _, _ -> },
    onAutoDetectOllama: () -> Unit = {},
    onImportGgufIntoOllama: (LocalModelSpec, DownloadedLocalModelFile, String) -> Unit = { _, _, _ -> },
    onToggleAutoSpeak: (Boolean) -> Unit,
    onOpenTtsSettings: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeTheme = LocalAppThemeMode.current
    val borderColor = if (activeTheme == AppThemeMode.TRON) {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    var ollamaUrlDraft by remember { mutableStateOf(settings.ollamaBaseUrl) }
    var selectedFilter by rememberSaveable { mutableIntStateOf(0) } // 0=Todos, 1=Recomendados, 2=Pouca RAM, 3=Fortes, 4=Baixados, 5=Personalizados
    var showCustomDialog by remember { mutableStateOf(false) }
    var directUrlDialogModel by remember { mutableStateOf<LocalModelSpec?>(null) }
    var confirmDeleteTarget by remember {
        mutableStateOf<Triple<LocalModelSpec, com.example.engine.OllamaModelInfo?, DownloadedLocalModelFile?>?>(null)
    }

    LaunchedEffect(settings.ollamaBaseUrl) {
        ollamaUrlDraft = settings.ollamaBaseUrl
    }

    // Auto-probe Ollama once when entering the screen so installed models immediately switch to "Apagar"
    LaunchedEffect(Unit) {
        if (ollamaHealth == null && !isProbingOllama && settings.ollamaBaseUrl.isNotBlank()) {
            onProbeOllama(settings.ollamaBaseUrl)
        }
    }

    val allCatalogModels = remember(customModels) {
        LocalModelCatalog.BUILTIN_MODELS + customModels
    }
    val installedOllamaModels = remember(ollamaHealth) {
        ollamaHealth?.models.orEmpty()
    }
    val installedOllamaNames = remember(installedOllamaModels) {
        installedOllamaModels.map { it.name.lowercase() }.toSet()
    }
    val downloadedByModelId = remember(downloadedFiles) {
        downloadedFiles.associateBy { it.modelId }
    }

    val filteredModels = remember(allCatalogModels, selectedFilter, installedOllamaNames, downloadedByModelId) {
        when (selectedFilter) {
            1 -> allCatalogModels.filter { it.recommended }
            2 -> allCatalogModels.filter { it.tier == LocalModelTier.LOW_RAM_COMPACT || (it.recommended && it.approxSizeGb <= 2.0f) }
            3 -> allCatalogModels.filter { it.tier == LocalModelTier.HIGH_RAM_STRONG || (it.recommended && it.approxSizeGb > 2.0f) }
            4 -> allCatalogModels.filter { m ->
                m.id in downloadedByModelId ||
                    installedOllamaNames.any { LocalModelCatalogHelper.matchesActiveOllamaModel(m, it) }
            }
            5 -> customModels
            else -> allCatalogModels
        }
    }

    val totalOfflineBytes = remember(downloadedFiles) { downloadedFiles.sumOf { it.sizeBytes } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 820.dp)
            .testTag("local_models_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0A. Modelo no aparelho (offline de verdade, MediaPipe)
        item {
            OnDeviceModelCard()
        }

        // 0. Header with # Drawer Button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                        text = "Modelos Locais",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Ollama local/LAN, downloads offline e roteamento Cloud · Rede · Aparelho",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Hardware RAM & Active Default Model Pill
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Padrão Local: ${settings.ollamaModel.ifBlank { "não definido" }} · Modo: ${settings.routingMode.label}",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val freeSpaceLabel = if (freeStorageBytes > 0L) {
                            " · Espaço livre: ${LocalModelCatalogHelper.formatBytes(freeStorageBytes)}"
                        } else ""
                        val ramText = if (deviceRam.totalRamGb > 0f) {
                            String.format(
                                Locale.US,
                                "RAM: %.1f GB (%.1f GB livres) · Offline: %s%s",
                                deviceRam.totalRamGb,
                                deviceRam.availableRamGb,
                                LocalModelCatalogHelper.formatBytes(totalOfflineBytes),
                                freeSpaceLabel
                            )
                        } else {
                            "Offline: ${LocalModelCatalogHelper.formatBytes(totalOfflineBytes)}$freeSpaceLabel"
                        }
                        Text(
                            text = ramText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val activeModelIsInstalled = installedOllamaModels.any { installed ->
                            val cleanActive = settings.ollamaModel.trim().lowercase()
                            val cleanInst = installed.name.trim().lowercase()
                            cleanActive == cleanInst || cleanActive.removeSuffix(":latest") == cleanInst.removeSuffix(":latest")
                        }
                        val readinessLabel = when {
                            ollamaHealth?.isReachable != true -> "Status: Ollama offline ou não verificado"
                            activeModelIsInstalled && settings.routingMode == RoutingMode.OLLAMA -> "Status: Instalado e pronto em uso local!"
                            activeModelIsInstalled -> "Status: Instalado no Ollama (roteamento: ${settings.routingMode.label})"
                            else -> "Status: '${settings.ollamaModel}' ainda não baixado no Ollama"
                        }
                        Text(
                            text = readinessLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (activeModelIsInstalled && ollamaHealth?.isReachable == true) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // 1-Tap Verify Chosen Model & Auto-Detect Ollama Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onAutoDetectOllama,
                    enabled = !isProbingOllama,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("local_models_autodetect_button")
                ) {
                    Text("Auto-Detectar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = { onTestSelectedModel(ollamaUrlDraft, settings.ollamaModel) },
                    enabled = !isTestingModel && settings.ollamaModel.isNotBlank(),
                    modifier = Modifier
                        .weight(1.25f)
                        .testTag("local_models_test_selected_button")
                ) {
                    if (isTestingModel) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Testando…", maxLines = 1)
                    } else {
                        Text("Testar Modelo Ativo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            if (lastModelTestResult != null) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (lastModelTestResult.isSuccess) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_models_test_result_card")
                ) {
                    Text(
                        text = if (lastModelTestResult.isSuccess) {
                            val speed = if (lastModelTestResult.tokensPerSec > 0.0) {
                                String.format(Locale.US, " · %.1f tok/s", lastModelTestResult.tokensPerSec)
                            } else ""
                            "Teste OK (${lastModelTestResult.modelTag} · ${lastModelTestResult.latencyMs}ms$speed): \"${lastModelTestResult.replyPreview}\""
                        } else {
                            "Teste falhou (${lastModelTestResult.modelTag}): ${lastModelTestResult.errorMessage ?: "erro"}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        // Status feedback banner
        if (!statusBanner.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissStatusBanner) {
                            Text("OK")
                        }
                    }
                }
            }
        }

        // Active Download Progress Card
        if (activeDownload != null) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("active_model_download_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Baixando ${activeDownload.displayName} (${activeDownload.ollamaTag})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${activeDownload.method.label} · ${activeDownload.statusText}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = onCancelDownload) {
                                Icon(Icons.Rounded.Cancel, contentDescription = "Cancelar download")
                            }
                        }

                        if (activeDownload.progressFraction >= 0f) {
                            LinearProgressIndicator(
                                progress = { activeDownload.progressFraction },
                                modifier = Modifier.fillMaxWidth()
                            )
                            val pct = (activeDownload.progressFraction * 100f).toInt()
                            Text(
                                text = "$pct% (${LocalModelCatalogHelper.formatBytes(activeDownload.downloadedBytes)} / ${LocalModelCatalogHelper.formatBytes(activeDownload.totalBytes)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        // 1. Routing Target & Ollama Local/LAN Configuration Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("local_models_routing_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Roteamento & Servidor Ollama", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Alterne livremente entre Online/Cloud, Rede/LAN e Local/Offline",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Quick Execution Target Switcher
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = settings.routingMode == RoutingMode.AUTO,
                            onClick = { onUpdateRoutingMode(RoutingMode.AUTO) },
                            leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Automático") },
                            modifier = Modifier.testTag("local_route_auto")
                        )
                        FilterChip(
                            selected = settings.routingMode == RoutingMode.GEMINI,
                            onClick = { onUpdateRoutingMode(RoutingMode.GEMINI) },
                            leadingIcon = { Icon(Icons.Rounded.Cloud, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Online / Cloud") },
                            modifier = Modifier.testTag("local_route_cloud")
                        )
                        FilterChip(
                            selected = settings.routingMode == RoutingMode.EXTERNAL_API,
                            onClick = { onUpdateRoutingMode(RoutingMode.EXTERNAL_API) },
                            label = { Text("API Externa") }
                        )
                        FilterChip(
                            selected = settings.routingMode == RoutingMode.OLLAMA &&
                                !settings.ollamaBaseUrl.contains("127.0.0.1") &&
                                !settings.ollamaBaseUrl.contains("localhost"),
                            onClick = {
                                if (ollamaUrlDraft.contains("127.0.0.1") || ollamaUrlDraft.contains("localhost")) {
                                    ollamaUrlDraft = "http://192.168.1.100:11434"
                                    onUpdateOllamaConfig(ollamaUrlDraft, settings.ollamaModel)
                                }
                                onUpdateRoutingMode(RoutingMode.OLLAMA)
                            },
                            leadingIcon = { Icon(Icons.Rounded.Lan, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Rede / LAN") },
                            modifier = Modifier.testTag("local_route_lan")
                        )
                        FilterChip(
                            selected = settings.routingMode == RoutingMode.OLLAMA &&
                                (settings.ollamaBaseUrl.contains("127.0.0.1") || settings.ollamaBaseUrl.contains("localhost")),
                            onClick = {
                                ollamaUrlDraft = "http://127.0.0.1:11434"
                                onUpdateOllamaConfig(ollamaUrlDraft, settings.ollamaModel)
                                onUpdateRoutingMode(RoutingMode.OLLAMA)
                            },
                            leadingIcon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Local (Aparelho)") },
                            modifier = Modifier.testTag("local_route_device")
                        )
                        FilterChip(
                            selected = settings.routingMode == RoutingMode.OFFLINE,
                            onClick = { onUpdateRoutingMode(RoutingMode.OFFLINE) },
                            label = { Text("Offline Puro") }
                        )
                    }

                    OutlinedTextField(
                        value = ollamaUrlDraft,
                        onValueChange = { ollamaUrlDraft = it },
                        label = { Text("Endereço do servidor Ollama (Local ou LAN)") },
                        placeholder = { Text("http://127.0.0.1:11434 ou http://192.168.1.100:11434") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("local_models_ollama_url_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Local (127.0.0.1)" to "http://127.0.0.1:11434",
                            "LAN PC (192.168.1.100)" to "http://192.168.1.100:11434",
                            "Emulador (10.0.2.2)" to "http://10.0.2.2:11434"
                        ).forEach { (label, url) ->
                            AssistChip(
                                onClick = {
                                    ollamaUrlDraft = url
                                    onUpdateOllamaConfig(url, settings.ollamaModel)
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    // Temperature control for local inference
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text("Temperatura do Modelo", style = MaterialTheme.typography.labelLarge)
                        }
                        Text(
                            text = String.format(Locale.US, "%.2f", settings.temperature),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.temperature,
                        onValueChange = { onUpdateTemperature(it) },
                        valueRange = 0f..1.2f,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                onUpdateOllamaConfig(ollamaUrlDraft, settings.ollamaModel)
                                Toast.makeText(context, "Endereço Ollama salvo", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Salvar URL")
                        }
                        Button(
                            onClick = {
                                onUpdateOllamaConfig(ollamaUrlDraft, settings.ollamaModel)
                                onProbeOllama(ollamaUrlDraft)
                            },
                            enabled = !isProbingOllama,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("local_models_probe_ollama_button")
                        ) {
                            if (isProbingOllama) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Verificando…")
                            } else {
                                Text("Testar & Listar Modelos")
                            }
                        }
                    }

                    // Detected models already installed in Ollama
                    if (ollamaHealth != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (ollamaHealth.isReachable) {
                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (ollamaHealth.isReachable) {
                                        "Ollama conectado (${ollamaHealth.latencyMs}ms · ${ollamaHealth.models.size} modelo(s) instalado(s)) · Rede: ${networkState.transportLabel}"
                                    } else {
                                        "Ollama indisponível: ${ollamaHealth.errorMessage ?: "sem resposta"}"
                                    },
                                    style = MaterialTheme.typography.labelMedium
                                )
                                if (ollamaHealth.isReachable && ollamaHealth.models.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        ollamaHealth.models.forEach { installed ->
                                            val isDefault = installed.name.equals(settings.ollamaModel, ignoreCase = true)
                                            FilterChip(
                                                selected = isDefault,
                                                onClick = {
                                                    onUpdateOllamaConfig(ollamaUrlDraft, installed.name)
                                                    onUpdateRoutingMode(RoutingMode.OLLAMA)
                                                    Toast.makeText(context, "${installed.name} ativado como modelo local padrão", Toast.LENGTH_SHORT).show()
                                                },
                                                label = {
                                                    Text(
                                                        "${installed.name}${if (installed.sizeBytes > 0) " (${LocalModelCatalogHelper.formatBytes(installed.sizeBytes)})" else ""}",
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Downloadable Local / Offline Catalog Header + Custom Model CTA
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Catálogo de Modelos Offline", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Otimizados para celulares com pouca RAM + opções fortes e modelo personalizado",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { showCustomDialog = true },
                    modifier = Modifier.testTag("add_custom_local_model_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Personalizado")
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    0 to "Todos (${allCatalogModels.size})",
                    1 to "Recomendados",
                    2 to "Pouca RAM",
                    3 to "Acima de 2 GB",
                    4 to "Baixados",
                    5 to "Personalizados (${customModels.size})"
                ).forEach { (idx, label) ->
                    FilterChip(
                        selected = selectedFilter == idx,
                        onClick = { selectedFilter = idx },
                        label = { Text(label) },
                        modifier = Modifier.testTag("local_models_filter_$idx")
                    )
                }
            }
        }

        // Catalog Model Cards
        items(filteredModels.size, key = { filteredModels[it].id }) { index ->
            val model = filteredModels[index]
            val isDefault = LocalModelCatalogHelper.matchesActiveOllamaModel(model, settings.ollamaModel)
            val installedOllamaMatch = installedOllamaModels.firstOrNull {
                LocalModelCatalogHelper.matchesActiveOllamaModel(model, it.name)
            }
            val isInstalledInOllama = installedOllamaMatch != null
            val downloadedFile = downloadedByModelId[model.id]
            val isCompatible = LocalModelCatalogHelper.isRamCompatible(model, deviceRam.totalRamGb)
            val isThisModelDownloading = activeDownload?.modelId == model.id
            val thisDownloadProgress = if (isThisModelDownloading) activeDownload?.progressFraction ?: -1f else -1f

            LocalModelCatalogCard(
                model = model,
                isDefault = isDefault,
                isInstalledInOllama = isInstalledInOllama,
                installedOllamaSizeBytes = installedOllamaMatch?.sizeBytes ?: 0L,
                downloadedFile = downloadedFile,
                ramLabel = LocalModelCatalogHelper.ramCompatibilityLabel(model, deviceRam.totalRamGb),
                isRamCompatible = isCompatible,
                isDownloadBusy = activeDownload != null,
                isThisModelDownloading = isThisModelDownloading,
                thisDownloadProgress = thisDownloadProgress,
                borderColor = borderColor,
                onPullViaOllama = {
                    onUpdateOllamaConfig(ollamaUrlDraft, settings.ollamaModel)
                    onPullOllamaModel(model, ollamaUrlDraft)
                },
                onCancelDownload = onCancelDownload,
                onDownloadDirectFile = {
                    if (model.directDownloadUrl.isNotBlank()) {
                        onDownloadDirectModelFile(model, null)
                    } else {
                        directUrlDialogModel = model
                    }
                },
                onSetDefault = {
                    onSetModelAsDefault(model, ollamaUrlDraft, true, installedOllamaMatch?.name)
                    val msg = if (isInstalledInOllama) {
                        "${model.displayName} ativado e pronto para uso no Chat!"
                    } else if (downloadedFile != null) {
                        "${model.displayName} selecionado. Toque em 'Importar no Ollama' para executá-lo."
                    } else {
                        "${model.displayName} selecionado como padrão. Baixe no Ollama antes de conversar."
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                onImportGgufToOllama = {
                    if (downloadedFile != null) {
                        onUpdateOllamaConfig(ollamaUrlDraft, model.ollamaTag)
                        onImportGgufIntoOllama(model, downloadedFile, ollamaUrlDraft)
                    }
                },
                onRequestDelete = {
                    if (isInstalledInOllama || downloadedFile != null) {
                        confirmDeleteTarget = Triple(model, installedOllamaMatch, downloadedFile)
                    } else if (model.isCustom) {
                        onDeleteCustomModel(model.id)
                    }
                }
            )
        }

        // 3. "O que cada modelo entende & Experiência Live Offline" Card
        item {
            LiveOfflineExperienceGuideCard(
                autoSpeakEnabled = settings.autoSpeakResponses,
                isScreenSharing = screenShareState.isSharing,
                activeModelTag = settings.ollamaModel,
                borderColor = borderColor,
                onToggleAutoSpeak = onToggleAutoSpeak,
                onOpenTtsSettings = onOpenTtsSettings,
                onToggleScreenShare = onToggleScreenShare,
                onSwitchToCloud = {
                    onUpdateRoutingMode(RoutingMode.GEMINI)
                    Toast.makeText(context, "Roteamento alternado para Gemini Cloud", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    // Custom Model Add & Download Dialog
    if (showCustomDialog) {
        CustomLocalModelDialog(
            onDismiss = { showCustomDialog = false },
            onSaveAndOptionallyDownload = { name, tag, url, size, audio, vision, video, downloadNow ->
                onAddCustomModel(name, tag, url, size, audio, vision, video, downloadNow)
                showCustomDialog = false
            }
        )
    }

    // Direct GGUF / Weight URL prompt for catalog items without a preset URL
    val targetDirectModel = directUrlDialogModel
    if (targetDirectModel != null) {
        DirectWeightUrlDialog(
            model = targetDirectModel,
            onDismiss = { directUrlDialogModel = null },
            onConfirmUrl = { url ->
                onDownloadDirectModelFile(targetDirectModel, url)
                directUrlDialogModel = null
            }
        )
    }

    // Confirm Delete Model & Free Space Dialog
    val deleteTarget = confirmDeleteTarget
    if (deleteTarget != null) {
        val (targetModel, ollamaMatch, offlineFile) = deleteTarget
        val freedBytes = (ollamaMatch?.sizeBytes ?: 0L) + (offlineFile?.sizeBytes ?: 0L)
        val freedLabel = if (freedBytes > 0L) LocalModelCatalogHelper.formatBytes(freedBytes) else targetModel.sizeLabel
        ConfirmDeleteLocalModelDialog(
            model = targetModel,
            freedSizeLabel = freedLabel,
            isInstalledInOllama = ollamaMatch != null,
            hasOfflineFile = offlineFile != null,
            onConfirmDelete = {
                onDeleteModelAndFreeSpace(
                    targetModel,
                    ollamaUrlDraft,
                    ollamaMatch?.name,
                    ollamaMatch?.sizeBytes ?: 0L,
                    false
                )
                confirmDeleteTarget = null
            },
            onDismiss = { confirmDeleteTarget = null }
        )
    }

    // Post-Download Prompt: "Definir como Padrão?"
    if (pendingDefaultPrompt != null) {
        val exactMatch = installedOllamaModels.firstOrNull {
            LocalModelCatalogHelper.matchesActiveOllamaModel(pendingDefaultPrompt, it.name)
        }?.name
        SetDownloadedModelDefaultDialog(
            model = pendingDefaultPrompt,
            onSetDefaultAndSwitchToOllama = {
                onSetModelAsDefault(pendingDefaultPrompt, ollamaUrlDraft, true, exactMatch)
                onDismissDefaultPrompt()
            },
            onSetDefaultOnly = {
                onSetModelAsDefault(pendingDefaultPrompt, ollamaUrlDraft, false, exactMatch)
                onDismissDefaultPrompt()
            },
            onDismiss = onDismissDefaultPrompt
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalModelCatalogCard(
    model: LocalModelSpec,
    isDefault: Boolean,
    isInstalledInOllama: Boolean,
    installedOllamaSizeBytes: Long,
    downloadedFile: DownloadedLocalModelFile?,
    ramLabel: String,
    isRamCompatible: Boolean,
    isDownloadBusy: Boolean,
    isThisModelDownloading: Boolean,
    thisDownloadProgress: Float,
    borderColor: androidx.compose.ui.graphics.Color,
    onPullViaOllama: () -> Unit,
    onCancelDownload: () -> Unit,
    onDownloadDirectFile: () -> Unit,
    onSetDefault: () -> Unit,
    onImportGgufToOllama: () -> Unit = {},
    onRequestDelete: () -> Unit
) {
    val isDownloaded = isInstalledInOllama || downloadedFile != null
    val occupiedBytes = installedOllamaSizeBytes + (downloadedFile?.sizeBytes ?: 0L)
    val highlightBorder = when {
        isDefault -> MaterialTheme.colorScheme.primary
        model.recommended -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
        else -> borderColor
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (isDefault || model.recommended) 1.5.dp else 1.dp, highlightBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_model_card_${model.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = model.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (model.recommended) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "Recomendado",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                        if (isDefault) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "Padrão",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "${model.ollamaTag} · ${model.sizeLabel} · $ramLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isRamCompatible) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                    )
                }

                if (model.isCustom && !isDownloaded) {
                    IconButton(onClick = onRequestDelete) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Remover ${model.displayName} do catálogo",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Capability Badges (Áudio, Visão, Vídeo, Texto)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                model.capabilities.forEach { cap ->
                    val icon = when (cap) {
                        LocalModelCapability.AUDIO -> Icons.Rounded.GraphicEq
                        LocalModelCapability.VISION -> Icons.Rounded.Visibility
                        LocalModelCapability.VIDEO -> Icons.Rounded.Videocam
                        LocalModelCapability.TEXT -> Icons.Rounded.AutoAwesome
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (cap == LocalModelCapability.AUDIO || cap == LocalModelCapability.VISION) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(cap.label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                if (isInstalledInOllama) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = if (installedOllamaSizeBytes > 0L) {
                                "Instalado (${LocalModelCatalogHelper.formatBytes(installedOllamaSizeBytes)})"
                            } else {
                                "Instalado no Ollama"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (downloadedFile != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Offline (${LocalModelCatalogHelper.formatBytes(downloadedFile.sizeBytes)})",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Text(
                text = model.capabilityNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Primary Action Row: Baixar -> Cancelar (durante download) -> Apagar (após concluído!) + Usar Padrão
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    isThisModelDownloading -> {
                        OutlinedButton(
                            onClick = onCancelDownload,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cancel_local_model_${model.id}")
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            val pctText = if (thisDownloadProgress >= 0f) {
                                "Cancelar (${(thisDownloadProgress * 100f).toInt()}%)"
                            } else {
                                "Cancelar"
                            }
                            Text(pctText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    isDownloaded -> {
                        Button(
                            onClick = onRequestDelete,
                            enabled = !isDownloadBusy,
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("delete_local_model_${model.id}")
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            val deleteLabel = if (occupiedBytes > 0L) {
                                "Apagar (${LocalModelCatalogHelper.formatBytes(occupiedBytes)})"
                            } else {
                                "Apagar"
                            }
                            Text(deleteLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    else -> {
                        Button(
                            onClick = onPullViaOllama,
                            enabled = !isDownloadBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pull_ollama_model_${model.id}")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Baixar", maxLines = 1)
                        }
                    }
                }

                if (isDefault) {
                    FilledTonalButton(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.weight(0.95f)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Padrão Ativo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    OutlinedButton(
                        onClick = onSetDefault,
                        modifier = Modifier
                            .weight(0.95f)
                            .testTag("set_default_model_${model.id}")
                    ) {
                        Text("Usar Padrão", maxLines = 1)
                    }
                }
            }

            if (downloadedFile != null && !isInstalledInOllama) {
                FilledTonalButton(
                    onClick = onImportGgufToOllama,
                    enabled = !isDownloadBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_gguf_ollama_${model.id}")
                ) {
                    Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Importar peso .gguf no Ollama para usar")
                }
            }

            if (downloadedFile == null) {
                TextButton(
                    onClick = onDownloadDirectFile,
                    enabled = !isDownloadBusy,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Baixar peso offline (.gguf / URL)")
                }
            }
        }
    }
}

@Composable
private fun LiveOfflineExperienceGuideCard(
    autoSpeakEnabled: Boolean,
    isScreenSharing: Boolean,
    activeModelTag: String,
    borderColor: androidx.compose.ui.graphics.Color,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onOpenTtsSettings: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onSwitchToCloud: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_models_live_guide_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("O que cada modelo entende & Modo Live Offline", style = MaterialTheme.typography.titleMedium)

            Text(
                text = "• Gemma 3n E2B/E4B e Gemma 4 E2B/E4B (Recomendados): lidam com áudio, visão, texto e vídeo offline em tempo real — únicos da lista com entrada de voz nativa.\n" +
                    "• Qwen3.5 0.8B e 2B: leem imagens e vídeo ('olhar e responder'), mas sem entrada de áudio.\n" +
                    "• Moondream 2: especializado apenas em imagens.\n" +
                    "• Llama 3.2, Qwen3, SmolLM3, Gemma 3 1B, Gemma 2 2B e Phi-4 Mini: somente texto.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("O que o app A.O.Jarvis completa para uma experiência Live:", style = MaterialTheme.typography.titleSmall)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Voz falada de volta (TTS)", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "Modelos locais geram texto; o TTS nativo do Android lê as respostas em voz alta.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = autoSpeakEnabled, onCheckedChange = onToggleAutoSpeak)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenTtsSettings, modifier = Modifier.weight(1f)) {
                            Text("Vozes TTS")
                        }
                        OutlinedButton(onClick = onToggleScreenShare, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.ScreenShare, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isScreenSharing) "Parar Tela" else "Ler Tela")
                        }
                    }

                    Text(
                        text = "• Ler a tela: ao ativar 'Ler Tela', o app captura o frame e envia como imagem para modelos com visão (Gemma 3n/4, Qwen3.5, Moondream 2).\n" +
                            "• Controlar o celular e abrir apps: modelos locais não controlam o Android sozinhos, mas o motor offline nativo do A.O.Jarvis intercepta comandos de brilho, Wi-Fi, Bluetooth, lanterna, volume e apps automaticamente.\n" +
                            "• Qualidade (2B vs Cloud): modelos compactos (~2B) são ideais offline, mas não têm pesquisa na web e erram mais que o Gemini Cloud. Modelo ativo: ${activeModelTag.ifBlank { "—" }}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FilledTonalButton(
                        onClick = onSwitchToCloud,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Cloud, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Alternar para Gemini Cloud quando precisar de máxima qualidade")
                    }
                }
            }
        }
    }
}
