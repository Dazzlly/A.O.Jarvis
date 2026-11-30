package com.example.cloud

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.crashlytics.crashlytics

private const val CRASHLYTICS_TAG = "CrashlyticsLogger"

/**
 * Wrapper seguro para Firebase Crashlytics.
 * Registra crashes, exceções não-fatais e breadcrumbs de diagnóstico em produção,
 * operando de forma silenciosa (no-op) caso o APK tenha sido compilado sem Firebase.
 */
object CrashlyticsLogger {

    @Volatile
    private var initialized = false

    private fun instanceOrNull(context: Context? = null): FirebaseCrashlytics? {
        if (context != null && !FirebaseRuntimeConfig.ensureFirebaseInitialized(context.applicationContext)) {
            return null
        }
        return runCatching { Firebase.crashlytics }.getOrNull()
    }

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        val crashlytics = instanceOrNull(appContext) ?: return
        runCatching {
            // Enable crash reporting automatically when Firebase is configured
            crashlytics.isCrashlyticsCollectionEnabled = true
            val diagnostics = FirebaseRuntimeConfig.inspectDiagnostics(appContext)
            crashlytics.setCustomKey("app_version_name", BuildConfig.VERSION_NAME)
            crashlytics.setCustomKey("app_version_code", BuildConfig.VERSION_CODE)
            crashlytics.setCustomKey("is_debug_build", BuildConfig.DEBUG)
            crashlytics.setCustomKey("firebase_project_id", diagnostics.projectId ?: "unconfigured")
            crashlytics.setCustomKey("oauth_web_client_ready", diagnostics.hasWebClientId)
            crashlytics.setCustomKey("app_check_mode", diagnostics.appCheckMode)
            diagnostics.sha1MatchesGoogleServices?.let { matches ->
                crashlytics.setCustomKey("apk_sha1_matches_google_services", matches)
            }
            initialized = true
            Log.i(CRASHLYTICS_TAG, "Firebase Crashlytics initialized for v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        }.onFailure { err ->
            Log.w(CRASHLYTICS_TAG, "Failed to initialize Crashlytics: ${err.message}")
        }
    }

    fun setUserIdentifier(uid: String?) {
        val crashlytics = instanceOrNull() ?: return
        runCatching {
            crashlytics.setUserId(uid.orEmpty())
            crashlytics.setCustomKey("auth_state", if (uid.isNullOrBlank()) "guest" else "authenticated")
        }
    }

    fun logBreadcrumb(message: String) {
        val crashlytics = instanceOrNull() ?: return
        runCatching {
            crashlytics.log(message.take(240))
        }
    }

    fun recordNonFatal(
        tag: String,
        throwable: Throwable,
        metadata: Map<String, String> = emptyMap()
    ) {
        val crashlytics = instanceOrNull() ?: return
        runCatching {
            crashlytics.setCustomKey("last_error_tag", tag.take(64))
            metadata.entries.take(8).forEach { (key, value) ->
                crashlytics.setCustomKey(key.take(64), value.take(160))
            }
            crashlytics.log("[$tag] ${throwable.javaClass.simpleName}: ${throwable.message.orEmpty().take(180)}")
            crashlytics.recordException(throwable)
        }
    }
}
