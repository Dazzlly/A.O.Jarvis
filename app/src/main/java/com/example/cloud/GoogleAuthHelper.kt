package com.example.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val AUTH_TAG = "Auth"
private const val SILENT_AUTH_TIMEOUT_MS = 6_000L

/**
 * Safely obtains FirebaseAuth without throwing IllegalStateException when
 * FirebaseApp is uninitialized (e.g., builds compiled without google-services.json).
 */
fun getFirebaseAuthOrNull(context: Context): FirebaseAuth? {
    return try {
        val appContext = context.applicationContext
        if (FirebaseRuntimeConfig.ensureFirebaseInitialized(appContext)) {
            Firebase.auth
        } else {
            null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        Log.w(AUTH_TAG, "FirebaseAuth unavailable: ${t.javaClass.simpleName}: ${t.message}")
        null
    }
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun resolveOAuthWebClientId(context: Context): String? {
    return FirebaseRuntimeConfig.resolveOAuthWebClientId(context)
}

/**
 * Silent auto sign-in using GetGoogleIdOption (one credential option per request)
 * with a strict timeout so the Sign-In UI button never gets stuck in a loading state.
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    val auth = getFirebaseAuthOrNull(context)
    if (auth == null || credentialManager == null) {
        onUnauthenticated()
        return
    }
    if (auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveOAuthWebClientId(context)
    if (clientId == null) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val activityContext = context.findActivity() ?: context
            val cred = withTimeout(SILENT_AUTH_TIMEOUT_MS) {
                credentialManager.getCredential(activityContext, request).credential
            }
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                withContext(Dispatchers.Main) { onAuthSuccess() }
            } else {
                withContext(Dispatchers.Main) { onUnauthenticated() }
            }
        } catch (e: TimeoutCancellationException) {
            Log.w(AUTH_TAG, "Silent auto sign-in timed out after ${SILENT_AUTH_TIMEOUT_MS}ms")
            withContext(Dispatchers.Main) { onUnauthenticated() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            withContext(Dispatchers.Main) { onUnauthenticated() }
        }
    }
}

/**
 * Interactive Google Sign-In using Jetpack Credential Manager.
 * Always sends ONE credential option per request:
 * 1) Primary: GetSignInWithGoogleOption (explicit Google account chooser button flow)
 * 2) Fallback on NoCredentialException: separate single-option GetGoogleIdOption(filterByAuthorizedAccounts = false)
 * Surfaces actionable error messages (including the running APK's SHA-1 on OAuth/Play Services mismatches)
 * instead of silently swallowing Play Services configuration errors.
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val auth = getFirebaseAuthOrNull(context)
    if (auth == null) {
        onAuthError(
            "Firebase não inicializado nesta compilação. Importe o arquivo google-services.json na aba Motores ou use o modo local."
        )
        return
    }
    if (credentialManager == null) {
        onAuthError("Google Credential Manager indisponível neste dispositivo. Verifique se o Google Play Services está atualizado.")
        return
    }
    val clientId = resolveOAuthWebClientId(context)
    if (clientId == null) {
        onAuthError(
            "client_id OAuth Web ausente para o pacote ${context.packageName}. Verifique se o google-services.json inclui um OAuth Web Client (client_type 3) e ative o provedor Google no Firebase Console."
        )
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError("Activity indisponível para abrir o seletor de conta Google.")
        return
    }

    val primaryRequest = GetCredentialRequest.Builder()
        .addCredentialOption(
            GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        )
        .build()

    scope.launch {
        try {
            val credential = try {
                credentialManager.getCredential(activity, primaryRequest).credential
            } catch (primaryErr: Throwable) {
                if (primaryErr is CancellationException) throw primaryErr
                if (shouldRetryWithGoogleIdOption(primaryErr)) {
                    Log.w(AUTH_TAG, "Primary Sign-In option returned ${primaryErr.javaClass.simpleName}; retrying with GetGoogleIdOption.")
                    val fallbackRequest = GetCredentialRequest.Builder()
                        .addCredentialOption(
                            GetGoogleIdOption.Builder()
                                .setFilterByAuthorizedAccounts(false)
                                .setServerClientId(clientId)
                                .setAutoSelectEnabled(false)
                                .build()
                        )
                        .build()
                    credentialManager.getCredential(activity, fallbackRequest).credential
                } else {
                    throw primaryErr
                }
            }

            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(googleIdToken, null)).await()
                withContext(Dispatchers.Main) { onAuthSuccess() }
            } else {
                withContext(Dispatchers.Main) {
                    onAuthError("Credencial inesperada recebida do Google (${credential.type}).")
                }
            }
        } catch (e: GetCredentialCancellationException) {
            if (isGenuineUserCancellation(e)) {
                Log.i(AUTH_TAG, "Google Sign-In cancelled by user.")
                withContext(Dispatchers.Main) { onAuthCancelled() }
            } else {
                Log.e(AUTH_TAG, "Google Sign-In aborted by Credential Manager/Play Services: ${e.message}", e)
                CrashlyticsLogger.recordNonFatal(
                    tag = "GoogleAuth.CredentialManager",
                    throwable = e,
                    metadata = mapOf("package" to context.packageName)
                )
                val formatted = formatSignInError(context, e)
                withContext(Dispatchers.Main) { onAuthError(formatted) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e(AUTH_TAG, "Google Sign-In failed: ${e.javaClass.simpleName}: ${e.message}", e)
            CrashlyticsLogger.recordNonFatal(
                tag = "GoogleAuth.SignIn",
                throwable = e,
                metadata = mapOf("package" to context.packageName)
            )
            val formatted = formatSignInError(context, e)
            withContext(Dispatchers.Main) { onAuthError(formatted) }
        }
    }
}

private fun shouldRetryWithGoogleIdOption(error: Throwable): Boolean {
    if (error is NoCredentialException || error is GetCredentialUnsupportedException) {
        return true
    }
    val msg = error.message.orEmpty().lowercase()
    return msg.contains("28436") || msg.contains("no credential") || msg.contains("cannot find a matching credential")
}

private fun isGenuineUserCancellation(error: GetCredentialCancellationException): Boolean {
    val msg = error.message.orEmpty().lowercase()
    // Play Services returns technical codes inside GetCredentialCancellationException when OAuth/SHA-1 fails
    val looksLikeTechnicalError = msg.contains("28436") ||
        msg.contains("28444") ||
        msg.contains("developer_error") ||
        msg.contains("developer console") ||
        msg.contains("reauth") ||
        msg.contains("16:") ||
        msg.contains("10:") ||
        msg.contains("no credential") ||
        msg.contains("sha") ||
        msg.contains("configuration")
    if (looksLikeTechnicalError) return false
    return msg.isBlank() ||
        msg.contains("cancel") ||
        msg.contains("dismiss") ||
        msg.contains("user")
}

internal fun formatSignInError(context: Context, error: Throwable): String {
    val rawMessage = error.message.orEmpty()
    val lower = rawMessage.lowercase()
    val sha1 = FirebaseRuntimeConfig.getAppSigningSha1(context)
    val shaHint = if (!sha1.isNullOrBlank()) {
        "\nSHA-1 deste APK: $sha1 (cadastre este SHA-1 no Firebase Console > Configurações do projeto > App Android ${context.packageName})."
    } else {
        ""
    }

    return when {
        error is FirebaseNetworkException || lower.contains("network") ->
            "Sem conexão com a internet para concluir o login com Google."

        error is FirebaseAuthException -> when (error.errorCode) {
            "ERROR_OPERATION_NOT_ALLOWED" ->
                "Login com Google desativado no Firebase Console. Ative Authentication > Sign-in method > Google."
            "ERROR_INVALID_CREDENTIAL" ->
                "Credencial Google rejeitada pelo Firebase (verifique o Web Client ID / SHA-1 no Firebase Console).$shaHint"
            else ->
                "Erro Firebase Auth (${error.errorCode}): ${error.localizedMessage ?: rawMessage}"
        }

        error is GetCredentialProviderConfigurationException ->
            "Google Play Services / Credential Provider indisponível neste aparelho. Atualize o Google Play Services."

        error is NoCredentialException || lower.contains("28436") || lower.contains("28444") ||
            lower.contains("developer") || lower.contains("10:") || lower.contains("16:") ->
            "Falha de configuração OAuth / SHA-1 ou nenhuma conta Google disponível no dispositivo ($rawMessage).$shaHint"

        error is GetCredentialException ->
            "Falha no Google Sign-In (${error.type}): ${error.localizedMessage ?: rawMessage}$shaHint"

        else ->
            "${error.localizedMessage ?: "Falha ao entrar com Google."}$shaHint"
    }
}

/**
 * Safely clears Credential Manager state and signs out from Firebase Auth inside NonCancellable.
 */
fun signOutWithCredentialClear(
    context: Context,
    credentialManager: CredentialManager?,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager?.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Throwable) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { getFirebaseAuthOrNull(context)?.signOut() }
                withContext(Dispatchers.Main) { onSignOutComplete() }
            }
        }
    }
}
