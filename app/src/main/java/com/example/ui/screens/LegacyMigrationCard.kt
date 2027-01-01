package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.BuildConfig
import com.example.data.LegacyDataMigration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Importar dados da versão antiga (pacote legado do Google AI Studio).
 *
 * O app agora usa `com.dazzlly.aojarvis`; o histórico/configurações do
 * pacote antigo não vêm sozinhos. Caminhos: arquivo de backup (SAF, sem
 * root) ou leitura direta com root. Ver LegacyDataMigration.
 */
@Composable
fun LegacyMigrationCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val legacyInstalled = remember { LegacyDataMigration.isLegacyInstalled(context) }

    fun run(block: suspend () -> String) {
        if (busy) return
        busy = true
        status = null
        scope.launch {
            status = runCatching { block() }
                .getOrElse { "Falhou: ${it.message ?: it.javaClass.simpleName}" }
            busy = false
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            run {
                val json = LegacyDataMigration.buildBackupJson(context)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("não consegui abrir o arquivo para escrita")
                }
                "Backup exportado. Guarde esse arquivo: ele tem histórico, " +
                    "memórias e configurações (sem segredos do Keystore)."
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            run { LegacyDataMigration.importBackupFromUri(context, uri).message }
        }
    }

    Card(
        modifier = modifier.fillMaxWidth().testTag("legacy_migration_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (BuildConfig.LEGACY_EXPORT_MODE) {
                            "Exportar backup para o app novo"
                        } else {
                            "Importar dados da versão antiga"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (BuildConfig.LEGACY_EXPORT_MODE) {
                            "Esta é a última versão do pacote antigo " +
                                "(${LegacyDataMigration.LEGACY_PACKAGE}). Exporte o backup " +
                                "e importe no app novo (${LegacyDataMigration.CURRENT_PACKAGE})."
                        } else {
                            "Histórico, memórias e configurações do pacote antigo " +
                                "(${LegacyDataMigration.LEGACY_PACKAGE}) para este app " +
                                "(${LegacyDataMigration.CURRENT_PACKAGE})."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (legacyInstalled) {
                    "A versão antiga ainda está instalada neste aparelho. " +
                        "Sem root, o Android não deixa ler a pasta dela direto: " +
                        "exporte o backup nela (esta mesma tela) e importe o arquivo aqui. " +
                        "Com root liberado, o botão de leitura direta funciona."
                } else {
                    "A versão antiga não está instalada neste aparelho. " +
                        "Se você exportou um backup dela, importe o arquivo aqui."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Tokens e segredos cifrados com a chave do app antigo não migram " +
                    "(a chave não sai do Keystore) — esses precisam ser recadastrados.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))
            if (BuildConfig.LEGACY_EXPORT_MODE) {
                Button(
                    onClick = { exportLauncher.launch("aojarvis-backup-antigo.json") },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("legacy_export_file")
                ) {
                    Text("Exportar backup para o app novo")
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            Button(
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().testTag("legacy_import_file")
            ) {
                Text("Importar backup (arquivo)")
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    run { LegacyDataMigration.importFromLegacyPackage(context).message }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().testTag("legacy_import_direct")
            ) {
                Text("Tentar ler direto do app antigo (root)")
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { exportLauncher.launch("aojarvis-backup.json") },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().testTag("legacy_export_file")
            ) {
                Text("Exportar backup deste app")
            }

            if (busy) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Trabalhando…", style = MaterialTheme.typography.bodySmall)
                }
            }
            status?.let {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
