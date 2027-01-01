package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.SecureRandom

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "openjarvis_settings"
)

enum class RoutingMode(val label: String, val description: String) {
    AUTO(
        label = "Automático",
        description = "Offline → Ollama LAN (Wi-Fi) → API Externa ou Gemini Cloud"
    ),
    GEMINI(
        label = "Gemini Cloud",
        description = "Processamento em nuvem via Firebase AI Logic"
    ),
    EXTERNAL_API(
        label = "API Externa (Claude/OpenAI)",
        description = "Usa o provedor externo ativo (Claude, OpenAI, DeepSeek, Groq, OpenRouter)"
    ),
    OLLAMA(
        label = "Ollama Local",
        description = "Redireciona inferência para o PC na rede Wi-Fi local"
    ),
    OFFLINE(
        label = "Somente Offline",
        description = "Executa apenas ferramentas e comandos locais sem rede"
    )
}

/**
 * Onde o modo offline roda (decisão do Lucas, 2026-12-31):
 * padrão é SÓ o aparelho; direcionar para um PC na LAN é opção posterior.
 */
enum class OfflineMode(val label: String, val description: String) {
    ON_DEVICE(
        label = "Offline no dispositivo móvel",
        description = "LLM rodando 100% no celular (MediaPipe), sem PC e sem rede"
    ),
    LAN_PC(
        label = "Offline em LAN pelo PC",
        description = "Direciona para o Ollama de um PC na rede local (integração posterior)"
    )
}

enum class AppThemeMode(
    val label: String,
    val subtitle: String,
    val isDark: Boolean
) {
    TRON(
        label = "Tron Legacy",
        subtitle = "Grade neon ciano elétrico #00F0FF, preto abissal e energia âmbar",
        isDark = true
    ),
    OBSIDIAN(
        label = "Obsidian Pro",
        subtitle = "Vidro vulcânico OLED com camadas de grafite, ametista e ouro escovado",
        isDark = true
    ),
    DAYLIGHT(
        label = "Claro",
        subtitle = "Telemetria diurna limpa e de alto contraste para ambientes claros",
        isDark = false
    ),
    CUSTOM(
        label = "Custom",
        subtitle = "Tema escuro fixo com apenas a cor de destaque personalizável",
        isDark = true
    )
}

const val DEFAULT_CUSTOM_ACCENT_COLOR: Long = 0xFF00C8FFL
const val DEFAULT_GEMINI_MODEL: String = "gemini-2.5-flash"

fun normalizeSupportedGeminiModel(rawModel: String?): String {
    val cleaned = rawModel?.trim().orEmpty()
    if (cleaned.isBlank()) return DEFAULT_GEMINI_MODEL
    val lower = cleaned.lowercase()
    // Nomes inventados do legado e modelos antigos migram para o padrão real;
    // modelos reais atuais (ex.: gemini-2.5-*) são preservados. Catálogo vivo: ponto 4.
    val isDeprecated = lower == "gemini-pro" ||
        lower.startsWith("gemini-1.") ||
        lower.startsWith("gemini-2.0") ||
        lower.startsWith("gemini-3.") ||
        lower.startsWith("gemini-4")
    return if (isDeprecated) DEFAULT_GEMINI_MODEL else cleaned
}

data class JarvisSettings(
    val routingMode: RoutingMode = RoutingMode.AUTO,
    val offlineMode: OfflineMode = OfflineMode.ON_DEVICE,
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val liveVoiceName: String = "CHARON",
    val ollamaBaseUrl: String = "http://192.168.1.100:11434",
    val ollamaModel: String = "llama3.2",
    val temperature: Float = 0.6f,
    val systemPrompt: String = "Você é o A.O.Jarvis, um assistente pessoal de IA local-first e inteligente rodando no Android. Seja preciso, claro e objetivo em português do Brasil, otimizado tanto para leitura quanto para resposta falada por voz.",
    val wakeWordEnabled: Boolean = true,
    val wakeWord: String = "hey jarvis",
    val audioRecordWakeWordEnabled: Boolean = true,
    val wakeWordSensitivity: Float = 0.65f,
    val preferOfflineStt: Boolean = false,
    val autoSpeakResponses: Boolean = true,
    val voiceListeningInBgEnabled: Boolean = true,
    val continuousConversationMode: Boolean = true,
    val lanTriggerEnabled: Boolean = false,
    val lanTriggerPort: Int = 8765,
    val lanTriggerToken: String = "",
    val githubRepo: String = "",
    val fdroidRepoUrl: String = "",
    val autoCheckUpdates: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.TRON,
    val customAccentColor: Long = DEFAULT_CUSTOM_ACCENT_COLOR,
    val darkTheme: Boolean = true,
    val skipAccountSignIn: Boolean = false,
    val ttsVoiceName: String = "",
    val ttsSpeechRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val activeAgentId: String = "agent_default",
    val floatingHudEnabled: Boolean = false,
    val floatingHudOpacity: Float = com.example.overlay.DEFAULT_HUD_OPACITY,
    val floatingBubbleOpacity: Float = com.example.overlay.DEFAULT_BUBBLE_OPACITY,
    val floatingBubbleSizeDp: Int = com.example.overlay.DEFAULT_BUBBLE_SIZE_DP,
    val floatingHudQuickActionIds: List<String> = com.example.overlay.HudQuickAction.DEFAULT_IDS,
    val widgetFramelessMode: Boolean = false,
    val widgetBackgroundOpacity: Float = com.example.widget.DEFAULT_WIDGET_BG_OPACITY,
    val widgetButtonOpacity: Float = com.example.widget.DEFAULT_WIDGET_BTN_OPACITY,
    val widgetCornerRadiusDp: Int = com.example.widget.DEFAULT_WIDGET_CORNER_DP,
    val widgetShowHeader: Boolean = true,
    val widgetShowLabels: Boolean = true,
    val widgetShowStatusInfo: Boolean = true,
    val widgetShowBorder: Boolean = true,
    val widgetQuickActionIds: List<String> = com.example.widget.WidgetQuickAction.DEFAULT_IDS,
    val audioVisualizerMode: com.example.voice.AudioVisualizerMode = com.example.voice.AudioVisualizerMode.DEFAULT,
    val globalformStyle: com.example.voice.GlobalformStyle = com.example.voice.GlobalformStyle.DEFAULT,
    val globalformEngine: com.example.voice.GlobalformRenderEngine = com.example.voice.GlobalformRenderEngine.DEFAULT,
    val globalformReactivity: com.example.voice.GlobalformReactivity = com.example.voice.GlobalformReactivity.DEFAULT,
    val globalformLayersSerialized: String = ""
) {
    val globalformConfig: com.example.voice.GlobalformConfig
        get() {
            val defaultLayers = com.example.voice.GlobalformMixLayers.defaultFor(globalformStyle, globalformReactivity)
            val resolvedLayers = com.example.voice.GlobalformMixLayers.deserialize(
                raw = globalformLayersSerialized,
                fallback = defaultLayers
            )
            return com.example.voice.GlobalformConfig(
                style = globalformStyle,
                engine = globalformEngine,
                reactivity = globalformReactivity,
                layers = resolvedLayers
            )
        }

    val widgetPreferences: com.example.widget.WidgetPreferences
        get() = com.example.widget.WidgetPreferences(
            framelessMode = widgetFramelessMode,
            backgroundOpacity = widgetBackgroundOpacity,
            buttonOpacity = widgetButtonOpacity,
            cornerRadiusDp = widgetCornerRadiusDp,
            showHeader = widgetShowHeader,
            showLabels = widgetShowLabels,
            showStatusInfo = widgetShowStatusInfo,
            showBorder = widgetShowBorder,
            actionIds = widgetQuickActionIds
        )
}

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val ROUTING_MODE = stringPreferencesKey("routing_mode")
        val OFFLINE_MODE = stringPreferencesKey("offline_mode")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val LIVE_VOICE_NAME = stringPreferencesKey("live_voice_name")
        val OLLAMA_BASE_URL = stringPreferencesKey("ollama_base_url")
        val OLLAMA_MODEL = stringPreferencesKey("ollama_model")
        val TEMPERATURE = floatPreferencesKey("temperature")
        val SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD = stringPreferencesKey("wake_word")
        val AUDIO_RECORD_WAKE_WORD_ENABLED = booleanPreferencesKey("audio_record_wake_word_enabled")
        val WAKE_WORD_SENSITIVITY = floatPreferencesKey("wake_word_sensitivity")
        val PREFER_OFFLINE_STT = booleanPreferencesKey("prefer_offline_stt")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val VOICE_BG_ENABLED = booleanPreferencesKey("voice_bg_enabled")
        val CONTINUOUS_CONVERSATION = booleanPreferencesKey("continuous_conversation")
        val LAN_TRIGGER_ENABLED = booleanPreferencesKey("lan_trigger_enabled")
        val LAN_TRIGGER_PORT = intPreferencesKey("lan_trigger_port")
        val LAN_TRIGGER_TOKEN = stringPreferencesKey("lan_trigger_token")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val FDROID_REPO_URL = stringPreferencesKey("fdroid_repo_url")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CUSTOM_ACCENT_COLOR = longPreferencesKey("custom_accent_color")
        val SKIP_ACCOUNT_SIGN_IN = booleanPreferencesKey("skip_account_sign_in")
        val TTS_VOICE_NAME = stringPreferencesKey("tts_voice_name")
        val TTS_SPEECH_RATE = floatPreferencesKey("tts_speech_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val ACTIVE_AGENT_ID = stringPreferencesKey("active_agent_id")
        val FLOATING_HUD_ENABLED = booleanPreferencesKey("floating_hud_enabled")
        val FLOATING_HUD_OPACITY = floatPreferencesKey("floating_hud_opacity")
        val FLOATING_BUBBLE_OPACITY = floatPreferencesKey("floating_bubble_opacity")
        val FLOATING_BUBBLE_SIZE_DP = intPreferencesKey("floating_bubble_size_dp")
        val FLOATING_HUD_QUICK_ACTIONS = stringPreferencesKey("floating_hud_quick_actions")
        val WIDGET_FRAMELESS_MODE = booleanPreferencesKey("widget_frameless_mode")
        val WIDGET_BG_OPACITY = floatPreferencesKey("widget_bg_opacity")
        val WIDGET_BTN_OPACITY = floatPreferencesKey("widget_btn_opacity")
        val WIDGET_CORNER_RADIUS_DP = intPreferencesKey("widget_corner_radius_dp")
        val WIDGET_SHOW_HEADER = booleanPreferencesKey("widget_show_header")
        val WIDGET_SHOW_LABELS = booleanPreferencesKey("widget_show_labels")
        val WIDGET_SHOW_STATUS_INFO = booleanPreferencesKey("widget_show_status_info")
        val WIDGET_SHOW_BORDER = booleanPreferencesKey("widget_show_border")
        val WIDGET_QUICK_ACTIONS = stringPreferencesKey("widget_quick_actions")
        val AUDIO_VISUALIZER_MODE = stringPreferencesKey("audio_visualizer_mode")
        val GLOBALFORM_STYLE = stringPreferencesKey("globalform_style")
        val GLOBALFORM_ENGINE = stringPreferencesKey("globalform_engine")
        val GLOBALFORM_REACTIVITY = stringPreferencesKey("globalform_reactivity")
        val GLOBALFORM_LAYERS = stringPreferencesKey("globalform_layers")
    }

    val settingsFlow: Flow<JarvisSettings> = context.jarvisDataStore.data.map { prefs ->
        val modeName = prefs[Keys.ROUTING_MODE] ?: RoutingMode.AUTO.name
        val routingMode = runCatching { RoutingMode.valueOf(modeName) }.getOrDefault(RoutingMode.AUTO)
        val savedThemeName = prefs[Keys.THEME_MODE]
        val legacyDark = prefs[Keys.DARK_THEME] ?: true
        val resolvedThemeMode = if (savedThemeName != null) {
            runCatching { AppThemeMode.valueOf(savedThemeName) }.getOrDefault(AppThemeMode.TRON)
        } else {
            if (legacyDark) AppThemeMode.TRON else AppThemeMode.DAYLIGHT
        }
        val hudQuickActions = com.example.overlay.FloatingHudConfigHelper
            .parseCsv(prefs[Keys.FLOATING_HUD_QUICK_ACTIONS])
            .map { it.id }
        val widgetQuickActions = com.example.widget.WidgetConfigHelper
            .parseCsv(prefs[Keys.WIDGET_QUICK_ACTIONS])
            .map { it.id }

        JarvisSettings(
            routingMode = routingMode,
            offlineMode = runCatching {
                OfflineMode.valueOf(prefs[Keys.OFFLINE_MODE] ?: OfflineMode.ON_DEVICE.name)
            }.getOrDefault(OfflineMode.ON_DEVICE),
            geminiModel = normalizeSupportedGeminiModel(prefs[Keys.GEMINI_MODEL]),
            liveVoiceName = prefs[Keys.LIVE_VOICE_NAME] ?: "CHARON",
            ollamaBaseUrl = prefs[Keys.OLLAMA_BASE_URL] ?: "http://192.168.1.100:11434",
            ollamaModel = prefs[Keys.OLLAMA_MODEL] ?: "llama3.2",
            temperature = prefs[Keys.TEMPERATURE] ?: 0.6f,
            systemPrompt = prefs[Keys.SYSTEM_PROMPT]
                ?: "Você é o A.O.Jarvis, um assistente pessoal de IA local-first e inteligente rodando no Android. Seja preciso, claro e objetivo em português do Brasil, otimizado tanto para leitura quanto para resposta falada por voz.",
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: true,
            wakeWord = prefs[Keys.WAKE_WORD] ?: "hey jarvis",
            audioRecordWakeWordEnabled = prefs[Keys.AUDIO_RECORD_WAKE_WORD_ENABLED] ?: true,
            wakeWordSensitivity = (prefs[Keys.WAKE_WORD_SENSITIVITY] ?: 0.65f).coerceIn(0.2f, 1.0f),
            preferOfflineStt = prefs[Keys.PREFER_OFFLINE_STT] ?: false,
            autoSpeakResponses = prefs[Keys.AUTO_SPEAK] ?: true,
            voiceListeningInBgEnabled = prefs[Keys.VOICE_BG_ENABLED] ?: true,
            continuousConversationMode = prefs[Keys.CONTINUOUS_CONVERSATION] ?: true,
            lanTriggerEnabled = prefs[Keys.LAN_TRIGGER_ENABLED] ?: false,
            lanTriggerPort = (prefs[Keys.LAN_TRIGGER_PORT] ?: 8765).coerceIn(1024, 65535),
            lanTriggerToken = prefs[Keys.LAN_TRIGGER_TOKEN] ?: "",
            githubRepo = prefs[Keys.GITHUB_REPO] ?: "",
            fdroidRepoUrl = prefs[Keys.FDROID_REPO_URL] ?: "",
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            themeMode = resolvedThemeMode,
            customAccentColor = prefs[Keys.CUSTOM_ACCENT_COLOR] ?: DEFAULT_CUSTOM_ACCENT_COLOR,
            darkTheme = resolvedThemeMode.isDark,
            skipAccountSignIn = prefs[Keys.SKIP_ACCOUNT_SIGN_IN] ?: false,
            ttsVoiceName = prefs[Keys.TTS_VOICE_NAME] ?: "",
            ttsSpeechRate = (prefs[Keys.TTS_SPEECH_RATE] ?: 1.0f).coerceIn(0.5f, 2.0f),
            ttsPitch = (prefs[Keys.TTS_PITCH] ?: 1.0f).coerceIn(0.5f, 2.0f),
            activeAgentId = prefs[Keys.ACTIVE_AGENT_ID] ?: "agent_default",
            floatingHudEnabled = prefs[Keys.FLOATING_HUD_ENABLED] ?: false,
            floatingHudOpacity = com.example.overlay.FloatingHudConfigHelper.clampOpacity(
                prefs[Keys.FLOATING_HUD_OPACITY] ?: com.example.overlay.DEFAULT_HUD_OPACITY
            ),
            floatingBubbleOpacity = com.example.overlay.FloatingHudConfigHelper.clampBubbleOpacity(
                prefs[Keys.FLOATING_BUBBLE_OPACITY] ?: com.example.overlay.DEFAULT_BUBBLE_OPACITY
            ),
            floatingBubbleSizeDp = com.example.overlay.FloatingHudConfigHelper.clampBubbleSizeDp(
                prefs[Keys.FLOATING_BUBBLE_SIZE_DP] ?: com.example.overlay.DEFAULT_BUBBLE_SIZE_DP
            ),
            floatingHudQuickActionIds = hudQuickActions,
            widgetFramelessMode = prefs[Keys.WIDGET_FRAMELESS_MODE] ?: false,
            widgetBackgroundOpacity = com.example.widget.WidgetConfigHelper.clampBgOpacity(
                prefs[Keys.WIDGET_BG_OPACITY] ?: com.example.widget.DEFAULT_WIDGET_BG_OPACITY
            ),
            widgetButtonOpacity = com.example.widget.WidgetConfigHelper.clampBtnOpacity(
                prefs[Keys.WIDGET_BTN_OPACITY] ?: com.example.widget.DEFAULT_WIDGET_BTN_OPACITY
            ),
            widgetCornerRadiusDp = com.example.widget.WidgetConfigHelper.clampCornerRadiusDp(
                prefs[Keys.WIDGET_CORNER_RADIUS_DP] ?: com.example.widget.DEFAULT_WIDGET_CORNER_DP
            ),
            widgetShowHeader = prefs[Keys.WIDGET_SHOW_HEADER] ?: true,
            widgetShowLabels = prefs[Keys.WIDGET_SHOW_LABELS] ?: true,
            widgetShowStatusInfo = prefs[Keys.WIDGET_SHOW_STATUS_INFO] ?: true,
            widgetShowBorder = prefs[Keys.WIDGET_SHOW_BORDER] ?: true,
            widgetQuickActionIds = widgetQuickActions,
            audioVisualizerMode = com.example.voice.AudioVisualizerMode.fromNameOrDefault(
                prefs[Keys.AUDIO_VISUALIZER_MODE]
            ),
            globalformStyle = com.example.voice.GlobalformStyle.fromNameOrDefault(
                prefs[Keys.GLOBALFORM_STYLE]
            ),
            globalformEngine = com.example.voice.GlobalformRenderEngine.fromNameOrDefault(
                prefs[Keys.GLOBALFORM_ENGINE]
            ),
            globalformReactivity = com.example.voice.GlobalformReactivity.fromNameOrDefault(
                prefs[Keys.GLOBALFORM_REACTIVITY]
            ),
            globalformLayersSerialized = prefs[Keys.GLOBALFORM_LAYERS] ?: ""
        )
    }

    suspend fun updateRoutingMode(mode: RoutingMode) {
        context.jarvisDataStore.edit { it[Keys.ROUTING_MODE] = mode.name }
    }

    suspend fun updateOfflineMode(mode: OfflineMode) {
        context.jarvisDataStore.edit { it[Keys.OFFLINE_MODE] = mode.name }
    }

    suspend fun updateGeminiModel(model: String) {
        context.jarvisDataStore.edit { it[Keys.GEMINI_MODEL] = model }
    }

    suspend fun updateLiveVoice(voice: String) {
        context.jarvisDataStore.edit { it[Keys.LIVE_VOICE_NAME] = voice }
    }

    suspend fun updateOllamaConfig(baseUrl: String, model: String) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        context.jarvisDataStore.edit {
            it[Keys.OLLAMA_BASE_URL] = cleanUrl
            it[Keys.OLLAMA_MODEL] = model.trim()
        }
    }

    suspend fun updateTemperature(value: Float) {
        context.jarvisDataStore.edit { it[Keys.TEMPERATURE] = value.coerceIn(0f, 1.5f) }
    }

    suspend fun updateSystemPrompt(prompt: String) {
        context.jarvisDataStore.edit { it[Keys.SYSTEM_PROMPT] = prompt }
    }

    suspend fun updateVoicePreferences(
        wakeWordEnabled: Boolean,
        wakeWord: String,
        preferOfflineStt: Boolean,
        autoSpeakResponses: Boolean
    ) {
        context.jarvisDataStore.edit {
            it[Keys.WAKE_WORD_ENABLED] = wakeWordEnabled
            it[Keys.WAKE_WORD] = wakeWord.trim().lowercase().ifBlank { "hey jarvis" }
            it[Keys.PREFER_OFFLINE_STT] = preferOfflineStt
            it[Keys.AUTO_SPEAK] = autoSpeakResponses
        }
    }

    suspend fun updateAudioRecordWakeWordConfig(
        enabled: Boolean,
        sensitivity: Float
    ) {
        context.jarvisDataStore.edit {
            it[Keys.AUDIO_RECORD_WAKE_WORD_ENABLED] = enabled
            it[Keys.WAKE_WORD_SENSITIVITY] = sensitivity.coerceIn(0.2f, 1.0f)
        }
    }

    suspend fun updateBackgroundModePreferences(
        voiceListeningInBgEnabled: Boolean,
        continuousConversationMode: Boolean
    ) {
        context.jarvisDataStore.edit {
            it[Keys.VOICE_BG_ENABLED] = voiceListeningInBgEnabled
            it[Keys.CONTINUOUS_CONVERSATION] = continuousConversationMode
        }
    }

    suspend fun updateLanTriggerConfig(
        enabled: Boolean,
        port: Int
    ) {
        val safePort = port.coerceIn(1024, 65535)
        context.jarvisDataStore.edit { prefs ->
            prefs[Keys.LAN_TRIGGER_ENABLED] = enabled
            prefs[Keys.LAN_TRIGGER_PORT] = safePort
            if (enabled && prefs[Keys.LAN_TRIGGER_TOKEN].isNullOrBlank()) {
                prefs[Keys.LAN_TRIGGER_TOKEN] = generateSecureToken()
            }
        }
    }

    suspend fun regenerateLanTriggerToken(): String {
        val newToken = generateSecureToken()
        context.jarvisDataStore.edit { prefs ->
            prefs[Keys.LAN_TRIGGER_TOKEN] = newToken
        }
        return newToken
    }

    suspend fun updateRemoteUpdateConfig(
        githubRepo: String,
        fdroidRepoUrl: String,
        autoCheckUpdates: Boolean
    ) {
        context.jarvisDataStore.edit { prefs ->
            prefs[Keys.GITHUB_REPO] = githubRepo.trim()
            prefs[Keys.FDROID_REPO_URL] = fdroidRepoUrl.trim()
            prefs[Keys.AUTO_CHECK_UPDATES] = autoCheckUpdates
        }
    }

    suspend fun updateThemeMode(mode: AppThemeMode) {
        context.jarvisDataStore.edit {
            it[Keys.THEME_MODE] = mode.name
            it[Keys.DARK_THEME] = mode.isDark
        }
    }

    suspend fun updateCustomAccentColor(argb: Long) {
        context.jarvisDataStore.edit {
            it[Keys.CUSTOM_ACCENT_COLOR] = argb
        }
    }

    suspend fun updateDarkTheme(enabled: Boolean) {
        updateThemeMode(if (enabled) AppThemeMode.OBSIDIAN else AppThemeMode.DAYLIGHT)
    }

    suspend fun updateSkipAccountSignIn(skipped: Boolean) {
        context.jarvisDataStore.edit {
            it[Keys.SKIP_ACCOUNT_SIGN_IN] = skipped
        }
    }

    suspend fun updateTtsVoiceName(voiceName: String) {
        context.jarvisDataStore.edit {
            it[Keys.TTS_VOICE_NAME] = voiceName.trim()
        }
    }

    suspend fun updateTtsSpeechRate(rate: Float) {
        context.jarvisDataStore.edit {
            it[Keys.TTS_SPEECH_RATE] = rate.coerceIn(0.5f, 2.0f)
        }
    }

    suspend fun updateTtsPitch(pitch: Float) {
        context.jarvisDataStore.edit {
            it[Keys.TTS_PITCH] = pitch.coerceIn(0.5f, 2.0f)
        }
    }

    suspend fun resetTtsSettings() {
        context.jarvisDataStore.edit {
            it[Keys.TTS_VOICE_NAME] = ""
            it[Keys.TTS_SPEECH_RATE] = 1.0f
            it[Keys.TTS_PITCH] = 1.0f
        }
    }

    suspend fun updateActiveAgentId(agentId: String) {
        context.jarvisDataStore.edit {
            it[Keys.ACTIVE_AGENT_ID] = agentId.ifBlank { "agent_default" }
        }
    }

    suspend fun updateFloatingHudEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit {
            it[Keys.FLOATING_HUD_ENABLED] = enabled
        }
    }

    suspend fun updateFloatingHudOpacity(opacity: Float) {
        context.jarvisDataStore.edit {
            it[Keys.FLOATING_HUD_OPACITY] = com.example.overlay.FloatingHudConfigHelper.clampOpacity(opacity)
        }
    }

    suspend fun updateFloatingBubbleOpacity(opacity: Float) {
        context.jarvisDataStore.edit {
            it[Keys.FLOATING_BUBBLE_OPACITY] = com.example.overlay.FloatingHudConfigHelper.clampBubbleOpacity(opacity)
        }
    }

    suspend fun updateFloatingBubbleSizeDp(sizeDp: Int) {
        context.jarvisDataStore.edit {
            it[Keys.FLOATING_BUBBLE_SIZE_DP] = com.example.overlay.FloatingHudConfigHelper.clampBubbleSizeDp(sizeDp)
        }
    }

    suspend fun updateFloatingHudQuickActions(actions: List<com.example.overlay.HudQuickAction>) {
        context.jarvisDataStore.edit {
            it[Keys.FLOATING_HUD_QUICK_ACTIONS] = com.example.overlay.FloatingHudConfigHelper.toCsv(actions)
        }
    }

    suspend fun updateWidgetAppearance(
        framelessMode: Boolean? = null,
        backgroundOpacity: Float? = null,
        buttonOpacity: Float? = null,
        cornerRadiusDp: Int? = null,
        showHeader: Boolean? = null,
        showLabels: Boolean? = null,
        showStatusInfo: Boolean? = null,
        showBorder: Boolean? = null
    ) {
        context.jarvisDataStore.edit { prefs ->
            framelessMode?.let { prefs[Keys.WIDGET_FRAMELESS_MODE] = it }
            backgroundOpacity?.let {
                prefs[Keys.WIDGET_BG_OPACITY] = com.example.widget.WidgetConfigHelper.clampBgOpacity(it)
            }
            buttonOpacity?.let {
                prefs[Keys.WIDGET_BTN_OPACITY] = com.example.widget.WidgetConfigHelper.clampBtnOpacity(it)
            }
            cornerRadiusDp?.let {
                prefs[Keys.WIDGET_CORNER_RADIUS_DP] = com.example.widget.WidgetConfigHelper.clampCornerRadiusDp(it)
            }
            showHeader?.let { prefs[Keys.WIDGET_SHOW_HEADER] = it }
            showLabels?.let { prefs[Keys.WIDGET_SHOW_LABELS] = it }
            showStatusInfo?.let { prefs[Keys.WIDGET_SHOW_STATUS_INFO] = it }
            showBorder?.let { prefs[Keys.WIDGET_SHOW_BORDER] = it }
        }
    }

    suspend fun updateWidgetQuickActions(actions: List<com.example.widget.WidgetQuickAction>) {
        context.jarvisDataStore.edit {
            it[Keys.WIDGET_QUICK_ACTIONS] = com.example.widget.WidgetConfigHelper.toCsv(actions)
        }
    }

    suspend fun resetWidgetPreferencesToDefault() {
        context.jarvisDataStore.edit { prefs ->
            prefs[Keys.WIDGET_FRAMELESS_MODE] = false
            prefs[Keys.WIDGET_BG_OPACITY] = com.example.widget.DEFAULT_WIDGET_BG_OPACITY
            prefs[Keys.WIDGET_BTN_OPACITY] = com.example.widget.DEFAULT_WIDGET_BTN_OPACITY
            prefs[Keys.WIDGET_CORNER_RADIUS_DP] = com.example.widget.DEFAULT_WIDGET_CORNER_DP
            prefs[Keys.WIDGET_SHOW_HEADER] = true
            prefs[Keys.WIDGET_SHOW_LABELS] = true
            prefs[Keys.WIDGET_SHOW_STATUS_INFO] = true
            prefs[Keys.WIDGET_SHOW_BORDER] = true
            prefs[Keys.WIDGET_QUICK_ACTIONS] = com.example.widget.WidgetConfigHelper.toCsv(
                com.example.widget.WidgetQuickAction.DEFAULT_ACTIONS
            )
        }
    }

    suspend fun updateAudioVisualizerMode(mode: com.example.voice.AudioVisualizerMode) {
        context.jarvisDataStore.edit { prefs ->
            prefs[Keys.AUDIO_VISUALIZER_MODE] = mode.name
        }
    }

    suspend fun updateGlobalformConfig(
        config: com.example.voice.GlobalformConfig,
        alsoActivateGlobalformMode: Boolean = false
    ) {
        context.jarvisDataStore.edit { prefs ->
            prefs[Keys.GLOBALFORM_STYLE] = config.style.name
            prefs[Keys.GLOBALFORM_ENGINE] = config.engine.name
            prefs[Keys.GLOBALFORM_REACTIVITY] = config.reactivity.name
            prefs[Keys.GLOBALFORM_LAYERS] = config.layers.serialize()
            if (alsoActivateGlobalformMode) {
                prefs[Keys.AUDIO_VISUALIZER_MODE] = com.example.voice.AudioVisualizerMode.GLOBALFORM.name
            }
        }
    }


    /**
     * Exporta todas as preferências cruas (nome -> {t, v}) para o backup de
     * migração entre pacotes (ver LegacyDataMigration).
     */
    suspend fun exportRawPreferences(): Map<String, Map<String, Any>> {
        val prefs = context.jarvisDataStore.data.first()
        val result = mutableMapOf<String, Map<String, Any>>()
        for ((key, value) in prefs.asMap()) {
            result[key.name] = when (value) {
                is Boolean -> mapOf("t" to "boolean", "v" to value)
                is Int -> mapOf("t" to "int", "v" to value)
                is Long -> mapOf("t" to "long", "v" to value)
                is Float -> mapOf("t" to "float", "v" to value.toDouble())
                is Double -> mapOf("t" to "double", "v" to value)
                is Set<*> -> mapOf("t" to "stringSet", "v" to value.map { it.toString() })
                else -> mapOf("t" to "string", "v" to value.toString())
            }
        }
        return result
    }

    /** Importa preferências cruas do backup; retorna quantas chaves entraram. */
    suspend fun importRawPreferences(json: org.json.JSONObject): Int {
        var count = 0
        context.jarvisDataStore.edit { prefs ->
            val names = json.keys()
            while (names.hasNext()) {
                val name = names.next()
                val wrapped = json.optJSONObject(name) ?: continue
                when (wrapped.optString("t")) {
                    "boolean" -> prefs[booleanPreferencesKey(name)] = wrapped.optBoolean("v")
                    "int" -> prefs[intPreferencesKey(name)] = wrapped.optInt("v")
                    "long" -> prefs[longPreferencesKey(name)] = wrapped.optLong("v")
                    "float" -> prefs[floatPreferencesKey(name)] =
                        wrapped.optDouble("v").toFloat()
                    "double" -> prefs[doublePreferencesKey(name)] = wrapped.optDouble("v")
                    "stringSet" -> {
                        val arr = wrapped.optJSONArray("v") ?: org.json.JSONArray()
                        val set = mutableSetOf<String>()
                        for (i in 0 until arr.length()) set.add(arr.optString(i))
                        prefs[stringSetPreferencesKey(name)] = set
                    }
                    "string" -> prefs[stringPreferencesKey(name)] = wrapped.optString("v")
                    else -> continue
                }
                count++
            }
        }
        return count
    }

    suspend fun clearAllSettings() {
        context.jarvisDataStore.edit { it.clear() }
    }

    private fun generateSecureToken(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
