package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.example.localmodels.LocalModelSpec

@Composable
fun CustomLocalModelDialog(
    onDismiss: () -> Unit,
    onSaveAndOptionallyDownload: (
        displayName: String,
        ollamaTag: String,
        directDownloadUrl: String,
        sizeLabel: String,
        supportsAudio: Boolean,
        supportsVision: Boolean,
        supportsVideo: Boolean,
        downloadNow: Boolean
    ) -> Unit
) {
    var displayName by remember { mutableStateOf("") }
    var ollamaTag by remember { mutableStateOf("") }
    var directUrl by remember { mutableStateOf("") }
    var sizeLabel by remember { mutableStateOf("~1,5 GB") }
    var supportsAudio by remember { mutableStateOf(false) }
    var supportsVision by remember { mutableStateOf(false) }
    var supportsVideo by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Baixar Modelo Personalizado") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Informe a tag do Ollama (ex: deepseek-r1:1.5b, qwen2.5:3b, mistral:7b) ou uma URL HTTPS direta de arquivo .gguf/.litertlm.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Nome de exibição") },
                    placeholder = { Text("Ex: DeepSeek R1 1.5B") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ollamaTag,
                    onValueChange = { ollamaTag = it },
                    label = { Text("Tag Ollama (para baixar via Ollama)") },
                    placeholder = { Text("Ex: deepseek-r1:1.5b") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = directUrl,
                    onValueChange = { directUrl = it },
                    label = { Text("URL direta .gguf / .litertlm (opcional)") },
                    placeholder = { Text("https://huggingface.co/.../modelo.gguf") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sizeLabel,
                    onValueChange = { sizeLabel = it },
                    label = { Text("Tamanho estimado") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Entende Áudio / Voz", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = supportsAudio, onCheckedChange = { supportsAudio = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Entende Imagens / Visão", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = supportsVision, onCheckedChange = { supportsVision = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Entende Vídeo", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = supportsVideo, onCheckedChange = { supportsVideo = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveAndOptionallyDownload(
                        displayName,
                        ollamaTag,
                        directUrl,
                        sizeLabel,
                        supportsAudio,
                        supportsVision,
                        supportsVideo,
                        true
                    )
                },
                enabled = ollamaTag.isNotBlank() || directUrl.isNotBlank()
            ) {
                Text("Salvar e Baixar")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) { Text("Cancelar") }
                OutlinedButton(
                    onClick = {
                        onSaveAndOptionallyDownload(
                            displayName,
                            ollamaTag,
                            directUrl,
                            sizeLabel,
                            supportsAudio,
                            supportsVision,
                            supportsVideo,
                            false
                        )
                    },
                    enabled = displayName.isNotBlank() || ollamaTag.isNotBlank() || directUrl.isNotBlank()
                ) {
                    Text("Só Salvar")
                }
            }
        }
    )
}

@Composable
fun DirectWeightUrlDialog(
    model: LocalModelSpec,
    onDismiss: () -> Unit,
    onConfirmUrl: (String) -> Unit
) {
    var url by remember { mutableStateOf(model.directDownloadUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Baixar arquivo offline (${model.displayName})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Cole o link direto HTTPS do arquivo de pesos (.gguf, .task ou .litertlm) para salvar localmente no armazenamento privado do app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL HTTPS do arquivo de pesos") },
                    placeholder = { Text("https://huggingface.co/.../${model.id}.gguf") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmUrl(url) },
                enabled = url.isNotBlank()
            ) {
                Text("Baixar Offline")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun SetDownloadedModelDefaultDialog(
    model: LocalModelSpec,
    onSetDefaultAndSwitchToOllama: () -> Unit,
    onSetDefaultOnly: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Download concluído!") },
        text = {
            Text(
                "O modelo '${model.displayName}' (${model.ollamaTag}) foi baixado com sucesso. Deseja defini-lo como o modelo padrão do A.O.Jarvis agora?",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(onClick = onSetDefaultAndSwitchToOllama) {
                Text("Definir Padrão e Usar Local")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) { Text("Depois") }
                OutlinedButton(onClick = onSetDefaultOnly) { Text("Só Padrão") }
            }
        }
    )
}

@Composable
fun ConfirmDeleteLocalModelDialog(
    model: LocalModelSpec,
    freedSizeLabel: String,
    isInstalledInOllama: Boolean,
    hasOfflineFile: Boolean,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val whereLabel = buildList {
        if (isInstalledInOllama) add("servidor Ollama")
        if (hasOfflineFile) add("armazenamento offline do aparelho")
    }.joinToString(" e ")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Apagar ${model.displayName}?") },
        text = {
            Text(
                text = "Isso vai apagar o modelo (${model.ollamaTag}) do $whereLabel${if (freedSizeLabel.isNotBlank()) " e liberar cerca de $freedSizeLabel de espaço" else ""}. Você poderá baixá-lo novamente quando quiser.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Apagar e Liberar Espaço")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

