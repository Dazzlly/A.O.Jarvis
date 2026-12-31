package com.example

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.assistant.EXTRA_TRIGGERED_AS_ASSISTANT
import com.example.cloud.CrashlyticsLogger
import com.example.cloud.FirebaseRuntimeConfig
import com.example.cloud.JarvisCloudRepository
import com.example.cloud.getFirebaseAuthOrNull
import com.example.data.AppThemeMode
import com.example.data.JarvisSettings
import com.example.ui.JarvisTab
import com.example.ui.OpenJarvisApp
import com.example.ui.OpenJarvisViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.JarvisThemeBackdrop
import com.example.ui.theme.OpenJarvisTheme
import com.example.voice.JarvisRuntimeCoordinator
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val MAIN_TAG = "MainActivity"

class MainActivity : ComponentActivity() {

    private val _assistantLaunchSignal = MutableStateFlow(0)
    private val assistantLaunchSignal = _assistantLaunchSignal.asStateFlow()

    private val _liveVoiceLaunchSignal = MutableStateFlow(0)
    private val liveVoiceLaunchSignal = _liveVoiceLaunchSignal.asStateFlow()

    private val _widgetHudLaunchSignal = MutableStateFlow(0)
    private val widgetHudLaunchSignal = _widgetHudLaunchSignal.asStateFlow()

    private val _hudScreenShareSignal = MutableStateFlow(0)
    private val hudScreenShareSignal = _hudScreenShareSignal.asStateFlow()

    private val _widgetEverydayToolsSignal = MutableStateFlow(0)
    private val widgetEverydayToolsSignal = _widgetEverydayToolsSignal.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Firebase é OPCIONAL (toggle manual). Desligado = app 100% local,
        // sem inicializar App Check/Firebase/Crashlytics.
        if (com.example.cloud.FirebaseToggle.isEnabled(this)) {
            runCatching { configureAppCheck(this, intent) }
                .onFailure { Log.w(MAIN_TAG, "AppCheck init skipped: ${it.message}") }
            runCatching { FirebaseRuntimeConfig.ensureFirebaseInitialized(this, appCheckIntent = intent) }
            runCatching { CrashlyticsLogger.initialize(this) }
                .onFailure { Log.w(MAIN_TAG, "Crashlytics init skipped: ${it.message}") }
        } else {
            Log.i(MAIN_TAG, "Firebase desligado manualmente: modo local.")
        }

        // STEP 2: Check if launched via Android Default Digital Assistant gesture / ACTION_ASSIST
        handleAssistantLaunchIntent(intent)

        // STEP 3: Enable Edge-to-Edge display
        runCatching { enableEdgeToEdge() }

        // STEP 4: Render auth-gated (with optional local Skip Step & safe fallback) Compose UI
        setContent {
            val assistSignal by assistantLaunchSignal.collectAsState()
            val liveSignal by liveVoiceLaunchSignal.collectAsState()
            val widgetHudSignal by widgetHudLaunchSignal.collectAsState()
            val hudScreenSignal by hudScreenShareSignal.collectAsState()
            val everydayToolsSignal by widgetEverydayToolsSignal.collectAsState()
            AppAuthRoot(
                assistantLaunchSignal = assistSignal,
                liveVoiceLaunchSignal = liveSignal,
                widgetHudLaunchSignal = widgetHudSignal,
                hudScreenShareSignal = hudScreenSignal,
                widgetEverydayToolsSignal = everydayToolsSignal
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAssistantLaunchIntent(intent)
    }

    private fun handleAssistantLaunchIntent(launchIntent: Intent?) {
        val action = launchIntent?.action
        if (action == com.example.overlay.JarvisFloatingHudService.ACTION_REQUEST_SCREEN_SHARE_FROM_HUD ||
            launchIntent?.getBooleanExtra(
                com.example.overlay.JarvisFloatingHudService.EXTRA_REQUEST_SCREEN_SHARE_FROM_HUD,
                false
            ) == true
        ) {
            _hudScreenShareSignal.value = _hudScreenShareSignal.value + 1
            launchIntent?.removeExtra(
                com.example.overlay.JarvisFloatingHudService.EXTRA_REQUEST_SCREEN_SHARE_FROM_HUD
            )
            return
        }

        val widgetCommand = com.example.widget.JarvisWidgetContract.resolveLaunchCommand(
            action = action,
            extraCommand = launchIntent?.getStringExtra(com.example.widget.JarvisWidgetContract.EXTRA_WIDGET_COMMAND)
        )
        if (widgetCommand != null) {
            launchIntent?.removeExtra(com.example.widget.JarvisWidgetContract.EXTRA_WIDGET_COMMAND)
            when (widgetCommand) {
                com.example.widget.WidgetLaunchCommand.VOICE_CHAT -> {
                    _assistantLaunchSignal.value = _assistantLaunchSignal.value + 1
                }
                com.example.widget.WidgetLaunchCommand.LIVE_VOICE -> {
                    _liveVoiceLaunchSignal.value = _liveVoiceLaunchSignal.value + 1
                }
                com.example.widget.WidgetLaunchCommand.OPEN_HUD -> {
                    _widgetHudLaunchSignal.value = _widgetHudLaunchSignal.value + 1
                }
                com.example.widget.WidgetLaunchCommand.EVERYDAY_TOOLS -> {
                    _widgetEverydayToolsSignal.value = _widgetEverydayToolsSignal.value + 1
                }
                com.example.widget.WidgetLaunchCommand.SCREEN_SHARE -> {
                    _hudScreenShareSignal.value = _hudScreenShareSignal.value + 1
                }
            }
            return
        }

        val triggeredByAssistant = launchIntent?.getBooleanExtra(EXTRA_TRIGGERED_AS_ASSISTANT, false) == true ||
            action == Intent.ACTION_ASSIST ||
            action == Intent.ACTION_VOICE_COMMAND ||
            action == Intent.ACTION_SEARCH_LONG_PRESS

        if (triggeredByAssistant) {
            _assistantLaunchSignal.value = _assistantLaunchSignal.value + 1
            launchIntent?.removeExtra(EXTRA_TRIGGERED_AS_ASSISTANT)
        }
    }
}

@Composable
private fun AppAuthRoot(
    assistantLaunchSignal: Int,
    liveVoiceLaunchSignal: Int,
    widgetHudLaunchSignal: Int,
    hudScreenShareSignal: Int,
    widgetEverydayToolsSignal: Int
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firebaseConfigRevision by FirebaseRuntimeConfig.configRevision.collectAsStateWithLifecycle()
    val authStateRevision by FirebaseRuntimeConfig.authStateRevision.collectAsStateWithLifecycle()
    val auth = remember(context, firebaseConfigRevision, authStateRevision) {
        getFirebaseAuthOrNull(context)
    }

    var liveUser by remember(auth) { mutableStateOf<FirebaseUser?>(auth?.currentUser) }
    DisposableEffect(auth, authStateRevision) {
        if (auth == null) {
            liveUser = null
            onDispose {}
        } else {
            liveUser = auth.currentUser
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                liveUser = firebaseAuth.currentUser
            }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
    }

    var currentTab by rememberSaveable { mutableStateOf(JarvisTab.CONSOLE) }

    val settingsDataStore = remember(context) {
        JarvisRuntimeCoordinator.getInstance(context.applicationContext).settingsDataStore
    }
    val loadedSettings by settingsDataStore.settingsFlow
        .collectAsStateWithLifecycle(initialValue = null)
    val previewSettings = loadedSettings ?: JarvisSettings(themeMode = AppThemeMode.TRON)

    val user = liveUser
    LaunchedEffect(user?.uid) {
        CrashlyticsLogger.setUserIdentifier(user?.uid)
    }

    when {
        user != null -> {
            val uid = user.uid
            val vmKey = "auth_${uid}_rev_${firebaseConfigRevision}"
            // Key composition & ViewModel by UID + config revision so sign-out, account switches,
            // or google-services.json updates cleanly dispose and recreate Firestore listeners.
            key(vmKey) {
                val viewModel: OpenJarvisViewModel = viewModel(
                    key = vmKey,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            var firestoreError: String? = null
                            val cloudRepo = runCatching {
                                val databaseId = app.getString(R.string.firestore_database_id).trim()
                                val firebaseApp = FirebaseApp.getInstance()
                                val firestore = if (databaseId.isNotEmpty()) {
                                    FirebaseFirestore.getInstance(firebaseApp, databaseId)
                                } else {
                                    FirebaseFirestore.getInstance(firebaseApp)
                                }
                                val activeAuth = auth ?: getFirebaseAuthOrNull(app)
                                    ?: error("FirebaseAuth indisponível.")
                                JarvisCloudRepository(firestore, activeAuth)
                            }.onFailure { err ->
                                firestoreError = "Firestore indisponível: ${err.localizedMessage ?: err.javaClass.simpleName}"
                                Log.w(MAIN_TAG, "Firestore unavailable, keeping Google Auth active with local persistence: ${err.message}")
                                CrashlyticsLogger.recordNonFatal("MainActivity.Firestore", err)
                            }.getOrNull()
                            OpenJarvisViewModel(
                                application = app,
                                currentUserId = uid,
                                cloudRepository = cloudRepo,
                                firestoreInitError = firestoreError
                            )
                        }
                    }
                )
                OpenJarvisApp(
                    viewModel = viewModel,
                    assistantLaunchSignal = assistantLaunchSignal,
                    liveVoiceLaunchSignal = liveVoiceLaunchSignal,
                    widgetHudLaunchSignal = widgetHudLaunchSignal,
                    hudScreenShareSignal = hudScreenShareSignal,
                    widgetEverydayToolsSignal = widgetEverydayToolsSignal,
                    currentTab = currentTab,
                    onTabChange = { currentTab = it }
                )
            }
        }

        // If Firebase isn't initialized in this APK build (e.g. CI build without google-services.json),
        // seamlessly launch in local/offline mode instead of crashing on startup.
        auth == null -> {
            key("guest_local_mode_no_firebase") {
                val viewModel: OpenJarvisViewModel = viewModel(
                    key = "guest_local_mode_no_firebase",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            OpenJarvisViewModel(
                                application = app,
                                currentUserId = null,
                                cloudRepository = null
                            )
                        }
                    }
                )
                OpenJarvisApp(
                    viewModel = viewModel,
                    assistantLaunchSignal = assistantLaunchSignal,
                    liveVoiceLaunchSignal = liveVoiceLaunchSignal,
                    widgetHudLaunchSignal = widgetHudLaunchSignal,
                    hudScreenShareSignal = hudScreenShareSignal,
                    widgetEverydayToolsSignal = widgetEverydayToolsSignal,
                    currentTab = currentTab,
                    onTabChange = { currentTab = it }
                )
            }
        }

        loadedSettings == null -> {
            // Brief splash while DataStore resolves whether the user previously skipped sign-in
            OpenJarvisTheme(
                themeMode = previewSettings.themeMode,
                customAccentArgb = previewSettings.customAccentColor
            ) {
                JarvisThemeBackdrop(themeMode = previewSettings.themeMode) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
        }

        loadedSettings!!.skipAccountSignIn -> {
            // Local/Guest mode: zero Firestore listeners or cloud calls; local Room, voice & offline tools work normally
            key("guest_local_mode") {
                val viewModel: OpenJarvisViewModel = viewModel(
                    key = "guest_local_mode",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            OpenJarvisViewModel(
                                application = app,
                                currentUserId = null,
                                cloudRepository = null
                            )
                        }
                    }
                )
                OpenJarvisApp(
                    viewModel = viewModel,
                    assistantLaunchSignal = assistantLaunchSignal,
                    liveVoiceLaunchSignal = liveVoiceLaunchSignal,
                    widgetHudLaunchSignal = widgetHudLaunchSignal,
                    hudScreenShareSignal = hudScreenShareSignal,
                    widgetEverydayToolsSignal = widgetEverydayToolsSignal,
                    currentTab = currentTab,
                    onTabChange = { currentTab = it }
                )
            }
        }

        else -> {
            // Unauthenticated first-launch screen: Google Sign-In + Skip Step (Continue without account)
            OpenJarvisTheme(
                themeMode = previewSettings.themeMode,
                customAccentArgb = previewSettings.customAccentColor
            ) {
                JarvisThemeBackdrop(themeMode = previewSettings.themeMode) {
                    AuthScreen(
                        onAuthSuccess = {
                            scope.launch { settingsDataStore.updateSkipAccountSignIn(false) }
                        },
                        onSkipSignIn = {
                            scope.launch { settingsDataStore.updateSkipAccountSignIn(true) }
                        }
                    )
                }
            }
        }
    }
}
