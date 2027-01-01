package com.example.ui.screens

import android.app.Activity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.BugReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Reportar bug direto no GitHub (DECIDIDO 6): print + texto + caminho da
 * tela. Mostra exatamente o que será enviado e só envia após confirmação.
 */
@Composable
fun BugReportCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var screenPath by remember { mutableStateOf(BugReport.currentScreenPath) }
    var token by remember { mutableStateOf("") }
    var includeScreenshot by remember { mutableStateOf(true) }
    var screenshot by remember { mutableStateOf<File?>(null) }
    var review by remember { mutableStateOf<BugReport.Draft?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Card(modifier = modifier.fillMaxWidth().testTag("bug_report_card")) {
        Column(Modifier.padding(16.dp)) {
            Text("Reportar bug", fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium)
            Text(
                "Cai direto como issue no GitHub (${BugReport.REPO}), com print, " +
                    "seu texto e o caminho da tela. Nada é enviado sem você revisar e confirmar.",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text("O que aconteceu?") },
                modifier = Modifier.fillMaxWidth().testTag("bug_report_text")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = screenPath, onValueChange = { screenPath = it },
                label = { Text("Caminho da tela") },
                modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(includeScreenshot, { includeScreenshot = it })
                Text("Incluir print da tela")
            }
            OutlinedTextField(
                value = token, onValueChange = { token = it },
                label = { Text("Token GitHub (opcional, não é salvo)") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Com token: cria a issue direto. Sem token: abre a página de nova " +
                    "issue já preenchida no navegador. O print fica em " +
                    "Pictures/A.O.Jarvis para anexar (a API do GitHub não anexa imagem).",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            Button(
                enabled = !busy,
                modifier = Modifier.testTag("bug_report_review_button"),
                onClick = {
                    val activity = context as? Activity
                    screenshot = if (includeScreenshot && activity != null) {
                        BugReport.captureScreenshot(activity)
                    } else null
                    review = BugReport.buildDraft(text, screenPath, screenshot)
                }
            ) { Text("Revisar antes de enviar") }
            status?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    review?.let { draft ->
        AlertDialog(
            onDismissRequest = { review = null },
            title = { Text("Enviar este report?") },
            text = {
                Column {
                    Text(draft.title, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(draft.body, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            val saved = draft.screenshotFile?.let {
                                withContext(Dispatchers.IO) {
                                    BugReport.saveScreenshotToPictures(context, it)
                                }
                            }
                            status = try {
                                if (token.isNotBlank()) {
                                    val url = withContext(Dispatchers.IO) {
                                        BugReport.createIssueWithToken(token.trim(), draft)
                                    }
                                    "Issue criada: $url" +
                                        (saved?.let { " · print em $it" } ?: "")
                                } else {
                                    BugReport.openPrefilledIssue(context, draft)
                                    "Página de nova issue aberta já preenchida." +
                                        (saved?.let { " Print em $it para anexar." } ?: "")
                                }
                            } catch (e: Exception) {
                                "Não enviou: ${e.message}"
                            }
                            busy = false
                            review = null
                        }
                    }
                ) { Text("Confirmar e enviar") }
            },
            dismissButton = {
                Row {
                    draft.screenshotFile?.let { file ->
                        OutlinedButton(onClick = { BugReport.shareScreenshot(context, file) }) {
                            Text("Compartilhar print")
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    TextButton(onClick = { review = null }) { Text("Cancelar") }
                }
            }
        )
    }
}
