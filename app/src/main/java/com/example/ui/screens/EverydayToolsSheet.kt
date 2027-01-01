package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.DocumentAnalysisMode
import com.example.ui.EverydayToolsUiState

enum class EverydayToolTab(val label: String) {
    DOCUMENTS("Documentos"),
    DEEP_RESEARCH("Pesquisa Profunda"),
    MAPS("Mapas & Locais"),
    DECIDE("Decidir & Pontuar"),
    SEMANTIC_SEARCH("Busca Semântica")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EverydayToolsSheet(
    state: EverydayToolsUiState,
    initialTab: EverydayToolTab = EverydayToolTab.DOCUMENTS,
    onDismiss: () -> Unit,
    onPickDocument: () -> Unit,
    onClearDocument: () -> Unit,
    onAnalyzeDocument: (DocumentAnalysisMode, String) -> Unit,
    onRunDeepResearch: (String) -> Unit,
    onCancelDeepResearch: () -> Unit,
    onSearchPlaces: (String) -> Unit,
    onOpenMapsPlace: (String) -> Unit,
    onEvaluateDecision: (scenario: String, criteria: String, useDeepModel: Boolean) -> Unit,
    onRunSemanticSearch: (query: String, scopeIndex: Int, customText: String) -> Unit,
    onSendToChat: (title: String, body: String) -> Unit,
    onSpeakText: (String) -> Unit,
    onOpenLiveTranslator: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }

    var docQuestion by rememberSaveable { mutableStateOf("") }
    var researchTopic by rememberSaveable { mutableStateOf("") }
    var mapsQuery by rememberSaveable { mutableStateOf("") }
    var decisionScenario by rememberSaveable { mutableStateOf("") }
    var decisionCriteria by rememberSaveable { mutableStateOf("") }
    var decisionDeepModel by rememberSaveable { mutableStateOf(false) }
    var semanticQuery by rememberSaveable { mutableStateOf("") }
    var semanticScope by rememberSaveable { mutableIntStateOf(0) }
    var semanticCustomList by rememberSaveable { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Inteligência Cotidiana", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Documentos, Pesquisa Profunda, Mapas, Decisões e Busca Semântica",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AssistChip(
                    onClick = {
                        onDismiss()
                        onOpenLiveTranslator()
                    },
                    leadingIcon = { Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Tradutor Live") },
                    modifier = Modifier.testTag("everyday_open_live_translator_chip")
                )
            }

            // Tab chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EverydayToolTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        EverydayToolTab.DOCUMENTS -> Icons.Rounded.Description
                        EverydayToolTab.DEEP_RESEARCH -> Icons.Rounded.TravelExplore
                        EverydayToolTab.MAPS -> Icons.Rounded.Map
                        EverydayToolTab.DECIDE -> Icons.Rounded.FactCheck
                        EverydayToolTab.SEMANTIC_SEARCH -> Icons.Rounded.Search
                    }
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("everyday_tab_${tab.name.lowercase()}")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when (selectedTab) {
                EverydayToolTab.DOCUMENTS -> DocumentsToolPanel(
                    state = state,
                    question = docQuestion,
                    onQuestionChange = { docQuestion = it },
                    onPickDocument = onPickDocument,
                    onClearDocument = onClearDocument,
                    onAnalyze = onAnalyzeDocument,
                    onSendToChat = { title, body ->
                        onSendToChat(title, body)
                        Toast.makeText(context, "Análise enviada ao chat!", Toast.LENGTH_SHORT).show()
                    },
                    onSpeak = onSpeakText
                )

                EverydayToolTab.DEEP_RESEARCH -> DeepResearchToolPanel(
                    state = state,
                    topic = researchTopic,
                    onTopicChange = { researchTopic = it },
                    onRun = { onRunDeepResearch(researchTopic) },
                    onCancel = onCancelDeepResearch,
                    onOpenUrl = { url ->
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }.onFailure {
                            Toast.makeText(context, "Não foi possível abrir o link.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onSendToChat = { title, body ->
                        onSendToChat(title, body)
                        Toast.makeText(context, "Relatório enviado ao chat!", Toast.LENGTH_SHORT).show()
                    },
                    onSpeak = onSpeakText
                )

                EverydayToolTab.MAPS -> MapsGroundingToolPanel(
                    state = state,
                    query = mapsQuery,
                    onQueryChange = { mapsQuery = it },
                    onSearch = { onSearchPlaces(mapsQuery) },
                    onOpenMaps = onOpenMapsPlace,
                    onSendToChat = { title, body ->
                        onSendToChat(title, body)
                        Toast.makeText(context, "Locais enviados ao chat!", Toast.LENGTH_SHORT).show()
                    },
                    onSpeak = onSpeakText
                )

                EverydayToolTab.DECIDE -> DecideAndScoreToolPanel(
                    state = state,
                    scenario = decisionScenario,
                    criteria = decisionCriteria,
                    useDeepModel = decisionDeepModel,
                    onScenarioChange = { decisionScenario = it },
                    onCriteriaChange = { decisionCriteria = it },
                    onDeepModelChange = { decisionDeepModel = it },
                    onEvaluate = { onEvaluateDecision(decisionScenario, decisionCriteria, decisionDeepModel) },
                    onSendToChat = { title, body ->
                        onSendToChat(title, body)
                        Toast.makeText(context, "Avaliação enviada ao chat!", Toast.LENGTH_SHORT).show()
                    },
                    onSpeak = onSpeakText
                )

                EverydayToolTab.SEMANTIC_SEARCH -> SemanticSearchToolPanel(
                    state = state,
                    query = semanticQuery,
                    scopeIndex = semanticScope,
                    customListText = semanticCustomList,
                    onQueryChange = { semanticQuery = it },
                    onScopeChange = { semanticScope = it },
                    onCustomListChange = { semanticCustomList = it },
                    onSearch = { onRunSemanticSearch(semanticQuery, semanticScope, semanticCustomList) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocumentsToolPanel(
    state: EverydayToolsUiState,
    question: String,
    onQuestionChange: (String) -> Unit,
    onPickDocument: () -> Unit,
    onClearDocument: () -> Unit,
    onAnalyze: (DocumentAnalysisMode, String) -> Unit,
    onSendToChat: (String, String) -> Unit,
    onSpeak: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Anexe PDF, Word (.docx), Excel (.xlsx), PowerPoint (.pptx), CSV ou TXT para resumir, extrair dados ou fazer perguntas.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        val doc = state.attachedDocument
        if (doc == null) {
            Button(
                onClick = onPickDocument,
                enabled = !state.isLoadingDocument,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("everyday_pick_document_button")
            ) {
                if (state.isLoadingDocument) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Lendo documento…")
                } else {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Selecionar PDF, Word, Excel ou PowerPoint")
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(doc.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(doc.summarySubtitle(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onPickDocument) { Text("Trocar") }
                    IconButton(onClick = onClearDocument) {
                        Icon(Icons.Rounded.Close, contentDescription = "Remover documento")
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    DocumentAnalysisMode.SUMMARY,
                    DocumentAnalysisMode.KEY_POINTS,
                    DocumentAnalysisMode.EXTRACT_DATA
                ).forEach { mode ->
                    FilledTonalButton(
                        onClick = { onAnalyze(mode, question) },
                        enabled = !state.isAnalyzingDocument,
                        modifier = Modifier.testTag("everyday_doc_action_${mode.name.lowercase()}")
                    ) {
                        Text(mode.label)
                    }
                }
            }

            OutlinedTextField(
                value = question,
                onValueChange = onQuestionChange,
                label = { Text("Pergunta específica sobre o arquivo (opcional)") },
                placeholder = { Text("Ex: Quais são os valores totais ou cláusulas críticas?") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("everyday_doc_question_input")
            )

            Button(
                onClick = { onAnalyze(DocumentAnalysisMode.CUSTOM_QA, question) },
                enabled = !state.isAnalyzingDocument && question.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("everyday_doc_ask_button")
            ) {
                if (state.isAnalyzingDocument) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Analisando documento…")
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Perguntar ao Documento")
                }
            }
        }

        if (!state.documentError.isNullOrBlank()) {
            ErrorBannerCard(state.documentError)
        }

        val res = state.documentResult
        if (res != null && res.isSuccess) {
            ResultCard(
                title = "Análise: ${res.documentName}",
                subtitle = "${res.modelUsed} · ${res.latencyMs}ms",
                body = res.answerText,
                onSendToChat = { onSendToChat("📄 Análise de ${res.documentName}", res.answerText) },
                onSpeak = { onSpeak(res.answerText) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeepResearchToolPanel(
    state: EverydayToolsUiState,
    topic: String,
    onTopicChange: (String) -> Unit,
    onRun: () -> Unit,
    onCancel: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onSendToChat: (String, String) -> Unit,
    onSpeak: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Pesquisa autônoma em múltiplas etapas: planeja subconsultas, busca na web, lê fontes reais e sintetiza um relatório citado.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = topic,
            onValueChange = onTopicChange,
            label = { Text("Tema ou pergunta complexa") },
            placeholder = { Text("Ex: Comparativo de carros elétricos no Brasil em 2026") },
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("everyday_research_topic_input")
        )

        if (state.isRunningResearch) {
            val prog = state.researchProgress
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = prog?.stageLabel ?: "Pesquisando…",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onCancel) { Text("Parar") }
                    }
                    LinearProgressIndicator(
                        progress = { ((prog?.stepIndex ?: 1).toFloat() / (prog?.totalSteps ?: 4).toFloat()).coerceIn(0.1f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!prog?.subQueries.isNullOrEmpty()) {
                        Text(
                            text = "Subconsultas: ${prog?.subQueries?.joinToString(" · ")} (${prog?.sourcesFound ?: 0} fontes)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            Button(
                onClick = onRun,
                enabled = topic.trim().length >= 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("everyday_research_start_button")
            ) {
                Icon(Icons.Rounded.TravelExplore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Iniciar Pesquisa Profunda")
            }
        }

        if (!state.researchError.isNullOrBlank()) {
            ErrorBannerCard(state.researchError)
        }

        val done = state.researchCompleted
        if (done != null) {
            ResultCard(
                title = "Relatório: ${done.topic}",
                subtitle = "${done.modelUsed} · ${done.sources.size} fonte(s) · ${done.latencyMs / 1000.0}s",
                body = done.reportMarkdown,
                onSendToChat = { onSendToChat("🔬 Pesquisa Profunda: ${done.topic}", done.reportMarkdown) },
                onSpeak = { onSpeak(done.reportMarkdown) }
            )
            if (done.sources.isNotEmpty()) {
                Text("Fontes consultadas", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    done.sources.take(8).forEach { src ->
                        AssistChip(
                            onClick = { onOpenUrl(src.url) },
                            leadingIcon = { Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp)) },
                            label = { Text(src.title.take(34), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapsGroundingToolPanel(
    state: EverydayToolsUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenMaps: (String) -> Unit,
    onSendToChat: (String, String) -> Unit,
    onSpeak: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Busca lugares, restaurantes, serviços e rotas reais usando Google Maps Grounding + GPS do aparelho.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("O que você procura no mapa?") },
            placeholder = { Text("Ex: Cafeterias bem avaliadas perto de mim ou farmácia 24h") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("everyday_maps_query_input")
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Cafeterias perto de mim", "Farmácias 24h próximas", "Restaurantes bem avaliados").forEach { preset ->
                AssistChip(
                    onClick = { onQueryChange(preset) },
                    label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Button(
            onClick = onSearch,
            enabled = !state.isSearchingPlaces && query.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("everyday_maps_search_button")
        ) {
            if (state.isSearchingPlaces) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(8.dp))
                Text("Consultando Google Maps…")
            } else {
                Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Buscar Locais Reais")
            }
        }

        val res = state.placesResult
        if (res != null) {
            if (!res.isSuccess && !res.errorMessage.isNullOrBlank()) {
                ErrorBannerCard(res.errorMessage)
            } else if (res.isSuccess) {
                ResultCard(
                    title = "Locais: ${res.query}",
                    subtitle = "${if (res.usedDeviceGps) "GPS ativo" else "Busca regional"} · ${res.modelUsed} · ${res.latencyMs}ms",
                    body = res.summaryText,
                    onSendToChat = { onSendToChat("📍 Google Maps: ${res.query}", res.summaryText) },
                    onSpeak = { onSpeak(res.summaryText) }
                )
                if (res.places.isNotEmpty()) {
                    Text("Abrir diretamente no Google Maps", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    res.places.take(6).forEach { place ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = place.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalButton(
                                    onClick = { onOpenMaps(place.uri.ifBlank { place.title }) }
                                ) {
                                    Text("Abrir")
                                }
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = { onOpenMaps(res.query) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Abrir busca no app Google Maps")
                    }
                }
            }
        }
    }
}

@Composable
private fun DecideAndScoreToolPanel(
    state: EverydayToolsUiState,
    scenario: String,
    criteria: String,
    useDeepModel: Boolean,
    onScenarioChange: (String) -> Unit,
    onCriteriaChange: (String) -> Unit,
    onDeepModelChange: (Boolean) -> Unit,
    onEvaluate: () -> Unit,
    onSendToChat: (String, String) -> Unit,
    onSpeak: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Triagem rápida com pontuação 0–100, veredito estruturado (SIM/NÃO/DEPENDE), prós, contras e próximo passo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = scenario,
            onValueChange = onScenarioChange,
            label = { Text("O que você quer decidir, classificar ou pontuar?") },
            placeholder = { Text("Ex: Vale a pena trocar meu celular atual de 3 anos por um intermediário novo?") },
            maxLines = 4,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("everyday_decision_scenario_input")
        )

        OutlinedTextField(
            value = criteria,
            onValueChange = onCriteriaChange,
            label = { Text("Critérios importantes (opcional)") },
            placeholder = { Text("Ex: Custo-benefício, bateria, durabilidade") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Análise aprofundada (Gemini (modelo da API))", style = MaterialTheme.typography.labelLarge)
                Text(
                    if (useDeepModel) "Mais nuance nos critérios" else "Ultra rápido via Gemini Flash-Lite",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = useDeepModel, onCheckedChange = onDeepModelChange)
        }

        Button(
            onClick = onEvaluate,
            enabled = !state.isEvaluatingDecision && scenario.trim().length >= 4,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("everyday_decision_evaluate_button")
        ) {
            if (state.isEvaluatingDecision) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(8.dp))
                Text("Pontuando critérios…")
            } else {
                Icon(Icons.Rounded.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Avaliar & Pontuar")
            }
        }

        val res = state.decisionResult
        if (res != null) {
            if (!res.isSuccess && !res.errorMessage.isNullOrBlank()) {
                ErrorBannerCard(res.errorMessage)
            } else if (res.isSuccess) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = when (res.verdict) {
                                    "SIM" -> MaterialTheme.colorScheme.primaryContainer
                                    "NÃO" -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.secondaryContainer
                                }
                            ) {
                                Text(
                                    text = "Veredito: ${res.verdict}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                            Text(
                                text = "${res.score}/100 · ${res.category}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { res.score / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(res.summary, style = MaterialTheme.typography.bodyMedium)

                        if (res.criteria.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            res.criteria.forEach { c ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(c.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${c.score}/100", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                                if (c.note.isNotBlank()) {
                                    Text(c.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        if (res.pros.isNotEmpty()) {
                            Text("Prós:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            res.pros.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                        }
                        if (res.cons.isNotEmpty()) {
                            Text("Contras / Riscos:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                            res.cons.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                        }
                        if (res.nextAction.isNotBlank()) {
                            Text(
                                text = "Próximo passo: ${res.nextAction}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val formatted = "Veredito: ${res.verdict} (${res.score}/100 · ${res.category})\n${res.summary}\nPróximo passo: ${res.nextAction}"
                            FilledTonalButton(onClick = { onSendToChat("⚖️ Decisão Avaliada", formatted) }) {
                                Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Chat")
                            }
                            OutlinedButton(onClick = { onSpeak(formatted) }) {
                                Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Ouvir")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SemanticSearchToolPanel(
    state: EverydayToolsUiState,
    query: String,
    scopeIndex: Int,
    customListText: String,
    onQueryChange: (String) -> Unit,
    onScopeChange: (Int) -> Unit,
    onCustomListChange: (String) -> Unit,
    onSearch: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Encontra itens por significado, intenção e sinônimos (não apenas palavras exatas) nas suas memórias, conversas ou lista personalizada.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Memórias", "Conversa", "Lista Própria").forEachIndexed { idx, label ->
                FilterChip(
                    selected = scopeIndex == idx,
                    onClick = { onScopeChange(idx) },
                    label = { Text(label) }
                )
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("O que você procura?") },
            placeholder = { Text("Ex: senhas de wi-fi, ideia de presente, prazo importante…") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("everyday_semantic_query_input")
        )

        if (scopeIndex == 2) {
            OutlinedTextField(
                value = customListText,
                onValueChange = onCustomListChange,
                label = { Text("Cole seus itens (1 por linha)") },
                placeholder = { Text("Item 1...\nItem 2...\nItem 3...") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Button(
            onClick = onSearch,
            enabled = !state.isRunningSemanticSearch && query.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("everyday_semantic_search_button")
        ) {
            if (state.isRunningSemanticSearch) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(8.dp))
                Text("Comparando significado…")
            } else {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Buscar por Similaridade")
            }
        }

        val res = state.semanticSearchResult
        if (res != null) {
            Text(
                text = "${res.hits.size} correspondência(s) · ${res.note}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            if (res.hits.isEmpty()) {
                Text(
                    "Nenhum item correspondente encontrado. Tente outro termo ou adicione itens à fonte selecionada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                res.hits.forEach { hit ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${hit.item.title} · ${hit.item.sourceLabel}",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "${hit.similarityPercent}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = hit.item.body.take(260),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = hit.matchReason,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultCard(
    title: String,
    subtitle: String,
    body: String,
    onSendToChat: () -> Unit,
    onSpeak: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(body, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onSendToChat) {
                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Enviar p/ Chat")
                }
                OutlinedButton(onClick = onSpeak) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ouvir")
                }
            }
        }
    }
}

@Composable
private fun ErrorBannerCard(message: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(12.dp)
        )
    }
}
