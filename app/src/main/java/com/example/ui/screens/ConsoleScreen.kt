package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.BatteryStatusSnapshot
import com.example.data.ChatMessageEntity
import com.example.data.ConversationSessionEntity
import com.example.data.JarvisSettings
import com.example.data.RoutingMode
import com.example.engine.ExternalAiProviderConfig
import com.example.engine.LiveVoiceState
import com.example.engine.NetworkEngineState
import com.example.extensions.JarvisAgent
import com.example.state.AssistantState
import com.example.ui.StreamingUiState
import com.example.ui.components.EngineBadge
import com.example.ui.components.JarvisAudioVisualizer
import com.example.ui.components.rememberGeminiLiveTelemetry
import com.example.vision.ScreenShareState
import com.example.voice.AudioVisualizerMode
import com.example.voice.AudioVisualizerSource
import com.example.voice.GlobalformConfig
import com.example.voice.LanServerState
import com.example.voice.PhonemeVisemeEngine
import com.example.voice.SpeechViseme
import com.example.voice.SpeechVisualizerTelemetry
import com.example.voice.VisualizerEmotionCue
import com.example.voice.VoiceRuntimeState
import com.example.voice.WakeWordDetectorState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConsoleScreen(
    sessions: List<ConversationSessionEntity>,
    activeSessionId: String,
    messages: List<ChatMessageEntity>,
    streamingState: StreamingUiState,
    assistantState: AssistantState,
    networkState: NetworkEngineState,
    lanServerState: LanServerState,
    voiceState: VoiceRuntimeState,
    wakeWordState: WakeWordDetectorState,
    liveVoiceState: LiveVoiceState,
    screenShareState: ScreenShareState,
    batteryStatus: BatteryStatusSnapshot,
    isTtsSpeaking: Boolean,
    speechVisualizerTelemetry: SpeechVisualizerTelemetry = SpeechVisualizerTelemetry(),
    selectedMode: Int,
    onSelectMode: (Int) -> Unit,
    settings: JarvisSettings,
    hasMicPermission: Boolean,
    missingPermissionsCount: Int,
    onRequestAllPermissions: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onSelectSession: (String) -> Unit,
    onCreateNewSession: () -> Unit,
    onDeleteSession: (String) -> Unit,
    onSendPrompt: (String) -> Unit,
    onSpeakMessage: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onStartGuidedTour: () -> Unit,
    onMicClick: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onToggleBackground: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onAnalyzeScreenNow: () -> Unit,
    onPickScreenshot: () -> Unit,
    onClearScreenShareError: () -> Unit,
    onStartLiveSession: () -> Unit,
    onStartLiveTranslation: (String, String) -> Unit = { _, _ -> },
    onStopLiveSession: () -> Unit,
    onClearChat: () -> Unit,
    onDismissStreamError: () -> Unit,
    onClearVoiceError: () -> Unit,
    onClearLiveError: () -> Unit,
    agents: List<JarvisAgent> = emptyList(),
    externalProviders: List<ExternalAiProviderConfig> = emptyList(),
    activeExternalProviderId: String? = null,
    onSelectAgent: (String) -> Unit = {},
    onSelectRoutingMode: (RoutingMode) -> Unit = {},
    onSelectGeminiModel: (String) -> Unit = {},
    onSelectExternalProvider: (String) -> Unit = {},
    onOpenEverydayTools: (EverydayToolTab) -> Unit = {},
    onOpenCodingStudio: () -> Unit = {},
    onOpenExtensionsHub: () -> Unit = {},
    onOpenDrawer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var promptText by rememberSaveable { mutableStateOf("") }
    var showControlsSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val activeAgent = remember(agents, settings.activeAgentId) {
        agents.firstOrNull { it.id == settings.activeAgentId }
    }
    val activeExternalProvider = remember(externalProviders, activeExternalProviderId) {
        externalProviders.firstOrNull { it.id == activeExternalProviderId }
            ?: externalProviders.firstOrNull { it.enabled && it.hasApiKey }
    }
    val engineSummaryLabel = remember(settings.routingMode, settings.geminiModel, settings.ollamaModel, activeExternalProvider) {
        when (settings.routingMode) {
            RoutingMode.EXTERNAL_API -> activeExternalProvider?.name ?: "API Externa"
            RoutingMode.OLLAMA -> settings.ollamaModel
            RoutingMode.OFFLINE -> "Offline"
            RoutingMode.GEMINI -> "Gemini"
            RoutingMode.AUTO -> "Auto"
        }
    }
    val hasActiveAutonomyIndicator = voiceState.isBackgroundRunning || screenShareState.isSharing || wakeWordState.isMonitoring

    LaunchedEffect(messages.size, streamingState) {
        if (messages.isNotEmpty() || streamingState is StreamingUiState.Streaming) {
            val target = (messages.size + if (streamingState is StreamingUiState.Streaming) 1 else 0).coerceAtLeast(1) - 1
            listState.animateScrollToItem(target)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .imePadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // 1. Minimalist Top Bar (Top-left # drawer trigger + model/agent pill + 3 compact icons)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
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

                Surface(
                    onClick = { showControlsSheet = true },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("open_model_agent_pill")
                ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (networkState.isOnline) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline
                            )
                    )
                    Text(
                        text = buildString {
                            append(engineSummaryLabel)
                            if (activeAgent != null && activeAgent.id != "agent_default") {
                                append(" · ")
                                append(activeAgent.name)
                            }
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = "Alternar agente ou motor",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onOpenEverydayTools(EverydayToolTab.DOCUMENTS) },
                    modifier = Modifier.testTag("open_everyday_tools_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Inteligência Cotidiana",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onCreateNewSession,
                    modifier = Modifier.testTag("new_session_top_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddComment,
                        contentDescription = stringResource(R.string.cd_new_session),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { onSelectMode(if (selectedMode == 0) 1 else 0) },
                    modifier = Modifier.testTag("console_mode_switcher")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = stringResource(R.string.mode_gemini_live),
                        tint = if (selectedMode == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(
                        onClick = { showControlsSheet = true },
                        modifier = Modifier.testTag("open_controls_sheet_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Central de Controle",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (hasActiveAutonomyIndicator) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 10.dp, end = 10.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
        }

        // 2. Transient Status / Error Pill (Only appears when actively listening, speaking, sharing screen, or error)
        val activeError = voiceState.errorMessage
            ?: (streamingState as? StreamingUiState.Error)?.message
            ?: screenShareState.errorMessage

        AnimatedVisibility(
            visible = voiceState.isListening || isTtsSpeaking || screenShareState.isSharing || activeError != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (activeError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = activeError,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    onClearVoiceError()
                                    onDismissStreamError()
                                    onClearScreenShareError()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Fechar", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                } else if (voiceState.isListening) {
                    val effectiveMicTelemetry = if (
                        speechVisualizerTelemetry.isActive &&
                        speechVisualizerTelemetry.source == AudioVisualizerSource.MICROPHONE
                    ) {
                        speechVisualizerTelemetry
                    } else {
                        val lastWord = voiceState.partialTranscript.trim().substringAfterLast(' ')
                        SpeechVisualizerTelemetry(
                            isActive = true,
                            source = AudioVisualizerSource.MICROPHONE,
                            energy = ((voiceState.rmsDb + 2f) / 12f).coerceIn(0.12f, 1f),
                            waveformSamples = voiceState.waveformSamples,
                            currentViseme = PhonemeVisemeEngine.primaryVisemeForWord(lastWord),
                            currentWord = lastWord,
                            emotionCue = VisualizerEmotionCue.FOCUSED
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("console_mic_visualizer_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            JarvisAudioVisualizer(
                                mode = settings.audioVisualizerMode,
                                telemetry = effectiveMicTelemetry,
                                compact = true,
                                compactHeight = 44.dp,
                                globalformConfig = settings.globalformConfig,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = voiceState.partialTranscript.ifBlank { voiceState.statusText },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = when {
                                        isTtsSpeaking -> "A.O.Jarvis falando…"
                                        screenShareState.isSharing -> "Visão de tela ativa"
                                        else -> ""
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row {
                                    if (screenShareState.isSharing) {
                                        TextButton(onClick = onAnalyzeScreenNow) { Text("Analisar") }
                                        TextButton(onClick = onToggleScreenShare) { Text("Parar") }
                                    }
                                    if (isTtsSpeaking) {
                                        TextButton(onClick = onStopSpeaking) { Text("Silenciar") }
                                    }
                                }
                            }
                            if (isTtsSpeaking) {
                                val effectiveTtsTelemetry = if (
                                    speechVisualizerTelemetry.isActive &&
                                    speechVisualizerTelemetry.source == AudioVisualizerSource.TTS_SPEECH
                                ) {
                                    speechVisualizerTelemetry
                                } else {
                                    SpeechVisualizerTelemetry(
                                        isActive = true,
                                        source = AudioVisualizerSource.TTS_SPEECH,
                                        energy = 0.55f,
                                        currentViseme = SpeechViseme.AA,
                                        emotionCue = VisualizerEmotionCue.NEUTRAL
                                    )
                                }
                                JarvisAudioVisualizer(
                                    mode = settings.audioVisualizerMode,
                                    telemetry = effectiveTtsTelemetry,
                                    compact = true,
                                    compactHeight = 46.dp,
                                    globalformConfig = settings.globalformConfig,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("console_tts_visualizer_banner")
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Main Content Area
        if (selectedMode == 1) {
            GeminiLiveVoicePanel(
                liveState = liveVoiceState,
                screenShareState = screenShareState,
                settings = settings,
                hasMicPermission = hasMicPermission,
                onRequestMicPermission = onRequestMicPermission,
                onStart = onStartLiveSession,
                onStartTranslation = onStartLiveTranslation,
                onStop = onStopLiveSession,
                onToggleScreenShare = onToggleScreenShare,
                onDismissError = onClearLiveError,
                modifier = Modifier.weight(1f)
            )
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (messages.isEmpty() && streamingState !is StreamingUiState.Streaming) {
                    MinimalEmptyConsole(
                        isListening = voiceState.isListening,
                        isTtsSpeaking = isTtsSpeaking,
                        rmsDb = voiceState.rmsDb,
                        waveformSamples = voiceState.waveformSamples,
                        audioVisualizerMode = settings.audioVisualizerMode,
                        globalformConfig = settings.globalformConfig,
                        telemetry = speechVisualizerTelemetry,
                        engineLabel = engineSummaryLabel,
                        agentName = activeAgent?.name ?: "A.O.Jarvis",
                        onOpenEverydayTools = onOpenEverydayTools,
                        onOpenLiveTranslator = { onSelectMode(1) },
                        onOpenCodingStudio = onOpenCodingStudio,
                        onOpenExtensionsHub = onOpenExtensionsHub,
                        onToggleScreenShare = onToggleScreenShare
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            ChatBubbleItem(
                                message = msg,
                                isTtsSpeaking = isTtsSpeaking,
                                onSpeak = { onSpeakMessage(msg.content) },
                                onStopSpeaking = onStopSpeaking
                            )
                        }
                        if (streamingState is StreamingUiState.Streaming) {
                            item(key = "streaming_active_bubble") {
                                StreamingBubbleItem(state = streamingState)
                            }
                        }
                    }
                }
            }

            // 4. Floating Minimalist Pill Composer
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (voiceState.isListening) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onPickScreenshot,
                        modifier = Modifier.testTag("pick_image_composer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_pick_screenshot),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    TextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        placeholder = {
                            Text(
                                text = "Pergunte algo ou /plugin…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        maxLines = 4,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val text = promptText.trim()
                                if (text.isNotEmpty()) {
                                    promptText = ""
                                    onSendPrompt(text)
                                }
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_prompt_input")
                    )

                    IconButton(
                        onClick = onMicClick,
                        modifier = Modifier.testTag("native_mic_button")
                    ) {
                        Icon(
                            imageVector = if (voiceState.isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = if (voiceState.isListening) {
                                stringResource(R.string.cd_stop_listening)
                            } else {
                                stringResource(R.string.cd_mic_listen)
                            },
                            tint = if (voiceState.isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }

                    if (promptText.isNotBlank()) {
                        Surface(
                            onClick = {
                                val text = promptText.trim()
                                if (text.isNotEmpty()) {
                                    promptText = ""
                                    onSendPrompt(text)
                                }
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("send_prompt_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.cd_send_message),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showControlsSheet) {
        ConsoleControlsSheet(
            sessions = sessions,
            activeSessionId = activeSessionId,
            settings = settings,
            agents = agents,
            externalProviders = externalProviders,
            activeExternalProviderId = activeExternalProviderId,
            networkState = networkState,
            lanServerState = lanServerState,
            voiceState = voiceState,
            wakeWordState = wakeWordState,
            screenShareState = screenShareState,
            batteryStatus = batteryStatus,
            selectedConsoleMode = selectedMode,
            onDismiss = { showControlsSheet = false },
            onSelectSession = onSelectSession,
            onCreateNewSession = onCreateNewSession,
            onDeleteSession = onDeleteSession,
            onClearChat = onClearChat,
            onSelectAgent = onSelectAgent,
            onSelectRoutingMode = onSelectRoutingMode,
            onSelectGeminiModel = onSelectGeminiModel,
            onSelectExternalProvider = onSelectExternalProvider,
            onSelectConsoleMode = onSelectMode,
            onToggleWakeWord = onToggleWakeWord,
            onToggleBackground = onToggleBackground,
            onToggleScreenShare = onToggleScreenShare,
            onAnalyzeScreenNow = onAnalyzeScreenNow,
            onPickScreenshot = onPickScreenshot,
            onStartGuidedTour = onStartGuidedTour
        )
    }
}

@Composable
private fun MinimalEmptyConsole(
    isListening: Boolean,
    isTtsSpeaking: Boolean,
    rmsDb: Float,
    waveformSamples: List<Float>,
    audioVisualizerMode: AudioVisualizerMode,
    globalformConfig: GlobalformConfig,
    telemetry: SpeechVisualizerTelemetry,
    engineLabel: String,
    agentName: String,
    onOpenEverydayTools: (EverydayToolTab) -> Unit,
    onOpenLiveTranslator: () -> Unit,
    onOpenCodingStudio: () -> Unit,
    onOpenExtensionsHub: () -> Unit,
    onToggleScreenShare: () -> Unit
) {
    val isAudioActive = PhonemeVisemeEngine.isVisualizerAllowed(
        isListening = isListening,
        isTtsSpeaking = isTtsSpeaking,
        isLiveAudioActive = false
    )
    val stageTelemetry = when {
        !isAudioActive -> SpeechVisualizerTelemetry()
        telemetry.isActive -> telemetry
        isListening -> SpeechVisualizerTelemetry(
            isActive = true,
            source = AudioVisualizerSource.MICROPHONE,
            energy = ((rmsDb + 2f) / 12f).coerceIn(0.14f, 1f),
            waveformSamples = waveformSamples,
            currentViseme = SpeechViseme.AA,
            emotionCue = VisualizerEmotionCue.FOCUSED
        )
        else -> SpeechVisualizerTelemetry(
            isActive = true,
            source = AudioVisualizerSource.TTS_SPEECH,
            energy = 0.55f,
            currentViseme = SpeechViseme.AA,
            emotionCue = VisualizerEmotionCue.NEUTRAL
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (isAudioActive) {
            JarvisAudioVisualizer(
                mode = audioVisualizerMode,
                telemetry = stageTelemetry,
                compact = false,
                stageSize = 148.dp,
                globalformConfig = globalformConfig,
                centerOverlay = {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                },
                modifier = Modifier.testTag("empty_console_audio_visualizer")
            )
        } else {
            // Static emblem during text/image-only idle state (zero real-time animation loop)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .size(96.dp)
                    .testTag("empty_console_static_emblem")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = when {
                isListening -> "Ouvindo você…"
                isTtsSpeaking -> "A.O.Jarvis falando…"
                else -> "Como posso ajudar?"
            },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "$agentName · $engineLabel",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistChip(
                onClick = { onOpenEverydayTools(EverydayToolTab.DOCUMENTS) },
                leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Docs") },
                modifier = Modifier.testTag("empty_docs_chip")
            )
            AssistChip(
                onClick = { onOpenEverydayTools(EverydayToolTab.DEEP_RESEARCH) },
                leadingIcon = { Icon(Icons.Rounded.TravelExplore, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Pesquisa") },
                modifier = Modifier.testTag("empty_research_chip")
            )
            AssistChip(
                onClick = { onOpenEverydayTools(EverydayToolTab.MAPS) },
                leadingIcon = { Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Mapas") },
                modifier = Modifier.testTag("empty_maps_chip")
            )
            AssistChip(
                onClick = { onOpenEverydayTools(EverydayToolTab.DECIDE) },
                leadingIcon = { Icon(Icons.Rounded.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Decidir") },
                modifier = Modifier.testTag("empty_decide_chip")
            )
            AssistChip(
                onClick = onOpenLiveTranslator,
                leadingIcon = { Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Tradutor") },
                modifier = Modifier.testTag("empty_translator_chip")
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistChip(
                onClick = onOpenCodingStudio,
                leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("AutoCode") },
                modifier = Modifier.testTag("empty_open_code_studio_chip")
            )
            AssistChip(
                onClick = onOpenExtensionsHub,
                leadingIcon = { Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Agentes") },
                modifier = Modifier.testTag("empty_open_agents_chip")
            )
            AssistChip(
                onClick = onToggleScreenShare,
                leadingIcon = { Icon(Icons.Rounded.ScreenShare, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Ver Tela") },
                modifier = Modifier.testTag("empty_screen_vision_chip")
            )
        }
    }
}

@Composable
private fun ChatBubbleItem(
    message: ChatMessageEntity,
    isTtsSpeaking: Boolean,
    onSpeak: () -> Unit,
    onStopSpeaking: () -> Unit
) {
    val isUser = message.role == "USER"
    val timeStr = remember(message.timestamp) {
        SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(Date(message.timestamp))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = when {
                isUser -> MaterialTheme.colorScheme.primaryContainer
                message.isError -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceContainer
            },
            contentColor = when {
                isUser -> MaterialTheme.colorScheme.onPrimaryContainer
                message.isError -> MaterialTheme.colorScheme.onErrorContainer
                else -> MaterialTheme.colorScheme.onSurface
            },
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 20.dp
            ),
            border = if (!isUser) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (!isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        EngineBadge(
                            engineName = message.engineType,
                            modelName = message.modelName
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = { if (isTtsSpeaking) onStopSpeaking() else onSpeak() },
                            modifier = Modifier
                                .size(30.dp)
                                .testTag("speak_message_${message.id}")
                        ) {
                            Icon(
                                imageVector = if (isTtsSpeaking) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                contentDescription = if (isTtsSpeaking) "Parar leitura" else "Ouvir resposta",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge
                )

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

@Composable
private fun StreamingBubbleItem(state: StreamingUiState.Streaming) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(0.92f)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EngineBadge(engineName = state.engineType.name, modelName = state.modelName)
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = state.text.ifBlank { "Pensando…" },
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Composable
private fun GeminiLiveVoicePanel(
    liveState: LiveVoiceState,
    screenShareState: ScreenShareState,
    settings: JarvisSettings,
    hasMicPermission: Boolean,
    onRequestMicPermission: () -> Unit,
    onStart: () -> Unit,
    onStartTranslation: (String, String) -> Unit,
    onStop: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnecting = liveState is LiveVoiceState.Connecting
    val activeState = liveState as? LiveVoiceState.Active
    val isActive = activeState != null
    val errorMsg = (liveState as? LiveVoiceState.Error)?.message

    var translationMode by rememberSaveable { mutableStateOf(false) }
    var sourceLanguage by rememberSaveable { mutableStateOf("Português (Brasil)") }
    var targetLanguage by rememberSaveable { mutableStateOf("Inglês") }
    val languages = com.example.engine.LIVE_TRANSLATION_LANGUAGES

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Mode switch: Assistente Live vs Tradutor ao Vivo
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = !translationMode,
                onClick = { if (!isActive && !isConnecting) translationMode = false },
                leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Assistente Live") },
                modifier = Modifier.testTag("live_mode_assistant_chip")
            )
            FilterChip(
                selected = translationMode,
                onClick = { if (!isActive && !isConnecting) translationMode = true },
                leadingIcon = { Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Tradutor ao Vivo") },
                modifier = Modifier.testTag("live_mode_translator_chip")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        EngineBadge(
            engineName = if (translationMode || activeState?.isTranslationMode == true) "LIVE_TRANSLATOR" else "GEMINI_LIVE",
            modelName = "gemini-2.5-flash-native-audio-preview-12-2025 · ${settings.liveVoiceName}"
        )

        if (translationMode) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "$sourceLanguage ⇄ $targetLanguage",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(
                            onClick = {
                                if (!isActive && !isConnecting) {
                                    val prev = sourceLanguage
                                    sourceLanguage = targetLanguage
                                    targetLanguage = prev
                                }
                            },
                            modifier = Modifier.testTag("live_swap_languages_button")
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = "Inverter idiomas")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        languages.forEach { lang ->
                            FilterChip(
                                selected = targetLanguage == lang,
                                onClick = {
                                    if (!isActive && !isConnecting && lang != sourceLanguage) {
                                        targetLanguage = lang
                                    }
                                },
                                label = { Text(lang, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        val isLiveAudioSession = isActive || isConnecting
        val liveIsTranslation = translationMode || activeState?.isTranslationMode == true
        val liveStageSize = if (translationMode) 156.dp else 192.dp
        val liveTelemetry = rememberGeminiLiveTelemetry(
            isActive = isActive,
            isConnecting = isConnecting,
            mode = settings.audioVisualizerMode,
            isTranslationMode = liveIsTranslation
        )
        if (isLiveAudioSession) {
            JarvisAudioVisualizer(
                mode = settings.audioVisualizerMode,
                telemetry = liveTelemetry,
                compact = false,
                stageSize = liveStageSize,
                isTranslationMode = liveIsTranslation,
                globalformConfig = settings.globalformConfig,
                centerOverlay = {
                    if (isConnecting) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (liveIsTranslation) Icons.Rounded.Translate else Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                },
                modifier = Modifier.testTag("gemini_live_audio_visualizer")
            )
        } else {
            // Static emblem when Gemini Live is idle (zero real-time animation loop)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .size(liveStageSize * 0.72f)
                    .testTag("gemini_live_static_emblem")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (translationMode) Icons.Rounded.Translate else Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = when (liveState) {
                LiveVoiceState.Idle -> if (translationMode) "Tradutor Bidirecional ao Vivo" else stringResource(R.string.live_title)
                LiveVoiceState.Connecting -> stringResource(R.string.live_connecting)
                is LiveVoiceState.Active -> if (liveState.isTranslationMode) {
                    "Traduzindo: ${liveState.sourceLanguage} ⇄ ${liveState.targetLanguage}"
                } else {
                    stringResource(R.string.live_active)
                }
                is LiveVoiceState.Error -> "Sessão interrompida"
            },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        // Live screen-streaming & executed device-action feedback pills
        if (!translationMode && activeState != null && (activeState.isStreamingScreen || screenShareState.isSharing)) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("live_screen_streaming_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ScreenShare,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (activeState.screenFramesSent > 0) {
                            "Tela ao vivo (${activeState.screenFramesSent} quadros)"
                        } else {
                            "Tela compartilhada conectada ao Live"
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        if (activeState != null && activeState.lastToolAction.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .testTag("live_last_tool_action_pill")
            ) {
                Text(
                    text = activeState.lastToolAction,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }

        if (errorMsg != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(text = errorMsg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismissError) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar")
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isActive || isConnecting) {
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("stop_live_session_button")
                ) {
                    Icon(Icons.Rounded.CallEnd, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.live_stop))
                }
            } else {
                Button(
                    onClick = {
                        if (!hasMicPermission) {
                            onRequestMicPermission()
                        } else if (translationMode) {
                            onStartTranslation(sourceLanguage, targetLanguage)
                        } else {
                            onStart()
                        }
                    },
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("start_live_session_button")
                ) {
                    Icon(if (translationMode) Icons.Rounded.Translate else Icons.Rounded.GraphicEq, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (translationMode) "Iniciar Tradutor" else stringResource(R.string.live_start))
                }
            }

            if (!translationMode) {
                OutlinedButton(
                    onClick = onToggleScreenShare,
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("live_toggle_screen_share_button")
                ) {
                    Icon(
                        imageVector = if (screenShareState.isSharing) Icons.Rounded.Stop else Icons.Rounded.ScreenShare,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (screenShareState.isSharing) "Parar Tela" else "Ver Tela")
                }
            }
        }
    }
}
