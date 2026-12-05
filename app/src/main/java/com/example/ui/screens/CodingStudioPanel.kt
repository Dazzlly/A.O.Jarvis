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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.coding.CodingEngineChoice
import com.example.coding.CodingSessionState
import com.example.coding.CodingStep
import com.example.coding.CodingStepKind
import com.example.coding.CodingWorkspaceMode
import com.example.coding.ProposedFilePatch

@Composable
fun CodingStudioPanel(
    state: CodingSessionState,
    activeExternalProviderLabel: String?,
    githubRepo: String,
    hasGitHubToken: Boolean,
    onSetWorkspaceMode: (CodingWorkspaceMode) -> Unit,
    onSetEngineChoice: (CodingEngineChoice) -> Unit,
    onSetAutoApply: (Boolean) -> Unit,
    onSelectProject: (String) -> Unit,
    onOpenLocalFile: (String) -> Unit,
    onCreateLocalFile: (String, String) -> Unit,
    onRefreshGitHubFiles: () -> Unit,
    onRunTask: (String) -> Unit,
    onApplyLocalPatches: () -> Unit,
    onUndoLocalApply: () -> Unit,
    onPublishGitHubPr: (String) -> Unit,
    onClearSession: () -> Unit,
    onOpenGitHubUrl: (String) -> Result<String>,
    onGoToEnginesConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    var taskDraft by rememberSaveable { mutableStateOf("") }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showFilePreview by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("coding_studio_panel"),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Workspace & Engine selector card
        item(key = "coding_header_card") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Jarvis Code Studio", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Modo autônomo estilo ClaudeCode & Codex com diffs unificados",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (state.steps.isNotEmpty() || state.pendingPatches.isNotEmpty()) {
                            TextButton(onClick = onClearSession) { Text("Limpar") }
                        }
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        CodingWorkspaceMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = state.workspaceMode == mode,
                                onClick = { onSetWorkspaceMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, CodingWorkspaceMode.entries.size),
                                label = { Text(mode.label, maxLines = 1) }
                            )
                        }
                    }

                    // Engine selector chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CodingEngineChoice.entries.forEach { choice ->
                            val label = if (choice == CodingEngineChoice.ACTIVE_EXTERNAL && !activeExternalProviderLabel.isNullOrBlank()) {
                                activeExternalProviderLabel
                            } else {
                                choice.label
                            }
                            FilterChip(
                                selected = state.engineChoice == choice,
                                onClick = { onSetEngineChoice(choice) },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }

                    if (state.workspaceMode == CodingWorkspaceMode.LOCAL) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "${state.projectName} · ${state.files.size} arquivo(s)",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Auto-aplicar", style = MaterialTheme.typography.labelSmall)
                                Spacer(modifier = Modifier.width(6.dp))
                                Switch(
                                    checked = state.autoApply,
                                    onCheckedChange = onSetAutoApply
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AssistChip(
                                onClick = { showNewFileDialog = true },
                                leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                label = { Text("Arquivo") }
                            )
                            state.files.forEach { path ->
                                FilterChip(
                                    selected = state.selectedFilePath == path,
                                    onClick = {
                                        onOpenLocalFile(path)
                                        showFilePreview = true
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                    label = { Text(path, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = githubRepo.ifBlank { "Repositório não configurado" },
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = if (hasGitHubToken) "${state.files.size} arquivo(s) mapeados" else "Salve seu GitHub Token em Auto-Dev / Motores",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (githubRepo.isBlank()) {
                                TextButton(onClick = onGoToEnginesConfig) { Text("Configurar") }
                            } else {
                                IconButton(onClick = onRefreshGitHubFiles) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Sincronizar arquivos do GitHub")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Prompt composer card
        item(key = "coding_prompt_card") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = taskDraft,
                        onValueChange = { taskDraft = it },
                        label = { Text("Descreva a tarefa de programação") },
                        placeholder = { Text("ex: Crie um módulo de cache LRU em Kotlin com testes unitários") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("coding_task_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Refatorar & melhorar código",
                            "Adicionar testes unitários",
                            "Encontrar e corrigir bugs"
                        ).forEach { quick ->
                            AssistChip(
                                onClick = { taskDraft = quick },
                                label = { Text(quick, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onRunTask(taskDraft) },
                            enabled = taskDraft.isNotBlank() && !state.isRunning,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("run_coding_agent_button")
                        ) {
                            if (state.isRunning) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(state.activeStatus, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Executar Agente Code")
                            }
                        }

                        if (state.canUndoLastApply && state.workspaceMode == CodingWorkspaceMode.LOCAL) {
                            OutlinedButton(
                                onClick = onUndoLocalApply,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Desfazer última aplicação")
                            }
                        }
                    }
                }
            }
        }

        // Error or PR link banner
        if (!state.errorMessage.isNullOrBlank()) {
            item(key = "coding_error") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        if (!state.lastPrUrl.isNullOrBlank()) {
            item(key = "coding_pr_created") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pull Request criado!", style = MaterialTheme.typography.titleSmall)
                            Text(state.lastPrUrl, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(onClick = { onOpenGitHubUrl(state.lastPrUrl) }) {
                            Text("Abrir PR")
                        }
                    }
                }
            }
        }

        // Pending Diffs section
        if (state.pendingPatches.isNotEmpty()) {
            item(key = "coding_patches_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Diffs Propostos (${state.pendingPatches.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (state.workspaceMode == CodingWorkspaceMode.LOCAL) {
                        Button(
                            onClick = onApplyLocalPatches,
                            enabled = state.pendingPatches.any { !it.applied },
                            modifier = Modifier.testTag("apply_coding_patches_button")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.pendingPatches.all { it.applied }) "Aplicado" else "Aplicar Diffs")
                        }
                    } else {
                        Button(
                            onClick = { onPublishGitHubPr(taskDraft.ifBlank { "Atualização Jarvis Code" }) },
                            enabled = !state.isRunning && state.pendingPatches.any { !it.applied }
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Abrir PR no GitHub")
                        }
                    }
                }
            }

            items(state.pendingPatches, key = { "patch_${it.path}" }) { patch ->
                UnifiedDiffPatchCard(patch = patch)
            }
        }

        // Agent execution timeline
        if (state.steps.isNotEmpty()) {
            item(key = "coding_steps_header") {
                Text(
                    text = "Linha do Tempo do Agente",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(state.steps, key = { it.id }) { step ->
                CodingStepRow(step = step)
            }
        }
    }

    if (showNewFileDialog) {
        CreateWorkspaceFileDialog(
            onDismiss = { showNewFileDialog = false },
            onCreate = { path, content ->
                onCreateLocalFile(path, content)
                showNewFileDialog = false
            }
        )
    }

    if (showFilePreview && state.selectedFilePath != null) {
        AlertDialog(
            onDismissRequest = { showFilePreview = false },
            title = { Text(state.selectedFilePath) },
            text = {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.selectedFileContent.ifBlank { "(arquivo vazio)" },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showFilePreview = false }) { Text("Fechar") }
            }
        )
    }
}

@Composable
private fun UnifiedDiffPatchCard(patch: ProposedFilePatch) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.dp,
            if (patch.applied) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = patch.path,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "+${patch.addedLines} / -${patch.removedLines}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (patch.summary.isNotBlank()) {
                Text(
                    text = patch.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    patch.unifiedDiff.lines().take(48).forEach { line ->
                        val color = when {
                            line.startsWith("+") && !line.startsWith("+++") -> MaterialTheme.colorScheme.tertiary
                            line.startsWith("-") && !line.startsWith("---") -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Text(
                            text = line,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = color
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodingStepRow(step: CodingStep) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val badge = when (step.kind) {
                CodingStepKind.THINKING -> "PLAN"
                CodingStepKind.TOOL_CALL -> "TOOL"
                CodingStepKind.TOOL_RESULT -> "OUT"
                CodingStepKind.DIFF_PROPOSED -> "DIFF"
                CodingStepKind.APPLIED -> "OK"
                CodingStepKind.COMPLETED -> "DONE"
                CodingStepKind.ERROR -> "ERR"
            }
            Surface(
                color = if (step.kind == CodingStepKind.ERROR) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(step.title, style = MaterialTheme.typography.labelLarge)
                if (step.detail.isNotBlank()) {
                    Text(
                        text = step.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateWorkspaceFileDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit
) {
    var path by remember { mutableStateOf("src/Helper.kt") }
    var content by remember { mutableStateOf("// Novo arquivo\n") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Novo Arquivo no Workspace") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    label = { Text("Caminho relativo (ex: app/Utils.kt)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Conteúdo inicial") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(path, content) },
                enabled = path.isNotBlank()
            ) { Text("Criar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
