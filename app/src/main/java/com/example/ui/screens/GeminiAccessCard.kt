package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.cloud.FirebaseToggle
import com.example.cloud.GeminiAccess
import com.example.cloud.GeminiAccessMode
import com.example.core.SecureTokenStore

/**
 * Chave Gemini própria + seletor de via (decisão do Lucas, ponto 10).
 * A chave fica no cofre do Android Keystore (SecureTokenStore), nunca em
 * texto puro. Com Firebase ligado, ele opta entre a chave dele e a via
 * Firebase com Google; com Firebase desligado, vale a chave dele.
 */
@Composable
fun GeminiAccessCard(
    modifier: Modifier = Modifier,
    onKeyChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember { SecureTokenStore(context) }
    var hasKey by remember { mutableStateOf(store.hasGeminiApiKey()) }
    var draft by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(GeminiAccess.preferredMode(context)) }
    val firebaseEnabled = remember { FirebaseToggle.isEnabled(context) }
    var status by remember { mutableStateOf<String?>(null) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chave Gemini (minha chave)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (hasKey) {
                            "Chave cadastrada no cofre do aparelho. O Gemini funciona " +
                                "direto pela API do Google, mesmo com o Firebase desligado."
                        } else {
                            "Cadastre sua chave da API do Google para usar o Gemini " +
                                "sem depender do Firebase."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text(if (hasKey) "Nova chave Gemini" else "Chave Gemini") },
                placeholder = { Text("AIza...") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gemini_api_key_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                Button(
                    onClick = {
                        if (draft.isBlank()) {
                            status = "Cole a chave antes de salvar."
                        } else if (store.saveGeminiApiKey(draft)) {
                            hasKey = true
                            draft = ""
                            status = "Chave salva no cofre do aparelho."
                            onKeyChanged()
                        } else {
                            status = "Não consegui salvar a chave no cofre."
                        }
                    },
                    modifier = Modifier.testTag("gemini_api_key_save")
                ) { Text("Salvar chave") }
                if (hasKey) {
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            store.clearGeminiApiKey()
                            hasKey = false
                            status = "Chave removida."
                            onKeyChanged()
                        },
                        modifier = Modifier.testTag("gemini_api_key_remove")
                    ) { Text("Remover") }
                }
            }
            status?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Via do Gemini" + if (firebaseEnabled) "" else " (Firebase desligado: vale a sua chave)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            GeminiAccessMode.entries.forEach { option ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gemini_access_${option.name.lowercase()}")
                ) {
                    RadioButton(
                        selected = mode == option,
                        enabled = firebaseEnabled,
                        onClick = {
                            mode = option
                            GeminiAccess.setPreferredMode(context, option)
                        }
                    )
                    Column {
                        Text(option.label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = when (option) {
                                GeminiAccessMode.OWN_API_KEY ->
                                    "Direto na API do Google com a sua chave."
                                GeminiAccessMode.FIREBASE ->
                                    "Firebase AI Logic com a conta Google (exige Firebase ligado)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Text(
                text = "Isso é só sobre a chave do Google. As outras APIs " +
                    "(Claude, OpenAI, DeepSeek, Groq etc.) funcionam normalmente.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
