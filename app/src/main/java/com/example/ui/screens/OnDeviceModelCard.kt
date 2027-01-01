package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.localmodels.OnDeviceDownloadState
import com.example.localmodels.OnDeviceEngineState
import com.example.localmodels.OnDeviceModelCatalog
import com.example.localmodels.OnDeviceModelEngine
import com.example.voice.JarvisRuntimeCoordinator
import kotlinx.coroutines.launch

/**
 * Modelo no aparelho: baixar, carregar e testar o LLM offline que roda
 * 100% no celular (MediaPipe), sem depender de Ollama/PC.
 */
@Composable
fun OnDeviceModelCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember(context) {
        JarvisRuntimeCoordinator.getInstance(context.applicationContext).onDeviceModelEngine
    }
    val state by engine.state.collectAsState()
    var hfToken by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("") }
    var downloadStatus by remember { mutableStateOf<String?>(null) }
    var downloadFraction by remember { mutableStateOf(-1f) }
    var testPrompt by remember { mutableStateOf("Diga olá e se apresente em uma frase.") }
    var testAnswer by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.PhoneAndroid,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Modelo no aparelho (offline de verdade)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when (val current = state) {
                            OnDeviceEngineState.NoModel -> "Nenhum modelo baixado ainda."
                            is OnDeviceEngineState.ModelReady -> "Baixado: ${current.spec.displayName}. Toque em Carregar."
                            is OnDeviceEngineState.Loading -> "Carregando ${current.spec.displayName}…"
                            is OnDeviceEngineState.Loaded -> "Carregado e pronto: ${current.spec.displayName}."
                            is OnDeviceEngineState.Error -> current.message
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            // Escolha do modo offline: só o aparelho (padrão) ou LAN pelo PC
            val settingsDataStore = remember(context) {
                JarvisRuntimeCoordinator.getInstance(context.applicationContext).settingsDataStore
            }
            val settings by settingsDataStore.settingsFlow.collectAsState(
                initial = com.example.data.JarvisSettings()
            )
            Text(
                text = "Modo offline",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            com.example.data.OfflineMode.entries.forEach { mode ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.RadioButton(
                        selected = settings.offlineMode == mode,
                        onClick = { scope.launch { settingsDataStore.updateOfflineMode(mode) } },
                        modifier = Modifier.testTag("offline_mode_${mode.name.lowercase()}")
                    )
                    Column {
                        Text(text = mode.label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = mode.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = hfToken,
                onValueChange = { hfToken = it },
                label = { Text("Token Hugging Face (opcional, p/ modelo gated)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ondevice_hf_token")
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = customUrl,
                onValueChange = { customUrl = it },
                label = { Text("URL própria de arquivo .task (opcional)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ondevice_custom_url")
            )

            OnDeviceModelCatalog.MODELS.forEach { spec ->
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "${spec.displayName} · ${spec.approxSizeLabel} · RAM ${spec.minRamGb} GB+",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = spec.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row {
                    if (!engine.isDownloaded(spec)) {
                        Button(
                            enabled = !busy,
                            onClick = {
                                busy = true
                                downloadStatus = "Baixando ${spec.displayName}…"
                                scope.launch {
                                    engine.download(
                                        spec = spec,
                                        customUrl = customUrl.trim(),
                                        bearerToken = hfToken.trim()
                                    ).collect { download ->
                                        when (download) {
                                            is OnDeviceDownloadState.Progress -> {
                                                downloadFraction = download.fraction
                                                downloadStatus =
                                                    "Baixando ${spec.displayName}: " +
                                                        "${download.downloadedBytes / 1_000_000} MB" +
                                                        if (download.totalBytes > 0) {
                                                            " de ${download.totalBytes / 1_000_000} MB"
                                                        } else ""
                                            }
                                            is OnDeviceDownloadState.Completed -> {
                                                downloadStatus = "Download concluído: ${spec.displayName}."
                                                downloadFraction = -1f
                                                busy = false
                                            }
                                            is OnDeviceDownloadState.Failed -> {
                                                downloadStatus = download.message
                                                downloadFraction = -1f
                                                busy = false
                                            }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.testTag("ondevice_download_${spec.id}")
                        ) { Text("Baixar") }
                    } else {
                        Button(
                            enabled = !busy,
                            onClick = {
                                busy = true
                                scope.launch {
                                    val result = engine.load(spec)
                                    busy = false
                                    Toast.makeText(
                                        context,
                                        result.fold(
                                            onSuccess = { "Modelo carregado: ${spec.displayName}" },
                                            onFailure = { it.message ?: "Falha ao carregar." }
                                        ),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            modifier = Modifier.testTag("ondevice_load_${spec.id}")
                        ) { Text("Carregar") }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            enabled = !busy,
                            onClick = {
                                engine.deleteModel(spec)
                                Toast.makeText(context, "Modelo apagado.", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.testTag("ondevice_delete_${spec.id}")
                        ) { Text("Apagar") }
                    }
                }
            }

            downloadStatus?.let { status ->
                Spacer(modifier = Modifier.height(10.dp))
                Text(text = status, style = MaterialTheme.typography.bodySmall)
                if (downloadFraction >= 0f) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { downloadFraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = testPrompt,
                onValueChange = { testPrompt = it },
                label = { Text("Teste offline") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ondevice_test_prompt")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                enabled = !busy,
                onClick = {
                    busy = true
                    testAnswer = "Gerando offline…"
                    scope.launch {
                        val result = engine.generate(testPrompt)
                        busy = false
                        testAnswer = result.fold(
                            onSuccess = { it.ifBlank { "(resposta vazia do modelo)" } },
                            onFailure = { it.message ?: "Falha na geração offline." }
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ondevice_test_generate")
            ) { Text("Perguntar ao modelo offline") }
            testAnswer?.let { answer ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = answer, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "No modo de roteamento Somente Offline, o Jarvis usa este modelo quando ele estiver baixado. " +
                    "O Ollama (PC/LAN) continua disponível como opção separada abaixo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
