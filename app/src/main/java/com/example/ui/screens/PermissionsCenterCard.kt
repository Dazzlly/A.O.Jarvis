package com.example.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.FullPermissionsCatalog
import com.example.core.PermissionGroup
import com.example.core.SpecialAccessAction

/**
 * Central de Permissões: as 3 listas do Android (Acesso especial, Gestão de
 * permissões e Outras permissões) com estado real e botão para conceder cada
 * uma — runtime em lote ou tela própria do sistema para acesso especial.
 */
@Composable
fun PermissionsCenterCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    val items = remember(refreshTick) { FullPermissionsCatalog.snapshot(context) }
    val grantedCount = items.count { it.isGranted }

    val runtimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTick++ }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Central de Permissões",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$grantedCount de ${items.size} acessos concedidos · acesso especial, runtime e outras",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { refreshTick++ },
                    modifier = Modifier.testTag("permissions_refresh")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Atualizar estado das permissões"
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    val missing = FullPermissionsCatalog.missingRuntimePermissions(context)
                    if (missing.isEmpty()) {
                        Toast.makeText(context, "Todas as permissões runtime já concedidas.", Toast.LENGTH_SHORT).show()
                    } else {
                        runtimeLauncher.launch(missing)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("permissions_request_all_runtime")
            ) {
                Text("Conceder todas as permissões runtime")
            }

            PermissionGroup.entries.forEach { group ->
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = group.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                items.filter { it.group == group }.forEach { item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (item.isGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                            contentDescription = if (item.isGranted) "Concedida" else "Não concedida",
                            tint = if (item.isGranted) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = item.title, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = item.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!item.isGranted && item.unavailableReason != null) {
                                Text(
                                    text = "Não concedível neste aparelho — ${item.unavailableReason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        // Botão só quando há ação real que funciona; permissão
                        // não concedível mostra a explicação, sem erro.
                        if (!item.isGranted && item.unavailableReason == null) {
                            OutlinedButton(
                                onClick = {
                                    when {
                                        item.specialAction == SpecialAccessAction.OPEN_EXTERNAL_APP -> {
                                            val pkg = item.externalPackage
                                            val intent = pkg?.let {
                                                FullPermissionsCatalog.externalAppIntent(context, it)
                                            }
                                            if (intent != null) {
                                                runCatching { context.startActivity(intent) }
                                            } else {
                                                Toast.makeText(
                                                    context,
                                                    "App dono da permissão não instalado neste aparelho.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                        item.specialAction != SpecialAccessAction.NONE -> {
                                            val intent = FullPermissionsCatalog
                                                .specialAccessIntent(context, item.specialAction)
                                            if (intent != null) {
                                                runCatching { context.startActivity(intent) }
                                                    .onFailure {
                                                        Toast.makeText(
                                                            context,
                                                            "Tela não disponível neste aparelho.",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                            } else if (item.specialAction == SpecialAccessAction.HEALTH_CONNECT) {
                                                Toast.makeText(
                                                    context,
                                                    "Health Connect não disponível neste aparelho. " +
                                                        "Instale/ative o Health Connect para conceder saúde.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                        item.runtimePermissions.isNotEmpty() ->
                                            runtimeLauncher.launch(item.runtimePermissions.toTypedArray())
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("permission_grant_${item.id}")
                            ) {
                                Text(item.actionLabel ?: "Conceder")
                            }
                        }
                    }
                }
            }
        }
    }
}
