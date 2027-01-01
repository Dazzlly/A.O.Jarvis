package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NavigateNext
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.cloud.FirebaseRuntimeConfig
import com.example.cloud.onGoogleSignInClicked
import com.example.cloud.signOutWithCredentialClear
import com.example.core.AppDestination
import com.example.core.AppUiCommand
import com.example.core.AppUpdateState
import com.example.core.GuidedTourStep
import com.example.core.PermissionsManager
import com.example.data.AppThemeMode
import com.example.ui.screens.AboutAppScreen
import com.example.ui.screens.AutomationsScreen
import com.example.ui.screens.BatteryOptimizationPromptDialog
import com.example.ui.screens.BatteryOptimizationWarningBanner
import com.example.ui.screens.ConsoleScreen
import com.example.ui.screens.EnginesScreen
import com.example.ui.screens.LocalModelsScreen
import com.example.ui.screens.PrivacySecurityScreen
import com.example.ui.screens.TelemetryScreen
import com.example.ui.screens.ToolsMemoryScreen
import com.example.ui.screens.TtsSettingsScreen
import com.example.ui.theme.JarvisThemeBackdrop
import com.example.ui.theme.OpenJarvisTheme

import kotlinx.coroutines.launch

enum class JarvisTab(
    val destination: AppDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    CONSOLE(AppDestination.CONSOLE, R.string.nav_console, Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq, "nav_console"),
    TOOLS(AppDestination.TOOLS, R.string.nav_tools, Icons.Filled.Terminal, Icons.Outlined.Terminal, "nav_tools"),
    AUTOMATIONS(AppDestination.AUTOMATIONS, R.string.nav_automations, Icons.Filled.AccountTree, Icons.Outlined.AccountTree, "nav_automations"),
    ENGINES(AppDestination.ENGINES, R.string.nav_engines, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_engines"),
    LOCAL_MODELS(AppDestination.LOCAL_MODELS, R.string.nav_local_models, Icons.Filled.Memory, Icons.Outlined.Memory, "nav_local_models"),
    TELEMETRY(AppDestination.TELEMETRY, R.string.nav_telemetry, Icons.Filled.Insights, Icons.Outlined.Insights, "nav_telemetry"),
    PRIVACY(AppDestination.PRIVACY, R.string.nav_privacy, Icons.Filled.Security, Icons.Outlined.Security, "nav_privacy"),
    ABOUT(AppDestination.ABOUT, R.string.nav_about, Icons.Filled.Info, Icons.Outlined.Info, "nav_about")
}

@Composable
fun OpenJarvisApp(
    viewModel: OpenJarvisViewModel,
    assistantLaunchSignal: Int = 0,
    liveVoiceLaunchSignal: Int = 0,
    widgetHudLaunchSignal: Int = 0,
    hudScreenShareSignal: Int = 0,
    widgetEverydayToolsSignal: Int = 0,
    currentTab: JarvisTab? = null,
    onTabChange: ((JarvisTab) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val commands by viewModel.voiceCommands.collectAsStateWithLifecycle()
    val offlineVoiceCommands by viewModel.offlineVoiceCommands.collectAsStateWithLifecycle()
    val traces by viewModel.traces.collectAsStateWithLifecycle()
    val voiceCommandLogs by viewModel.voiceCommandLogs.collectAsStateWithLifecycle()
    val streamingState by viewModel.streamingState.collectAsStateWithLifecycle()
    val assistantState by viewModel.assistantState.collectAsStateWithLifecycle()
    val networkState by viewModel.networkState.collectAsStateWithLifecycle()
    val lanServerState by viewModel.lanServerState.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val wakeWordState by viewModel.wakeWordState.collectAsStateWithLifecycle()
    val liveVoiceState by viewModel.liveVoiceState.collectAsStateWithLifecycle()
    val ttsStatus by viewModel.ttsStatus.collectAsStateWithLifecycle()
    val availableTtsVoices by viewModel.availableTtsVoices.collectAsStateWithLifecycle()
    val activeTtsVoiceName by viewModel.activeTtsVoiceName.collectAsStateWithLifecycle()
    val isTtsSpeaking by viewModel.isTtsSpeaking.collectAsStateWithLifecycle()
    val speechVisualizerTelemetry by viewModel.speechVisualizerTelemetry.collectAsStateWithLifecycle()
    val guidedTour by viewModel.guidedTour.collectAsStateWithLifecycle()
    val ollamaHealth by viewModel.ollamaHealth.collectAsStateWithLifecycle()
    val isProbingOllama by viewModel.isProbingOllama.collectAsStateWithLifecycle()
    val geminiProbeResult by viewModel.geminiProbeResult.collectAsStateWithLifecycle()
    val isProbingGemini by viewModel.isProbingGemini.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val fdroidRepoStatus by viewModel.fdroidRepoStatus.collectAsStateWithLifecycle()
    val screenShareState by viewModel.screenShareState.collectAsStateWithLifecycle()
    val deviceSettingsSnapshot by viewModel.deviceSettingsSnapshot.collectAsStateWithLifecycle()
    val deviceControlServiceState by viewModel.deviceControlServiceState.collectAsStateWithLifecycle()
    val cloudSyncSummary by viewModel.cloudSyncSummary.collectAsStateWithLifecycle()
    val defaultAssistantStatus by viewModel.defaultAssistantStatus.collectAsStateWithLifecycle()
    val batteryOptimizationStatus by viewModel.batteryOptimizationStatus.collectAsStateWithLifecycle()
    val selfEvolutionState by viewModel.selfEvolutionState.collectAsStateWithLifecycle()
    val hasGitHubToken by viewModel.hasGitHubToken.collectAsStateWithLifecycle()
    val externalProviders by viewModel.externalProviders.collectAsStateWithLifecycle()
    val activeExternalProviderId by viewModel.activeExternalProviderId.collectAsStateWithLifecycle()
    val externalProbeResult by viewModel.externalProbeResult.collectAsStateWithLifecycle()
    val probingExternalProviderId by viewModel.probingExternalProviderId.collectAsStateWithLifecycle()
    val agents by viewModel.agents.collectAsStateWithLifecycle()
    val skills by viewModel.skills.collectAsStateWithLifecycle()
    val plugins by viewModel.plugins.collectAsStateWithLifecycle()
    val lastPluginTestResult by viewModel.lastPluginTestResult.collectAsStateWithLifecycle()
    val codingState by viewModel.codingState.collectAsStateWithLifecycle()
    val floatingHudState by viewModel.floatingHudState.collectAsStateWithLifecycle()
    val smartHomeDevices by viewModel.smartHomeDevices.collectAsStateWithLifecycle()
    val smartHomeRoutines by viewModel.smartHomeRoutines.collectAsStateWithLifecycle()
    val scheduledAiAutomations by viewModel.scheduledAiAutomations.collectAsStateWithLifecycle()
    val aiAutomationRuntimeState by viewModel.aiAutomationRuntimeState.collectAsStateWithLifecycle()
    val automationWebhooks by viewModel.automationWebhooks.collectAsStateWithLifecycle()
    val automationFlows by viewModel.automationFlows.collectAsStateWithLifecycle()
    val automationFlowRunLogs by viewModel.automationFlowRunLogs.collectAsStateWithLifecycle()
    val isExecutingAutomationFlow by viewModel.isExecutingAutomationFlow.collectAsStateWithLifecycle()
    val whatsAppCloudConfig by viewModel.whatsAppCloudConfig.collectAsStateWithLifecycle()
    val whatsAppInboxMessages by viewModel.whatsAppInboxMessages.collectAsStateWithLifecycle()
    val appApiConnectors by viewModel.appApiConnectors.collectAsStateWithLifecycle()
    val lastAutomationActionBanner by viewModel.lastAutomationActionBanner.collectAsStateWithLifecycle()
    val customLocalModels by viewModel.customLocalModels.collectAsStateWithLifecycle()
    val downloadedLocalModelFiles by viewModel.downloadedLocalModelFiles.collectAsStateWithLifecycle()
    val activeLocalModelDownload by viewModel.activeLocalModelDownload.collectAsStateWithLifecycle()
    val pendingDefaultLocalModelPrompt by viewModel.pendingDefaultLocalModelPrompt.collectAsStateWithLifecycle()
    val localModelStatusBanner by viewModel.localModelStatusBanner.collectAsStateWithLifecycle()
    val deviceRamSnapshot by viewModel.deviceRamSnapshot.collectAsStateWithLifecycle()
    val freeLocalStorageBytes by viewModel.freeLocalStorageBytes.collectAsStateWithLifecycle()
    val privacyInventory by viewModel.privacyInventory.collectAsStateWithLifecycle()
    val isPrivacyBusy by viewModel.isPrivacyBusy.collectAsStateWithLifecycle()
    val privacyStatusBanner by viewModel.privacyStatusBanner.collectAsStateWithLifecycle()
    val everydayToolsState by viewModel.everydayToolsState.collectAsStateWithLifecycle()
    val lastLocalModelTestResult by viewModel.lastLocalModelTestResult.collectAsStateWithLifecycle()
    val isTestingLocalModel by viewModel.isTestingLocalModel.collectAsStateWithLifecycle()

    val activeExternalProviderLabel = remember(externalProviders, activeExternalProviderId) {
        externalProviders.firstOrNull { it.id == activeExternalProviderId }?.name
            ?: externalProviders.firstOrNull { it.enabled && it.hasApiKey }?.name
    }

    var internalTab by rememberSaveable { mutableStateOf(JarvisTab.CONSOLE) }
    val activeTab = currentTab ?: internalTab
    val setActiveTab: (JarvisTab) -> Unit = { next ->
        internalTab = next
        onTabChange?.invoke(next)
    }
    var showTtsSettingsScreen by rememberSaveable { mutableStateOf(false) }
    var showBatteryOptPromptDialog by rememberSaveable { mutableStateOf(false) }
    var batteryBannerDismissed by rememberSaveable { mutableStateOf(false) }
    var isLifecycleResumed by remember { mutableStateOf(true) }
    var selectedConsoleMode by rememberSaveable { mutableIntStateOf(0) } // 0 = Native STT & Chat, 1 = Gemini Live
    var selectedToolsTab by rememberSaveable { mutableIntStateOf(2) } // 2 = Code Studio, 3 = Agentes & Skills, 0 = Comandos, 1 = Memórias
    var selfEvolutionDraft by rememberSaveable { mutableStateOf("") }
    var permissionRevision by remember { mutableIntStateOf(0) }
    var overlayPermissionRevision by remember { mutableIntStateOf(0) }
    var returnToHudAfterScreenShare by remember { mutableStateOf(false) }
    var autoPermissionsPrompted by rememberSaveable { mutableStateOf(false) }
    var autoUpdateChecked by rememberSaveable { mutableStateOf(false) }
    var updateBannerDismissed by rememberSaveable { mutableStateOf(false) }
    var showEverydayToolsSheet by rememberSaveable { mutableStateOf(false) }
    var everydayToolsInitialTab by rememberSaveable { mutableStateOf(com.example.ui.screens.EverydayToolTab.DOCUMENTS) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val openDrawer: () -> Unit = {
        scope.launch { drawerState.open() }
    }
    val hasOverlayPermission = remember(overlayPermissionRevision, isLifecycleResumed) {
        viewModel.canDrawOverlays()
    }

    val permissionItems = remember(permissionRevision) {
        PermissionsManager.getPermissionSnapshot(context)
    }
    val missingPermissionsCount = remember(permissionItems) {
        permissionItems.count { !it.isGranted }
    }
    val hasMicPermission = remember(permissionRevision) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    var pendingPermissionAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingRequiresMic by remember { mutableStateOf(false) }

    // Report active tab to AppSelfController so Jarvis always knows where it is
    LaunchedEffect(activeTab) {
        viewModel.reportCurrentDestination(activeTab.destination)
    }

    BackHandler(enabled = drawerState.isOpen || showTtsSettingsScreen || activeTab != JarvisTab.CONSOLE) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            showTtsSettingsScreen -> showTtsSettingsScreen = false
            else -> setActiveTab(JarvisTab.CONSOLE)
        }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        permissionRevision += 1
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

        if (pendingPermissionAction != null) {
            if (micGranted || !pendingRequiresMic) {
                pendingPermissionAction?.invoke()
            } else {
                Toast.makeText(
                    context,
                    "Permissão de microfone necessária para voz nativa, Gemini Live e escuta em background.",
                    Toast.LENGTH_LONG
                ).show()
            }
        } else {
            val grantedNow = grants.values.count { it }
            if (grantedNow > 0) {
                Toast.makeText(
                    context,
                    "$grantedNow permissão(ões) de autonomia ativada(s) para o A.O.Jarvis.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        pendingPermissionAction = null
        pendingRequiresMic = false
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startScreenShare(result.resultCode, data)
            Toast.makeText(
                context,
                "Compartilhamento de tela ativo! Pergunte ao A.O.Jarvis sobre o que estiver vendo.",
                Toast.LENGTH_LONG
            ).show()
        } else {
            Toast.makeText(context, "Compartilhamento de tela cancelado.", Toast.LENGTH_SHORT).show()
        }
        if (returnToHudAfterScreenShare) {
            returnToHudAfterScreenShare = false
            (context as? Activity)?.moveTaskToBack(true)
            viewModel.expandFloatingHudNow()
        }
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        overlayPermissionRevision += 1
        if (viewModel.canDrawOverlays()) {
            viewModel.setFloatingHudEnabled(true)
            Toast.makeText(
                context,
                "Botão flutuante A.O.Jarvis ativado!",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            setActiveTab(JarvisTab.CONSOLE)
            selectedConsoleMode = 0
            viewModel.analyzePickedImageUri(uri)
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.loadDocumentFromUri(uri)
        }
    }

    val firebaseConfigRevision by FirebaseRuntimeConfig.configRevision.collectAsStateWithLifecycle()
    val authStateRevision by FirebaseRuntimeConfig.authStateRevision.collectAsStateWithLifecycle()
    val firebaseDiagnostics = remember(context, firebaseConfigRevision, authStateRevision, isProbingGemini, cloudSyncSummary.isAuthenticated) {
        FirebaseRuntimeConfig.inspectDiagnostics(context)
    }
    val isFirebaseAvailable = firebaseDiagnostics.isFirebaseInitialized
    var isGoogleSigningIn by remember { mutableStateOf(false) }
    var googleAuthErrorMessage by remember { mutableStateOf<String?>(null) }

    val googleServicesPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Não foi possível ler o arquivo selecionado.")
            }.fold(
                onSuccess = { jsonText ->
                    FirebaseRuntimeConfig.importGoogleServicesJson(context, jsonText).fold(
                        onSuccess = { projectId ->
                            Toast.makeText(
                                context,
                                "Firebase ativado ($projectId)! Agora você pode entrar com Google.",
                                Toast.LENGTH_LONG
                            ).show()
                        },
                        onFailure = { err ->
                            Toast.makeText(
                                context,
                                "Arquivo inválido: ${err.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    )
                },
                onFailure = { err ->
                    Toast.makeText(
                        context,
                        "Erro ao abrir google-services.json: ${err.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            )
        }
    }

    val defaultAssistantRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.refreshDefaultAssistantStatus()
        if (result.resultCode == Activity.RESULT_OK) {
            Toast.makeText(
                context,
                "A.O.Jarvis definido como Assistente Digital Padrão!",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val batteryOptimizationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshBatteryOptimizationStatus()
        if (viewModel.batteryOptimizationStatus.value.isIgnoringOptimizations) {
            batteryBannerDismissed = true
            Toast.makeText(
                context,
                "Otimização de bateria ignorada! O serviço em segundo plano ficará protegido.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // Auto-refresh Default Assistant, Battery Optimization, Device Settings & AudioRecord Wake-Word lifecycle
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isLifecycleResumed = true
                    overlayPermissionRevision += 1
                    viewModel.refreshDefaultAssistantStatus()
                    viewModel.refreshBatteryOptimizationStatus()
                    viewModel.refreshDeviceSettings()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isLifecycleResumed = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            isLifecycleResumed = false
            viewModel.syncForegroundWakeWordMonitoring(appInForeground = false, isNativeConsoleMode = false)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(
        isLifecycleResumed,
        hasMicPermission,
        activeTab,
        selectedConsoleMode,
        showTtsSettingsScreen,
        settings.audioRecordWakeWordEnabled,
        settings.wakeWord,
        settings.wakeWordSensitivity,
        voiceState.isBackgroundRunning
    ) {
        viewModel.syncForegroundWakeWordMonitoring(
            appInForeground = isLifecycleResumed && hasMicPermission,
            isNativeConsoleMode = !showTtsSettingsScreen &&
                activeTab == JarvisTab.CONSOLE &&
                selectedConsoleMode == 0
        )
    }

    fun requestAllAutonomyPermissions() {
        val missing = PermissionsManager.missingPermissions(context)
        if (missing.isEmpty()) {
            Toast.makeText(context, "Todas as permissões de autonomia já estão ativas!", Toast.LENGTH_SHORT).show()
        } else {
            pendingPermissionAction = null
            pendingRequiresMic = false
            permissionsLauncher.launch(missing)
        }
    }

    fun requestPermissionsAndRun(
        requireMic: Boolean = true,
        includeNotifications: Boolean = false,
        onGranted: () -> Unit = {}
    ) {
        val toRequest = mutableListOf<String>()
        if (requireMic &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            toRequest.add(Manifest.permission.RECORD_AUDIO)
        }
        if (includeNotifications &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            toRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (toRequest.isEmpty()) {
            onGranted()
        } else {
            pendingRequiresMic = requireMic
            pendingPermissionAction = onGranted
            permissionsLauncher.launch(toRequest.toTypedArray())
        }
    }

    fun launchScreenShareFlow() {
        val startProjection = {
            mediaProjectionLauncher.launch(viewModel.createScreenCaptureIntent())
        }
        requestPermissionsAndRun(
            requireMic = false,
            includeNotifications = true,
            onGranted = startProjection
        )
    }

    fun launchDefaultAssistantConfigFlow() {
        val roleIntent = viewModel.createDefaultAssistantRoleIntent()
        if (roleIntent != null) {
            runCatching {
                defaultAssistantRoleLauncher.launch(roleIntent)
            }.onFailure {
                val fallback = viewModel.openDefaultAssistantSettings()
                Toast.makeText(context, fallback.message, Toast.LENGTH_SHORT).show()
            }
        } else {
            val res = viewModel.openDefaultAssistantSettings()
            Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
        }
    }

    fun launchBatteryOptimizationExemptionFlow() {
        val intent = viewModel.createBatteryOptimizationRequestIntent()
        runCatching {
            batteryOptimizationLauncher.launch(intent)
        }.onFailure {
            val fallback = viewModel.openBatteryOptimizationSettings()
            Toast.makeText(context, fallback.message, Toast.LENGTH_SHORT).show()
        }
    }

    fun checkAndPromptBatteryOptimizationIfNeeded() {
        viewModel.refreshBatteryOptimizationStatus()
        if (!viewModel.batteryOptimizationStatus.value.isIgnoringOptimizations) {
            batteryBannerDismissed = false
            showBatteryOptPromptDialog = true
        }
    }

    fun launchOverlayPermissionFlow() {
        runCatching {
            overlayPermissionLauncher.launch(viewModel.createOverlayPermissionIntent())
        }.onFailure {
            Toast.makeText(
                context,
                "Abra as Configurações do Android > Exibir sobre outros apps para liberar o botão flutuante.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun toggleFloatingHudFromUi(enable: Boolean) {
        if (!enable) {
            viewModel.setFloatingHudEnabled(false)
            return
        }
        if (!viewModel.canDrawOverlays()) {
            launchOverlayPermissionFlow()
            return
        }
        requestPermissionsAndRun(requireMic = false, includeNotifications = true) {
            viewModel.setFloatingHudEnabled(true)
        }
    }

    // Automatically open Console and start voice listening when triggered via Default Assistant gesture / Widget
    LaunchedEffect(assistantLaunchSignal) {
        if (assistantLaunchSignal > 0) {
            showTtsSettingsScreen = false
            setActiveTab(JarvisTab.CONSOLE)
            selectedConsoleMode = 0
            requestPermissionsAndRun(requireMic = true, includeNotifications = false) {
                if (!voiceState.isListening) {
                    viewModel.onMicButtonClicked()
                }
            }
        }
    }

    // Start Gemini Live real-time voice directly when triggered from a Home Screen Widget
    LaunchedEffect(liveVoiceLaunchSignal) {
        if (liveVoiceLaunchSignal > 0) {
            showTtsSettingsScreen = false
            setActiveTab(JarvisTab.CONSOLE)
            selectedConsoleMode = 1
            requestPermissionsAndRun(requireMic = true, includeNotifications = false) {
                viewModel.startLiveSession()
            }
        }
    }

    // Open & expand Floating HUD (or request overlay permission) when triggered from a Home Screen Widget fallback
    LaunchedEffect(widgetHudLaunchSignal) {
        if (widgetHudLaunchSignal > 0) {
            if (!viewModel.canDrawOverlays()) {
                launchOverlayPermissionFlow()
            } else {
                requestPermissionsAndRun(requireMic = false, includeNotifications = true) {
                    viewModel.setFloatingHudEnabled(true)
                    viewModel.expandFloatingHudNow()
                }
            }
        }
    }

    // Launch MediaProjection consent when triggered from the background Floating HUD and return to background seamlessly
    LaunchedEffect(hudScreenShareSignal) {
        if (hudScreenShareSignal > 0) {
            returnToHudAfterScreenShare = true
            launchScreenShareFlow()
        }
    }

    // Open Everyday AI Tools directly when launched from a home screen widget
    LaunchedEffect(widgetEverydayToolsSignal) {
        if (widgetEverydayToolsSignal > 0) {
            setActiveTab(JarvisTab.CONSOLE)
            showEverydayToolsSheet = true
        }
    }

    // Restore Floating HUD service automatically if user previously enabled it and permission is granted
    LaunchedEffect(settings.floatingHudEnabled, hasOverlayPermission) {
        if (settings.floatingHudEnabled && hasOverlayPermission && !floatingHudState.isServiceRunning) {
            viewModel.setFloatingHudEnabled(true)
        }
    }

    // Automatically request all available safe autonomy permissions on first app entry
    LaunchedEffect(Unit) {
        if (!autoPermissionsPrompted) {
            autoPermissionsPrompted = true
            val missing = PermissionsManager.missingPermissions(context)
            if (missing.isNotEmpty()) {
                runCatching { permissionsLauncher.launch(missing) }
            }
        }
    }

    // Automatically check GitHub Releases once on startup when configured
    LaunchedEffect(settings.githubRepo, settings.autoCheckUpdates) {
        if (!autoUpdateChecked && settings.autoCheckUpdates && settings.githubRepo.isNotBlank()) {
            autoUpdateChecked = true
            viewModel.checkForUpdates(settings.githubRepo)
        }
    }

    // Collect Jarvis Self-Navigation & Self-Control UI Commands
    LaunchedEffect(viewModel) {
        viewModel.uiCommands.collect { command ->
            when (command) {
                is AppUiCommand.NavigateTo -> {
                    showTtsSettingsScreen = false
                    setActiveTab(
                        JarvisTab.entries.firstOrNull { it.destination == command.destination }
                            ?: JarvisTab.CONSOLE
                    )
                }

                is AppUiCommand.SetConsoleMode -> {
                    showTtsSettingsScreen = false
                    setActiveTab(JarvisTab.CONSOLE)
                    selectedConsoleMode = if (command.geminiLive) 1 else 0
                }

                is AppUiCommand.SetDarkTheme -> {
                    viewModel.updateDarkTheme(command.enabled)
                }

                is AppUiCommand.SetThemeMode -> {
                    viewModel.updateThemeMode(command.mode)
                }

                is AppUiCommand.SetRoutingMode -> {
                    viewModel.updateRoutingMode(command.mode)
                }

                is AppUiCommand.ToggleBackgroundService -> {
                    if (command.shouldRun) {
                        val needsMic = settings.voiceListeningInBgEnabled
                        requestPermissionsAndRun(requireMic = needsMic, includeNotifications = true) {
                            viewModel.startBackgroundServiceExplicitly()
                            checkAndPromptBatteryOptimizationIfNeeded()
                        }
                    } else {
                        viewModel.stopBackgroundServiceExplicitly()
                    }
                }

                is AppUiCommand.ToggleDeviceControlService -> {
                    if (command.shouldRun) {
                        requestPermissionsAndRun(requireMic = false, includeNotifications = true) {
                            viewModel.startDeviceControlService()
                        }
                    } else {
                        viewModel.stopDeviceControlService()
                    }
                }

                is AppUiCommand.ToggleFloatingHud -> {
                    toggleFloatingHudFromUi(command.enabled)
                }

                is AppUiCommand.SetLocalModel -> {
                    viewModel.setLocalModelTag(command.modelTag)
                }

                is AppUiCommand.SetActiveAgent -> {
                    viewModel.selectActiveAgentByQuery(command.agentQuery)
                }

                AppUiCommand.RequestAllPermissions -> {
                    requestAllAutonomyPermissions()
                }

                AppUiCommand.CreateNewSession -> {
                    viewModel.createNewSession()
                }

                AppUiCommand.ProbeOllama -> {
                    viewModel.probeOllama()
                }

                AppUiCommand.CheckUpdates -> {
                    updateBannerDismissed = false
                    viewModel.checkForUpdates()
                }

                AppUiCommand.RequestScreenShare -> {
                    if (!screenShareState.isSharing) {
                        launchScreenShareFlow()
                    }
                }

                AppUiCommand.StopScreenShare -> {
                    viewModel.stopScreenShare()
                }

                AppUiCommand.OpenTtsSettings -> {
                    viewModel.refreshTtsVoices()
                    showTtsSettingsScreen = true
                }

                AppUiCommand.PromptBatteryOptimization -> {
                    checkAndPromptBatteryOptimizationIfNeeded()
                }

                is AppUiCommand.StartSelfEvolution -> {
                    showTtsSettingsScreen = false
                    setActiveTab(JarvisTab.TOOLS)
                    selectedToolsTab = 2
                    selfEvolutionDraft = command.request
                    if (command.request.isNotBlank() && settings.githubRepo.isNotBlank() && hasGitHubToken) {
                        viewModel.generateSelfEvolutionProposal(command.request)
                    }
                }

                is AppUiCommand.ShowGuidanceBanner -> {
                    Toast.makeText(context, command.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    OpenJarvisTheme(
        themeMode = settings.themeMode,
        customAccentArgb = settings.customAccentColor
    ) {
        JarvisThemeBackdrop(themeMode = settings.themeMode) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = !showTtsSettingsScreen,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surface,
                        drawerContentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(284.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                val primaryGlow = MaterialTheme.colorScheme.primary
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .testTag("drawer_brand_logo"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val r = size.minDimension / 2f
                                        drawCircle(
                                            color = primaryGlow.copy(alpha = 0.28f),
                                            radius = r - 1.dp.toPx(),
                                            style = Stroke(width = 4.dp.toPx())
                                        )
                                    }
                                    Image(
                                        painter = painterResource(id = R.drawable.tron_data_disc_transparent),
                                        contentDescription = stringResource(R.string.app_name),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = viewModel.currentVersionLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                JarvisTab.entries.forEach { tab ->
                                    val selected = activeTab == tab && !showTtsSettingsScreen
                                    NavigationDrawerItem(
                                        label = { Text(stringResource(tab.labelRes)) },
                                        selected = selected,
                                        onClick = {
                                            showTtsSettingsScreen = false
                                            setActiveTab(tab)
                                            scope.launch { drawerState.close() }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        colors = NavigationDrawerItemDefaults.colors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary
                                        ),
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.TouchApp,
                                        contentDescription = null,
                                        tint = if (floatingHudState.isServiceRunning) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Botão Flutuante HUD",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        Text(
                                            text = if (floatingHudState.isServiceRunning) "Ativo em 2º plano" else "Desativado",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = settings.floatingHudEnabled && floatingHudState.isServiceRunning,
                                        onCheckedChange = { enable -> toggleFloatingHudFromUi(enable) },
                                        modifier = Modifier.testTag("drawer_floating_hud_switch")
                                    )
                                }
                            }
                        }
                    }
                }
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        contentWindowInsets = WindowInsets.safeDrawing
                    ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Interactive Jarvis Self-Guided Tour Banner
                        val activeStep = guidedTour.currentStep
                        AnimatedVisibility(visible = activeStep != null) {
                            if (activeStep != null) {
                                GuidedTourBanner(
                                    step = activeStep,
                                    isLastStep = activeStep.index >= guidedTour.steps.lastIndex,
                                    onNext = { viewModel.nextTourStep() },
                                    onStop = { viewModel.stopGuidedTour() }
                                )
                            }
                        }

                        // Remote Update Available Banner (GitHub Releases / F-Droid)
                        val availableUpdate = updateState as? AppUpdateState.UpdateAvailable
                        AnimatedVisibility(visible = availableUpdate != null && !updateBannerDismissed) {
                            if (availableUpdate != null) {
                                val fdroidUrl = settings.fdroidRepoUrl.ifBlank {
                                    viewModel.buildRawFdroidUrl(settings.githubRepo)
                                }
                                UpdateAvailableBanner(
                                    tagName = availableUpdate.release.tagName,
                                    hasFdroidUrl = fdroidUrl.isNotBlank(),
                                    onOpenFdroid = {
                                        val res = viewModel.openInFdroid(fdroidUrl)
                                        Toast.makeText(
                                            context,
                                            res.getOrElse { it.message ?: "Erro ao abrir F-Droid" },
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onOpenGitHub = {
                                        val res = viewModel.openGitHubRelease(availableUpdate.release.htmlUrl)
                                        Toast.makeText(
                                            context,
                                            res.getOrElse { it.message ?: "Erro ao abrir GitHub" },
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onDismiss = { updateBannerDismissed = true }
                                )
                            }
                        }

                        // Battery Optimization Warning Banner when Background Service is active while restricted
                        AnimatedVisibility(
                            visible = !showTtsSettingsScreen &&
                                voiceState.isBackgroundRunning &&
                                !batteryOptimizationStatus.isIgnoringOptimizations &&
                                !batteryBannerDismissed
                        ) {
                            BatteryOptimizationWarningBanner(
                                onRequestIgnore = { launchBatteryOptimizationExemptionFlow() },
                                onDismiss = { batteryBannerDismissed = true }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            if (showTtsSettingsScreen) {
                                TtsSettingsScreen(
                                    settings = settings,
                                    ttsStatus = ttsStatus,
                                    availableVoices = availableTtsVoices,
                                    activeVoiceName = activeTtsVoiceName,
                                    isTtsSpeaking = isTtsSpeaking,
                                    onBack = { showTtsSettingsScreen = false },
                                    onSelectVoice = { viewModel.updateTtsVoiceName(it) },
                                    onUpdateSpeechRate = { viewModel.updateTtsSpeechRate(it) },
                                    onUpdatePitch = { viewModel.updateTtsPitch(it) },
                                    onResetDefaults = { viewModel.resetTtsSettings() },
                                    onPreviewSpeech = { text, voiceOverride ->
                                        viewModel.previewTtsSample(text, voiceOverride)
                                    },
                                    onStopSpeaking = { viewModel.stopSpeaking() },
                                    onRefreshVoices = { viewModel.refreshTtsVoices() },
                                    onOpenSystemTtsSettings = { viewModel.openSystemTtsSettings() }
                                )
                            } else when (activeTab) {
                                JarvisTab.CONSOLE -> ConsoleScreen(
                                    sessions = sessions,
                                    activeSessionId = activeSessionId,
                                    messages = messages,
                                    streamingState = streamingState,
                                    assistantState = assistantState,
                                    networkState = networkState,
                                    lanServerState = lanServerState,
                                    voiceState = voiceState,
                                    wakeWordState = wakeWordState,
                                    liveVoiceState = liveVoiceState,
                                    screenShareState = screenShareState,
                                    batteryStatus = deviceControlServiceState.batteryStatus,
                                    isTtsSpeaking = isTtsSpeaking,
                                    speechVisualizerTelemetry = speechVisualizerTelemetry,
                                    selectedMode = selectedConsoleMode,
                                    onSelectMode = { selectedConsoleMode = it },
                                    settings = settings,
                                    hasMicPermission = hasMicPermission,
                                    missingPermissionsCount = missingPermissionsCount,
                                    onRequestAllPermissions = { requestAllAutonomyPermissions() },
                                    onRequestMicPermission = {
                                        requestPermissionsAndRun(requireMic = true, includeNotifications = true)
                                    },
                                    onSelectSession = { viewModel.switchSession(it) },
                                    onCreateNewSession = { viewModel.createNewSession() },
                                    onDeleteSession = { viewModel.deleteSession(it) },
                                    onSendPrompt = { viewModel.sendPrompt(it) },
                                    onSpeakMessage = { viewModel.speakText(it) },
                                    onStopSpeaking = { viewModel.stopSpeaking() },
                                    onStartGuidedTour = { viewModel.startGuidedTour() },
                                    onMicClick = {
                                        requestPermissionsAndRun(requireMic = true, includeNotifications = false) {
                                            viewModel.onMicButtonClicked()
                                        }
                                    },
                                    onToggleWakeWord = {
                                        requestPermissionsAndRun(requireMic = true, includeNotifications = false) {
                                            viewModel.toggleAudioRecordWakeWord()
                                        }
                                    },
                                    onToggleBackground = {
                                        val starting = !voiceState.isBackgroundRunning
                                        val needsMic = starting && settings.voiceListeningInBgEnabled
                                        requestPermissionsAndRun(
                                            requireMic = needsMic,
                                            includeNotifications = true
                                        ) {
                                            viewModel.toggleBackgroundService()
                                            if (starting) {
                                                checkAndPromptBatteryOptimizationIfNeeded()
                                            }
                                        }
                                    },
                                    onToggleScreenShare = {
                                        if (screenShareState.isSharing) {
                                            viewModel.stopScreenShare()
                                        } else {
                                            launchScreenShareFlow()
                                        }
                                    },
                                    onAnalyzeScreenNow = {
                                        viewModel.analyzeCurrentScreenNow()
                                    },
                                    onPickScreenshot = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onClearScreenShareError = { viewModel.clearScreenShareError() },
                                    onStartLiveSession = {
                                        requestPermissionsAndRun(requireMic = true, includeNotifications = false) {
                                            viewModel.startLiveSession()
                                        }
                                    },
                                    onStartLiveTranslation = { srcLang, tgtLang ->
                                        requestPermissionsAndRun(requireMic = true, includeNotifications = false) {
                                            viewModel.startLiveTranslationSession(srcLang, tgtLang)
                                        }
                                    },
                                    onStopLiveSession = { viewModel.stopLiveSession() },
                                    onClearChat = { viewModel.clearChat() },
                                    onDismissStreamError = { viewModel.dismissStreamError() },
                                    onClearVoiceError = { viewModel.clearVoiceError() },
                                    onClearLiveError = { viewModel.clearLiveError() },
                                    agents = agents,
                                    externalProviders = externalProviders,
                                    activeExternalProviderId = activeExternalProviderId,
                                    onSelectAgent = { viewModel.selectActiveAgent(it) },
                                    onSelectRoutingMode = { viewModel.updateRoutingMode(it) },
                                    onSelectGeminiModel = { viewModel.updateGeminiModel(it) },
                                    onSelectExternalProvider = { viewModel.selectActiveExternalProvider(it) },
                                    onOpenEverydayTools = { initialTab ->
                                        everydayToolsInitialTab = initialTab
                                        showEverydayToolsSheet = true
                                    },
                                    onOpenCodingStudio = {
                                        selectedToolsTab = 2
                                        setActiveTab(JarvisTab.TOOLS)
                                    },
                                    onOpenExtensionsHub = {
                                        selectedToolsTab = 3
                                        setActiveTab(JarvisTab.TOOLS)
                                    },
                                    onOpenDrawer = openDrawer
                                )

                                JarvisTab.ENGINES -> EnginesScreen(
                                    settings = settings,
                                    networkState = networkState,
                                    lanServerState = lanServerState,
                                    wakeWordState = wakeWordState,
                                    ttsStatus = ttsStatus,
                                    isTtsSpeaking = isTtsSpeaking,
                                    permissionItems = permissionItems,
                                    isBackgroundRunning = voiceState.isBackgroundRunning,
                                    ollamaHealth = ollamaHealth,
                                    isProbingOllama = isProbingOllama,
                                    onRequestAllPermissions = { requestAllAutonomyPermissions() },
                                    onTestTts = { viewModel.testTtsVoice() },
                                    onStopTts = { viewModel.stopSpeaking() },
                                    onReinitTts = { viewModel.reinitializeTts() },
                                    onOpenTtsSettings = {
                                        viewModel.refreshTtsVoices()
                                        showTtsSettingsScreen = true
                                    },
                                    batteryOptimizationStatus = batteryOptimizationStatus,
                                    onRefreshBatteryOptimization = { viewModel.refreshBatteryOptimizationStatus() },
                                    onRequestIgnoreBatteryOptimizations = { launchBatteryOptimizationExemptionFlow() },
                                    onOpenBatteryOptimizationSettings = { viewModel.openBatteryOptimizationSettings() },
                                    onUpdateRoutingMode = { viewModel.updateRoutingMode(it) },
                                    onUpdateOllamaConfig = { url, model -> viewModel.updateOllamaConfig(url, model) },
                                    onProbeOllama = { viewModel.probeOllama(it) },
                                    onRefreshNetwork = { viewModel.refreshNetworkState() },
                                    onUpdateGeminiModel = { viewModel.updateGeminiModel(it) },
                                    onUpdateLiveVoice = { viewModel.updateLiveVoice(it) },
                                    onUpdateTemperature = { viewModel.updateTemperature(it) },
                                    onUpdateSystemPrompt = { viewModel.updateSystemPrompt(it) },
                                    onUpdateVoicePreferences = { wakeOn, wake, offlineStt, autoSpeak ->
                                        viewModel.updateVoicePreferences(wakeOn, wake, offlineStt, autoSpeak)
                                    },
                                    onUpdateAudioRecordWakeWordConfig = { enabled, sensitivity ->
                                        viewModel.updateAudioRecordWakeWordConfig(enabled, sensitivity)
                                    },
                                    onUpdateBackgroundModePreferences = { voiceInBg, continuousMode ->
                                        viewModel.updateBackgroundModePreferences(voiceInBg, continuousMode)
                                    },
                                    onUpdateLanTriggerConfig = { enabled, port ->
                                        viewModel.updateLanTriggerConfig(enabled, port)
                                    },
                                    onRegenerateLanToken = { viewModel.regenerateLanTriggerToken() },
                                    onSendDesktopPing = {
                                        val cmdId = viewModel.sendDesktopBridgeCommand(
                                            action = "ping",
                                            message = "Ping unilateral enviado pelo A.O.Jarvis Android"
                                        )
                                        Toast.makeText(
                                            context,
                                            "Comando enviado à fila do Desktop ($cmdId)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onToggleBackgroundService = {
                                        val starting = !voiceState.isBackgroundRunning
                                        val needsMic = starting && settings.voiceListeningInBgEnabled
                                        requestPermissionsAndRun(
                                            requireMic = needsMic,
                                            includeNotifications = true
                                        ) {
                                            viewModel.toggleBackgroundService()
                                            if (starting) {
                                                checkAndPromptBatteryOptimizationIfNeeded()
                                            }
                                        }
                                    },
                                    updateState = updateState,
                                    fdroidRepoStatus = fdroidRepoStatus,
                                    currentVersionLabel = viewModel.currentVersionLabel,
                                    onUpdateRemoteUpdateConfig = { repo, fdroidUrl, autoCheck ->
                                        viewModel.updateRemoteUpdateConfig(repo, fdroidUrl, autoCheck)
                                    },
                                    onCheckForUpdates = {
                                        updateBannerDismissed = false
                                        viewModel.checkForUpdates(it)
                                    },
                                    onVerifyFdroidRepo = { viewModel.verifyFdroidRepo(it) },
                                    onBuildRawFdroidUrl = { viewModel.buildRawFdroidUrl(it) },
                                    onBuildDefaultFdroidUrl = { viewModel.buildDefaultFdroidUrl(it) },
                                    onOpenGitHubRelease = { viewModel.openGitHubRelease(it) },
                                    onOpenInFdroid = { viewModel.openInFdroid(it) },
                                    deviceSettingsSnapshot = deviceSettingsSnapshot,
                                    deviceControlServiceState = deviceControlServiceState,
                                    onToggleDeviceControlService = {
                                        if (deviceControlServiceState.isRunning) {
                                            viewModel.stopDeviceControlService()
                                        } else {
                                            requestPermissionsAndRun(
                                                requireMic = false,
                                                includeNotifications = true
                                            ) {
                                                viewModel.startDeviceControlService()
                                            }
                                        }
                                    },
                                    onRefreshDeviceSettings = { viewModel.refreshDeviceSettings() },
                                    onApplyPowerSaving = { viewModel.applyPowerSavingProfile() },
                                    onOpenWriteSettingsPermission = { viewModel.openWriteSettingsPermission() },
                                    onOpenDndPermission = { viewModel.openDndAccessPermission() },
                                    onSetDeviceBrightness = { viewModel.setDeviceBrightness(it) },
                                    onSetDeviceVolume = { viewModel.setDeviceVolume(it) },
                                    onToggleDeviceWifi = { viewModel.toggleDeviceWifi(it) },
                                    onToggleDeviceBluetooth = { viewModel.toggleDeviceBluetooth(it) },
                                    onToggleDeviceTorch = { viewModel.toggleDeviceTorch(it) },
                                    onToggleDeviceAutoRotate = { viewModel.toggleDeviceAutoRotate(it) },
                                    onToggleDeviceDnd = { viewModel.toggleDeviceDnd(it) },
                                    onOpenDevicePanel = { viewModel.openDeviceSystemPanel(it) },
                                    cloudSyncSummary = cloudSyncSummary,
                                    isFirebaseAvailable = isFirebaseAvailable,
                                    firebaseDiagnostics = firebaseDiagnostics,
                                    isGoogleSigningIn = isGoogleSigningIn,
                                    googleAuthErrorMessage = googleAuthErrorMessage,
                                    geminiProbeResult = geminiProbeResult,
                                    isProbingGemini = isProbingGemini,
                                    onProbeGeminiApi = { viewModel.probeGeminiApi() },
                                    onRefreshModelCatalog = { viewModel.refreshModelCatalogs() },
                                    onSyncCloudNow = { viewModel.syncAllToCloud() },
                                    onSignInGoogle = {
                                        googleAuthErrorMessage = null
                                        isGoogleSigningIn = true
                                        onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            onAuthSuccess = {
                                                isGoogleSigningIn = false
                                                googleAuthErrorMessage = null
                                                viewModel.updateSkipAccountSignIn(false)
                                                Toast.makeText(context, "Conta Google conectada!", Toast.LENGTH_SHORT).show()
                                            },
                                            onAuthError = { msg ->
                                                isGoogleSigningIn = false
                                                googleAuthErrorMessage = msg
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                            },
                                            scope = scope,
                                            onAuthCancelled = {
                                                isGoogleSigningIn = false
                                            }
                                        )
                                    },
                                    onSignOutGoogle = {
                                        googleAuthErrorMessage = null
                                        viewModel.updateSkipAccountSignIn(false)
                                        signOutWithCredentialClear(
                                            context = context,
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onSignOutComplete = {
                                                Toast.makeText(context, "Sessão Google encerrada.", Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    },
                                    onImportGoogleServicesJson = {
                                        runCatching {
                                            googleServicesPickerLauncher.launch(arrayOf("application/json", "*/*"))
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                "Não foi possível abrir o seletor de arquivos: ${err.message}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    defaultAssistantStatus = defaultAssistantStatus,
                                    onRefreshDefaultAssistant = { viewModel.refreshDefaultAssistantStatus() },
                                    onRequestSetDefaultAssistant = { launchDefaultAssistantConfigFlow() },
                                    onOpenDefaultAssistantSettings = { viewModel.openDefaultAssistantSettings() },
                                    onTestDefaultAssistantTrigger = {
                                        setActiveTab(JarvisTab.CONSOLE)
                                        selectedConsoleMode = 0
                                        requestPermissionsAndRun(requireMic = true, includeNotifications = false) {
                                            if (!voiceState.isListening) {
                                                viewModel.onMicButtonClicked()
                                            }
                                        }
                                    },
                                    onUpdateThemeMode = { viewModel.updateThemeMode(it) },
                                    onUpdateCustomAccentColor = { viewModel.updateCustomAccentColor(it) },
                                    externalProviders = externalProviders,
                                    activeExternalProviderId = activeExternalProviderId,
                                    externalProbeResult = externalProbeResult,
                                    probingExternalProviderId = probingExternalProviderId,
                                    onSaveExternalProvider = { id, name, platform, baseUrl, model, apiKey, setActive ->
                                        viewModel.saveExternalProvider(id, name, platform, baseUrl, model, apiKey, setActive)
                                    },
                                    onSelectExternalProvider = { viewModel.selectActiveExternalProvider(it) },
                                    onProbeExternalProvider = { viewModel.probeExternalProvider(it) },
                                    onDeleteExternalProvider = { viewModel.deleteExternalProvider(it) },
                                    hasOverlayPermission = hasOverlayPermission,
                                    floatingHudState = floatingHudState,
                                    onToggleFloatingHudEnabled = { enable -> toggleFloatingHudFromUi(enable) },
                                    onRequestOverlayPermission = { launchOverlayPermissionFlow() },
                                    onExpandFloatingHudNow = { viewModel.expandFloatingHudNow() },
                                    onUpdateFloatingHudOpacity = { viewModel.updateFloatingHudOpacity(it) },
                                    onUpdateFloatingBubbleOpacity = { viewModel.updateFloatingBubbleOpacity(it) },
                                    onUpdateFloatingBubbleSizeDp = { viewModel.updateFloatingBubbleSizeDp(it) },
                                    onUpdateFloatingHudQuickActions = { viewModel.updateFloatingHudQuickActions(it) },
                                    onUpdateWidgetAppearance = { frameless, bgOp, btnOp, radius, header, labels, status, border ->
                                        viewModel.updateWidgetAppearance(
                                            framelessMode = frameless,
                                            backgroundOpacity = bgOp,
                                            buttonOpacity = btnOp,
                                            cornerRadiusDp = radius,
                                            showHeader = header,
                                            showLabels = labels,
                                            showStatusInfo = status,
                                            showBorder = border
                                        )
                                    },
                                    onUpdateWidgetQuickActions = { viewModel.updateWidgetQuickActions(it) },
                                    onSyncWidgetFavoritesToHud = { viewModel.syncWidgetFavoritesToHud() },
                                    onImportHudFavoritesToWidget = { viewModel.importHudFavoritesToWidget() },
                                    onResetWidgetDefaults = { viewModel.resetWidgetPreferencesToDefault() },
                                    onUpdateAudioVisualizerMode = { viewModel.updateAudioVisualizerMode(it) },
                                    onUpdateGlobalformConfig = { cfg, activate -> viewModel.updateGlobalformConfig(cfg, activate) },
                                    speechVisualizerTelemetry = speechVisualizerTelemetry,
                                    onOpenDrawer = openDrawer
                                )

                                JarvisTab.TOOLS -> ToolsMemoryScreen(
                                    commands = commands,
                                    offlineVoiceCommands = offlineVoiceCommands,
                                    memories = memories,
                                    selectedTabIndex = selectedToolsTab,
                                    onSelectTabIndex = { selectedToolsTab = it },
                                    githubRepo = settings.githubRepo,
                                    hasGitHubToken = hasGitHubToken,
                                    selfEvolutionState = selfEvolutionState,
                                    selfEvolutionDraft = selfEvolutionDraft,
                                    onSaveGitHubToken = { viewModel.saveGitHubDevToken(it) },
                                    onClearGitHubToken = { viewModel.clearGitHubDevToken() },
                                    onGenerateSelfEvolution = { viewModel.generateSelfEvolutionProposal(it) },
                                    onApproveSelfEvolution = { viewModel.approveSelfEvolutionProposal(it) },
                                    onResetSelfEvolution = { viewModel.resetSelfEvolution() },
                                    onOpenGitHubUrl = { viewModel.openGitHubRelease(it) },
                                    onGoToEnginesRepoConfig = { setActiveTab(JarvisTab.ENGINES) },
                                    onAddCommand = { trigger, type, payload ->
                                        viewModel.addVoiceCommand(trigger, type, payload)
                                    },
                                    onToggleCommand = { viewModel.toggleVoiceCommand(it) },
                                    onDeleteCommand = { viewModel.deleteVoiceCommand(it) },
                                    onAddOfflineCommand = { trigger, aliases, actionKey, actionArg, desc ->
                                        viewModel.addOfflineVoiceCommand(trigger, aliases, actionKey, actionArg, desc)
                                    },
                                    onToggleOfflineCommand = { viewModel.toggleOfflineVoiceCommand(it) },
                                    onDeleteOfflineCommand = { viewModel.deleteOfflineVoiceCommand(it) },
                                    onRunCommandNow = { phrase ->
                                        viewModel.sendPrompt(phrase, sourceTag = "TOOL_TEST")
                                        setActiveTab(JarvisTab.CONSOLE)
                                    },
                                    onAddMemory = { key, content, category ->
                                        viewModel.addMemory(key, content, category)
                                    },
                                    onDeleteMemory = { viewModel.deleteMemory(it) },
                                    agents = agents,
                                    activeAgentId = settings.activeAgentId,
                                    skills = skills,
                                    plugins = plugins,
                                    externalProviders = externalProviders,
                                    activeExternalProviderLabel = activeExternalProviderLabel,
                                    lastPluginTestResult = lastPluginTestResult,
                                    onSelectActiveAgent = { viewModel.selectActiveAgent(it) },
                                    onSaveAgent = { id, name, role, prompt, routing, extId, model, temp, skillIds, pluginIds, isCoder ->
                                        viewModel.saveAgent(id, name, role, prompt, routing, extId, model, temp, skillIds, pluginIds, isCoder)
                                    },
                                    onDeleteAgent = { viewModel.deleteAgent(it) },
                                    onSaveSkill = { id, name, desc, trigger, instructions, category ->
                                        viewModel.saveSkill(id, name, desc, trigger, instructions, category)
                                    },
                                    onToggleSkill = { viewModel.toggleSkill(it) },
                                    onDeleteSkill = { viewModel.deleteSkill(it) },
                                    onSavePlugin = { id, name, desc, trigger, url, method, header, token, body ->
                                        viewModel.savePlugin(id, name, desc, trigger, url, method, header, token, body)
                                    },
                                    onTogglePlugin = { viewModel.togglePlugin(it) },
                                    onTestPlugin = { id, sample -> viewModel.testPlugin(id, sample) },
                                    onDeletePlugin = { viewModel.deletePlugin(it) },
                                    codingState = codingState,
                                    onSetCodingWorkspaceMode = { viewModel.setCodingWorkspaceMode(it) },
                                    onSetCodingEngineChoice = { viewModel.setCodingEngineChoice(it) },
                                    onSetCodingAutoApply = { viewModel.setCodingAutoApply(it) },
                                    onSelectCodingLocalProject = { viewModel.selectCodingLocalProject(it) },
                                    onOpenCodingLocalFile = { viewModel.openCodingLocalFile(it) },
                                    onCreateCodingLocalFile = { path, content -> viewModel.createCodingLocalFile(path, content) },
                                    onRefreshCodingGitHubFiles = { viewModel.refreshCodingGitHubFiles() },
                                    onRunCodingTask = { viewModel.runCodingTask(it) },
                                    onApplyCodingLocalPatches = { viewModel.applyCodingLocalPatches() },
                                    onUndoCodingLocalApply = { viewModel.undoCodingLocalApply() },
                                    onPublishCodingPatchesAsPr = { viewModel.publishCodingPatchesAsPr(it) },
                                    onClearCodingSession = { viewModel.clearCodingSession() },
                                    onOpenDrawer = openDrawer
                                )

                                JarvisTab.AUTOMATIONS -> AutomationsScreen(
                                    smartHomeDevices = smartHomeDevices,
                                    routines = smartHomeRoutines,
                                    aiAutomations = scheduledAiAutomations,
                                    aiRuntimeState = aiAutomationRuntimeState,
                                    webhooks = automationWebhooks,
                                    flows = automationFlows,
                                    flowRunLogs = automationFlowRunLogs,
                                    isExecutingFlow = isExecutingAutomationFlow,
                                    whatsAppConfig = whatsAppCloudConfig,
                                    whatsAppMessages = whatsAppInboxMessages,
                                    appApiConnectors = appApiConnectors,
                                    lanServerState = lanServerState,
                                    lastActionBanner = lastAutomationActionBanner,
                                    onDismissActionBanner = { viewModel.dismissAutomationActionBanner() },
                                    onSaveSmartHomeDevice = { id, name, room, platform, url, entity, onP, offP, pkg, authH, token ->
                                        viewModel.saveSmartHomeDevice(id, name, room, platform, url, entity, onP, offP, pkg, authH, token)
                                    },
                                    onControlSmartHomeDevice = { id, turnOn -> viewModel.controlSmartHomeDevice(id, turnOn) },
                                    onDeleteSmartHomeDevice = { viewModel.deleteSmartHomeDevice(it) },
                                    onSaveRoutine = { viewModel.saveSmartHomeRoutine(it) },
                                    onRunRoutine = { viewModel.runSmartHomeRoutine(it) },
                                    onDeleteRoutine = { viewModel.deleteSmartHomeRoutine(it) },
                                    onSaveAiAutomation = { viewModel.saveScheduledAiAutomation(it) },
                                    onStartAiAutomation = { viewModel.startScheduledAiAutomation(it) },
                                    onStopAiAutomation = { viewModel.stopScheduledAiAutomation(it) },
                                    onStopAllAiAutomations = { viewModel.stopAllScheduledAiAutomations() },
                                    onRunAiAutomationOnce = { viewModel.runScheduledAiAutomationOnce(it) },
                                    onDeleteAiAutomation = { viewModel.deleteScheduledAiAutomation(it) },
                                    onSaveWebhook = { id, name, url, method, headers, body, authH, token ->
                                        viewModel.saveAutomationWebhook(id, name, url, method, headers, body, authH, token)
                                    },
                                    onTriggerWebhook = { id, input -> viewModel.triggerAutomationWebhook(id, input) },
                                    onDeleteWebhook = { viewModel.deleteAutomationWebhook(it) },
                                    onSaveFlow = { viewModel.saveAutomationFlow(it) },
                                    onToggleFlowEnabled = { viewModel.toggleAutomationFlowEnabled(it) },
                                    onRunFlow = { id, input -> viewModel.runAutomationFlow(id, input) },
                                    onDeleteFlow = { viewModel.deleteAutomationFlow(it) },
                                    onSaveWhatsAppConfig = { phoneId, waba, verify, relay, token, enabled, autoTrigger ->
                                        viewModel.saveWhatsAppCloudConfig(phoneId, waba, verify, relay, token, enabled, autoTrigger)
                                    },
                                    onVerifyWhatsApp = { viewModel.verifyWhatsAppConnection() },
                                    onSendWhatsAppMessage = { to, body -> viewModel.sendWhatsAppMessage(to, body) },
                                    onSyncWhatsAppInbox = { viewModel.syncWhatsAppInbox() },
                                    onSummarizeWhatsAppInbox = { viewModel.summarizeWhatsAppInbox() },
                                    onClearWhatsAppMessages = { viewModel.clearWhatsAppMessages() },
                                    onSaveAppApiConnector = { id, name, provider, base, authH, prefix, testPath, key ->
                                        viewModel.saveAppApiConnector(id, name, provider, base, authH, prefix, testPath, key)
                                    },
                                    onProbeAppApiConnector = { viewModel.probeAppApiConnector(it) },
                                    onDeleteAppApiConnector = { viewModel.deleteAppApiConnector(it) },
                                    onOpenDrawer = openDrawer
                                )

                                JarvisTab.LOCAL_MODELS -> LocalModelsScreen(
                                    settings = settings,
                                    networkState = networkState,
                                    ollamaHealth = ollamaHealth,
                                    isProbingOllama = isProbingOllama,
                                    customModels = customLocalModels,
                                    downloadedFiles = downloadedLocalModelFiles,
                                    activeDownload = activeLocalModelDownload,
                                    pendingDefaultPrompt = pendingDefaultLocalModelPrompt,
                                    statusBanner = localModelStatusBanner,
                                    deviceRam = deviceRamSnapshot,
                                    freeStorageBytes = freeLocalStorageBytes,
                                    screenShareState = screenShareState,
                                    onDismissStatusBanner = { viewModel.dismissLocalModelStatusBanner() },
                                    onDismissDefaultPrompt = { viewModel.dismissPendingDefaultLocalModelPrompt() },
                                    onUpdateRoutingMode = { viewModel.updateRoutingMode(it) },
                                    onUpdateOllamaConfig = { url, model -> viewModel.updateOllamaConfig(url, model) },
                                    onUpdateTemperature = { viewModel.updateTemperature(it) },
                                    onProbeOllama = { viewModel.probeOllama(it) },
                                    onPullOllamaModel = { model, url -> viewModel.pullOllamaLocalModel(model, url) },
                                    onDownloadDirectModelFile = { model, url -> viewModel.downloadDirectLocalModelFile(model, url) },
                                    onCancelDownload = { viewModel.cancelActiveLocalModelDownload() },
                                    onDeleteModelAndFreeSpace = { model, ollamaUrl, installedName, installedSizeBytes, removeCustomSpec ->
                                        viewModel.deleteLocalModelAndFreeSpace(
                                            model = model,
                                            ollamaUrl = ollamaUrl,
                                            installedOllamaName = installedName,
                                            installedOllamaSizeBytes = installedSizeBytes,
                                            removeCustomSpec = removeCustomSpec
                                        )
                                    },
                                    onAddCustomModel = { name, tag, url, size, audio, vision, video, downloadNow ->
                                        viewModel.addCustomLocalModel(name, tag, url, size, audio, vision, video, downloadNow)
                                    },
                                    onDeleteCustomModel = { viewModel.deleteCustomLocalModel(it) },
                                    onSetModelAsDefault = { model, ollamaUrl, switchToOllama, exactTag ->
                                        viewModel.setLocalModelAsDefault(model, ollamaUrl, switchToOllama, exactTag)
                                    },
                                    lastModelTestResult = lastLocalModelTestResult,
                                    isTestingModel = isTestingLocalModel,
                                    onTestSelectedModel = { url, modelTag ->
                                        viewModel.testSelectedLocalModel(url, modelTag)
                                    },
                                    onAutoDetectOllama = { viewModel.autoDetectOllamaServer() },
                                    onImportGgufIntoOllama = { model, file, url ->
                                        viewModel.importDownloadedGgufIntoOllama(model, file, url)
                                    },
                                    onToggleAutoSpeak = { enabled ->
                                        viewModel.updateVoicePreferences(
                                            wakeWordEnabled = settings.wakeWordEnabled,
                                            wakeWord = settings.wakeWord,
                                            preferOfflineStt = settings.preferOfflineStt,
                                            autoSpeakResponses = enabled
                                        )
                                    },
                                    onOpenTtsSettings = {
                                        viewModel.refreshTtsVoices()
                                        showTtsSettingsScreen = true
                                    },
                                    onToggleScreenShare = {
                                        if (screenShareState.isSharing) {
                                            viewModel.stopScreenShare()
                                        } else {
                                            launchScreenShareFlow()
                                        }
                                    },
                                    onOpenDrawer = openDrawer
                                )

                                JarvisTab.TELEMETRY -> TelemetryScreen(
                                    voiceLogs = voiceCommandLogs,
                                    traces = traces,
                                    onDeleteVoiceLog = { viewModel.deleteVoiceCommandLog(it) },
                                    onClearVoiceLogs = { viewModel.clearVoiceCommandLogs() },
                                    onReplayVoiceCommand = { transcript ->
                                        viewModel.sendPrompt(transcript, sourceTag = "VOICE_STT")
                                        setActiveTab(JarvisTab.CONSOLE)
                                    },
                                    onSpeakLogResponse = { reply -> viewModel.speakText(reply) },
                                    onClearTraces = { viewModel.clearTraces() },
                                    onOpenDrawer = openDrawer
                                )

                                JarvisTab.PRIVACY -> PrivacySecurityScreen(
                                    inventory = privacyInventory,
                                    isBusy = isPrivacyBusy,
                                    statusBanner = privacyStatusBanner,
                                    onRefreshInventory = { viewModel.refreshPrivacyInventory() },
                                    onDismissStatusBanner = { viewModel.dismissPrivacyStatusBanner() },
                                    onExportDataToUri = { uri -> viewModel.exportUserDataToUri(uri) },
                                    onDeleteConversations = { viewModel.deletePrivacyConversationsAndHistory() },
                                    onDeleteMemories = { viewModel.deletePrivacyMemories() },
                                    onDeleteSecrets = { viewModel.deletePrivacySecretsAndKeys() },
                                    onDeleteAutomations = { viewModel.deletePrivacyAutomations() },
                                    onDeleteCloudBackup = { viewModel.deletePrivacyCloudBackup() },
                                    onDeleteAllData = { includeCloud -> viewModel.deleteAllPrivacyUserData(includeCloud) },
                                    onOpenDrawer = openDrawer,
                                    wakeWordEnabled = settings.audioRecordWakeWordEnabled,
                                    wakeWordMonitoring = wakeWordState.isMonitoring,
                                    onToggleWakeWord = { viewModel.toggleAudioRecordWakeWord() }
                                )

                                JarvisTab.ABOUT -> AboutAppScreen(
                                    currentVersionLabel = viewModel.currentVersionLabel,
                                    onOpenDrawer = openDrawer
                                )
                            }
                        }
                    }
                    }

                    if (showBatteryOptPromptDialog && !batteryOptimizationStatus.isIgnoringOptimizations) {
                        BatteryOptimizationPromptDialog(
                            onAllow = {
                                showBatteryOptPromptDialog = false
                                launchBatteryOptimizationExemptionFlow()
                            },
                            onDismiss = {
                                showBatteryOptPromptDialog = false
                            }
                        )
                    }

                    if (showEverydayToolsSheet) {
                        com.example.ui.screens.EverydayToolsSheet(
                            state = everydayToolsState,
                            initialTab = everydayToolsInitialTab,
                            onDismiss = { showEverydayToolsSheet = false },
                            onPickDocument = {
                                runCatching {
                                    documentPickerLauncher.launch(
                                        com.example.engine.DocumentParserHelper.SUPPORTED_OPEN_DOCUMENT_MIMES
                                    )
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        "Não foi possível abrir o seletor de documentos: ${err.message}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onClearDocument = { viewModel.clearAttachedDocument() },
                            onAnalyzeDocument = { mode, question ->
                                viewModel.analyzeAttachedDocument(mode, question)
                            },
                            onRunDeepResearch = { topic -> viewModel.runDeepResearch(topic) },
                            onCancelDeepResearch = { viewModel.cancelDeepResearch() },
                            onSearchPlaces = { query -> viewModel.searchPlacesGrounded(query) },
                            onOpenMapsPlace = { dest ->
                                val res = viewModel.openMapsDestination(dest)
                                Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                            },
                            onEvaluateDecision = { scenario, criteria, deep ->
                                viewModel.evaluateDecision(scenario, criteria, deep)
                            },
                            onRunSemanticSearch = { query, scopeIdx, custom ->
                                viewModel.runSemanticSearch(query, scopeIdx, custom)
                            },
                            onSendToChat = { title, body ->
                                viewModel.postEverydayToolResultToChat(title, body)
                            },
                            onSpeakText = { text -> viewModel.speakText(text) },
                            onOpenLiveTranslator = {
                                setActiveTab(JarvisTab.CONSOLE)
                                selectedConsoleMode = 1
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuidedTourBanner(
    step: GuidedTourStep,
    isLastStep: Boolean,
    onNext: () -> Unit,
    onStop: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("guided_tour_banner")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Auto-Guia Jarvis · ${step.title}",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onStop,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Fechar tour guiado",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = step.narration,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onNext,
                    modifier = Modifier.testTag("guided_tour_next_button")
                ) {
                    Text(if (isLastStep) "Concluir tour" else "Próximo passo")
                    if (!isLastStep) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.NavigateNext,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateAvailableBanner(
    tagName: String,
    hasFdroidUrl: Boolean,
    onOpenFdroid: () -> Unit,
    onOpenGitHub: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("update_available_banner")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.NewReleases,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Atualização disponível: $tagName",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_dismiss_update_banner),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasFdroidUrl) {
                    Button(
                        onClick = onOpenFdroid,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("banner_open_fdroid_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storefront,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Atualizar no F-Droid")
                    }
                }
                OutlinedButton(
                    onClick = onOpenGitHub,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("banner_open_github_button")
                ) {
                    Text("Ver no GitHub")
                }
            }
        }
    }
}
