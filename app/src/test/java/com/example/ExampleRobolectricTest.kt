package com.example

import android.content.Context
import android.os.Looper
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.cloud.CrashlyticsLogger
import com.example.cloud.FirebaseRuntimeConfig
import com.example.cloud.formatSignInError
import com.example.voice.AudioRecordWakeWordDetector
import com.example.voice.NativeSpeechController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("A.O.Jarvis", appName)
    }

    @Test
    fun `main activity launches cleanly without crash`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()

        shadowOf(Looper.getMainLooper()).idle()

        val activity = controller.get()
        assertFalse("MainActivity should remain open after startup", activity.isFinishing)
        assertEquals(Lifecycle.State.RESUMED, activity.lifecycle.currentState)

        controller.pause().stop().destroy()
    }

    @Test
    fun `wake word matcher extracts inline command accurately`() {
        val inline = AudioRecordWakeWordDetector.matchWakePhrase("Hey Jarvis ligar a lanterna", "hey jarvis")
        assertTrue(inline.matched)
        assertEquals("ligar a lanterna", inline.inlineCommand)

        val bare = AudioRecordWakeWordDetector.matchWakePhrase("Hey Jarvis", "hey jarvis")
        assertTrue(bare.matched)
        assertEquals("", bare.inlineCommand)
    }

    @Test
    fun `tts retains audio focus and delays recognizer reset until final chunk finishes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = NativeSpeechController(context)
        shadowOf(Looper.getMainLooper()).idle()

        var completedCount = 0
        val chunkIds = controller.beginTrackedSpeechForTest(chunkCount = 3) {
            completedCount += 1
        }
        assertEquals(3, chunkIds.size)
        assertTrue("Speaking flag must be active while chunks play", controller.isSpeaking.value)
        assertTrue("Audio focus must be held while TTS plays", controller.isTtsAudioFocusHeld.value)
        assertTrue("Recognizer flag should not reset prematurely", controller.isRecognizerActive.value)

        // Null or stale utterance IDs must NEVER prematurely release audio focus or fire completion
        controller.simulateUtteranceDoneForTest(null)
        controller.simulateUtteranceDoneForTest("stale_utterance_from_previous_turn")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, completedCount)
        assertTrue(controller.isSpeaking.value)
        assertTrue(controller.isTtsAudioFocusHeld.value)

        // Intermediate chunks 0 and 1 complete -> audio focus MUST remain held and recognizer NOT reset yet
        controller.simulateUtteranceDoneForTest(chunkIds[0])
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, completedCount)
        assertTrue("Audio focus must stay held after chunk 0", controller.isTtsAudioFocusHeld.value)
        assertTrue("Speaking must remain true after chunk 0", controller.isSpeaking.value)
        assertTrue("Recognizer state must not reset after chunk 0", controller.isRecognizerActive.value)

        controller.simulateUtteranceDoneForTest(chunkIds[1])
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, completedCount)
        assertTrue("Audio focus must stay held after chunk 1", controller.isTtsAudioFocusHeld.value)
        assertTrue("Speaking must remain true after chunk 1", controller.isSpeaking.value)

        // Final chunk 2 completes -> NOW audio focus must be released, recognizer reset, and callback invoked
        controller.simulateUtteranceDoneForTest(chunkIds[2])
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, completedCount)
        assertFalse("Speaking must become false after final chunk", controller.isSpeaking.value)
        assertFalse("Audio focus must be released after final chunk", controller.isTtsAudioFocusHeld.value)
        assertFalse("Recognizer state must be cleanly reset after final chunk", controller.isRecognizerActive.value)

        controller.destroy()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `firebase runtime config parses package-scoped oauth client_id and crashlytics is safe`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleJson = """
            {
              "project_info": {
                "project_number": "1234567890",
                "project_id": "demo-project-id",
                "storage_bucket": "demo-project-id.firebasestorage.app"
              },
              "client": [
                {
                  "client_info": {
                    "mobilesdk_app_id": "1:1234567890:android:legacy000000",
                    "android_client_info": {
                      "package_name": "com.aistudio.openjarvis.vk"
                    }
                  },
                  "oauth_client": [
                    {
                      "client_id": "1234567890-legacyweb.apps.googleusercontent.com",
                      "client_type": 3
                    }
                  ],
                  "api_key": [
                    {
                      "current_key": "legacy-key"
                    }
                  ]
                },
                {
                  "client_info": {
                    "mobilesdk_app_id": "1:1234567890:android:abcdef123456",
                    "android_client_info": {
                      "package_name": "com.dazzlly.aojarvis"
                    }
                  },
                  "oauth_client": [
                    {
                      "client_id": "1234567890-androidclient.apps.googleusercontent.com",
                      "client_type": 1,
                      "android_info": {
                        "package_name": "com.dazzlly.aojarvis",
                        "certificate_hash": "4130769ff53434072d62a032c1250b087a803b2a"
                      }
                    },
                    {
                      "client_id": "1234567890-webclient.apps.googleusercontent.com",
                      "client_type": 3
                    }
                  ],
                  "api_key": [
                    {
                      "current_key": "test-api-key-placeholder"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val result = FirebaseRuntimeConfig.parseGoogleServicesJson(
            rawJson = sampleJson,
            packageName = "com.dazzlly.aojarvis"
        )
        assertTrue(result.isSuccess)
        val parsed = result.getOrThrow()
        assertEquals("demo-project-id", parsed.projectId)
        assertEquals("1:1234567890:android:abcdef123456", parsed.applicationId)
        assertEquals("1234567890-webclient.apps.googleusercontent.com", parsed.oauthWebClientId)
        assertEquals("1234567890-androidclient.apps.googleusercontent.com", parsed.oauthAndroidClientId)
        assertEquals("41:30:76:9F:F5:34:34:07:2D:62:A0:32:C1:25:0B:08:7A:80:3B:2A", parsed.registeredSha1)

        // CrashlyticsLogger must never throw even in unit test environments
        CrashlyticsLogger.logBreadcrumb("unit_test_breadcrumb")
        CrashlyticsLogger.recordNonFatal("UnitTest", IllegalStateException("expected test error"))

        val formatted = formatSignInError(context, NoCredentialException("28436: Cannot find a matching credential"))
        assertTrue(formatted.contains("OAuth") || formatted.contains("SHA-1"))
    }

    @Test
    fun `oauth client id loader prioritizes buildconfig web client and falls back cleanly to android client`() {
        val webId = "1234567890-webclientid12345.apps.googleusercontent.com"
        val androidId = "1234567890-androidclient123.apps.googleusercontent.com"

        val webResolved = com.example.cloud.OAuthClientIdLoader.resolveFromSources(
            importedWebClientId = null,
            buildConfigWebClientId = webId,
            importedAndroidClientId = null,
            buildConfigAndroidClientId = androidId
        )
        assertEquals(webId, webResolved?.clientId)
        assertEquals(com.example.cloud.OAuthClientIdSource.BUILD_CONFIG_WEB, webResolved?.source)
        assertTrue(webResolved?.isWebClient == true)

        val fallbackResolved = com.example.cloud.OAuthClientIdLoader.resolveFromSources(
            importedWebClientId = null,
            buildConfigWebClientId = "",
            importedAndroidClientId = null,
            buildConfigAndroidClientId = androidId
        )
        assertEquals(androidId, fallbackResolved?.clientId)
        assertEquals(com.example.cloud.OAuthClientIdSource.BUILD_CONFIG_ANDROID, fallbackResolved?.source)
        assertFalse(fallbackResolved?.isWebClient == true)
        assertTrue(!fallbackResolved?.warning.isNullOrBlank())

        assertFalse(com.example.cloud.OAuthClientIdLoader.isValidGoogleClientIdFormat("invalid-client-id"))
    }

    @Test
    fun `dynamic contrast theme switches text automatically between white and black`() {
        val darkBg = androidx.compose.ui.graphics.Color(0xFF02050B)
        val lightBg = androidx.compose.ui.graphics.Color(0xFFF3F7FB)

        assertEquals(androidx.compose.ui.graphics.Color.White, com.example.ui.theme.resolveContrastTextColor(darkBg))
        assertEquals(androidx.compose.ui.graphics.Color(0xFF0A0F18), com.example.ui.theme.resolveContrastTextColor(lightBg))

        // Deliberately broken black-on-black scheme must be auto-repaired by enforceContrastColorScheme
        val brokenScheme = androidx.compose.material3.darkColorScheme(
            background = darkBg,
            onBackground = androidx.compose.ui.graphics.Color.Black,
            surface = darkBg,
            onSurface = androidx.compose.ui.graphics.Color.Black
        )
        val fixed = com.example.ui.theme.enforceContrastColorScheme(brokenScheme)
        assertTrue(com.example.ui.theme.contrastRatio(fixed.onBackground, fixed.background) >= 7.0f)
        assertTrue(com.example.ui.theme.contrastRatio(fixed.onSurface, fixed.surface) >= 7.0f)
    }

    @Test
    fun `desktop bridge security manager enforces hmac pairing, replay protection, ssrf guard, and unilateral outbox`() {
        val manager = com.example.voice.DesktopBridgeSecurityManager()
        val pairingToken = "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6"
        val nowMs = 1_760_000_000_000L
        val nowSec = nowMs / 1000L

        val challenge = manager.issueChallenge("192.168.1.25", nowMs)
        val canonical = "${challenge.challengeId}:${challenge.nonce}:notebook-dev:$nowSec"
        val validSig = com.example.voice.DesktopBridgeSecurityManager.computeHmacSha256Hex(pairingToken, canonical)

        // SSRF guard must reject public / metadata / loopback URLs and accept RFC1918 LAN URLs
        assertTrue(com.example.voice.DesktopBridgeSecurityManager.isValidPrivateLanCallbackUrl("http://192.168.1.25:9090/hook"))
        assertTrue(com.example.voice.DesktopBridgeSecurityManager.isValidPrivateLanCallbackUrl("http://10.0.0.12:8080/cb"))
        assertFalse(com.example.voice.DesktopBridgeSecurityManager.isValidPrivateLanCallbackUrl("http://169.254.169.254/latest/meta-data"))
        assertFalse(com.example.voice.DesktopBridgeSecurityManager.isValidPrivateLanCallbackUrl("http://127.0.0.1:8080/hook"))
        assertFalse(com.example.voice.DesktopBridgeSecurityManager.isValidPrivateLanCallbackUrl("https://evil.example.com/hook"))

        val paired = manager.verifyChallengeAndCreateSession(
            pairingToken = pairingToken,
            challengeId = challenge.challengeId,
            deviceId = "notebook-dev",
            deviceName = "Notebook Lucas",
            timestampSec = nowSec,
            signatureHex = validSig,
            callbackUrl = "http://192.168.1.25:9090/hook",
            remoteIp = "192.168.1.25",
            nowMs = nowMs
        )
        assertTrue(paired is com.example.voice.PairingVerifyResult.Success)
        val session = (paired as com.example.voice.PairingVerifyResult.Success).session

        // Replaying the same challenge must be rejected
        val replay = manager.verifyChallengeAndCreateSession(
            pairingToken = pairingToken,
            challengeId = challenge.challengeId,
            deviceId = "notebook-dev",
            deviceName = "Notebook Lucas",
            timestampSec = nowSec,
            signatureHex = validSig,
            callbackUrl = null,
            remoteIp = "192.168.1.25",
            nowMs = nowMs
        )
        assertTrue(replay is com.example.voice.PairingVerifyResult.Rejected)

        // Session token authenticates requests
        val authCtx = manager.authenticate(
            headers = mapOf("authorization" to "Bearer ${session.sessionToken}"),
            pairingToken = pairingToken,
            remoteIp = "192.168.1.25",
            nowMs = nowMs
        )
        assertTrue(authCtx != null && authCtx.isSessionAuth)

        // Unilateral Phone -> Desktop command outbox & ack lifecycle
        val cmd = manager.enqueueCommandForDesktop(
            action = "open_url",
            payload = org.json.JSONObject().put("url", "https://example.com"),
            targetDeviceId = "notebook-dev"
        )
        assertEquals(1, manager.getPendingOutbox("notebook-dev").size)
        assertTrue(manager.acknowledgeCommand(cmd.id))
        assertEquals(0, manager.getPendingOutbox("notebook-dev").size)
    }

    @Test
    fun `firebase runtime config detects sha1 registered under wrong package and supports multiple sha1s`() {
        val multiClientJson = """
            {
              "project_info": {
                "project_number": "393614584988",
                "project_id": "gen-lang-client-0258481182"
              },
              "client": [
                {
                  "client_info": {
                    "mobilesdk_app_id": "1:393614584988:android:846477ff1c311770011159",
                    "android_client_info": { "package_name": "com.aistudio.openjarvis.vk" }
                  },
                  "oauth_client": [
                    {
                      "client_id": "393614584988-wrongpkgclient.apps.googleusercontent.com",
                      "client_type": 1,
                      "android_info": {
                        "package_name": "com.aistudio.openjarvis.vk",
                        "certificate_hash": "bf287d775666c0c28eb864098687e2b615744d80"
                      }
                    }
                  ],
                  "api_key": [{ "current_key": "dummy-api-key" }]
                },
                {
                  "client_info": {
                    "mobilesdk_app_id": "1:393614584988:android:5bd5c74eacf06168011159",
                    "android_client_info": { "package_name": "com.dazzlly.aojarvis" }
                  },
                  "oauth_client": [
                    {
                      "client_id": "393614584988-android1.apps.googleusercontent.com",
                      "client_type": 1,
                      "android_info": {
                        "package_name": "com.dazzlly.aojarvis",
                        "certificate_hash": "4130769ff53434072d62a032c1250b087a803b2a"
                      }
                    },
                    {
                      "client_id": "393614584988-android2.apps.googleusercontent.com",
                      "client_type": 1,
                      "android_info": {
                        "package_name": "com.dazzlly.aojarvis",
                        "certificate_hash": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
                      }
                    },
                    {
                      "client_id": "393614584988-webclient.apps.googleusercontent.com",
                      "client_type": 3
                    }
                  ],
                  "api_key": [{ "current_key": "dummy-api-key" }]
                }
              ]
            }
        """.trimIndent()

        val parsed = FirebaseRuntimeConfig.parseGoogleServicesJson(
            rawJson = multiClientJson,
            packageName = "com.dazzlly.aojarvis"
        ).getOrThrow()

        assertEquals(2, parsed.registeredSha1s.size)
        assertTrue(parsed.registeredSha1s.contains("41:30:76:9F:F5:34:34:07:2D:62:A0:32:C1:25:0B:08:7A:80:3B:2A"))
        assertTrue(parsed.registeredSha1s.contains("AA:AA:AA:AA:AA:AA:AA:AA:AA:AA:AA:AA:AA:AA:AA:AA:AA:AA:AA:AA"))

        val wrongPkg = FirebaseRuntimeConfig.findWrongPackageForSha1(
            apkSha1 = "BF:28:7D:77:56:66:C0:C2:8E:B8:64:09:86:87:E2:B6:15:74:4D:80",
            otherPackageSha1s = parsed.otherPackageSha1s
        )
        assertEquals("com.aistudio.openjarvis.vk", wrongPkg)

        // Deprecated Gemini models must auto-migrate to gemini-2.5-flash
        assertEquals("gemini-2.5-flash", com.example.data.normalizeSupportedGeminiModel("gemini-2.0-flash"))
        assertEquals("gemini-2.5-flash", com.example.data.normalizeSupportedGeminiModel("gemini-2.5-flash"))
        assertEquals("gemini-2.5-flash", com.example.data.normalizeSupportedGeminiModel("gemini-1.5-pro"))
        assertEquals("gemini-2.5-flash", com.example.data.normalizeSupportedGeminiModel(""))
        assertEquals("gemini-2.5-flash", com.example.data.normalizeSupportedGeminiModel("gemini-4-argon"))
    }

    @Test
    fun privacyActionPolicyContracts() {
        // Ponto 12: matriz perguntar/permitir/negar + sugestão negociável
        val context = ApplicationProvider.getApplicationContext<Context>()
        val policy = com.example.core.PrivacyActionPolicy
        val kind = com.example.core.ActionKind.SEND_MESSAGE
        assertEquals(com.example.core.ConfirmationMode.ASK, policy.modeFor(context, kind))
        var executed = false
        val pendingMsg = policy.gateSync(context, kind, "SMS teste") { executed = true; "ok" }
        assertFalse(executed)
        assertTrue(pendingMsg.contains("Confirmação pendente"))
        assertTrue(policy.pending.value != null)
        policy.cancelPending(context)
        policy.setMode(context, kind, com.example.core.ConfirmationMode.DENY)
        assertTrue(policy.gateSync(context, kind, "SMS teste") { executed = true; "ok" }
            .contains("Bloqueado"))
        assertFalse(executed)
        policy.setMode(context, kind, com.example.core.ConfirmationMode.ALLOW)
        assertEquals("ok", policy.gateSync(context, kind, "SMS teste") { executed = true; "ok" })
        assertTrue(executed)
        // Notificações: interruptor e lista de apps
        policy.setNotificationReadingEnabled(context, false)
        assertFalse(policy.notificationAllowed(context, "com.whatsapp"))
        policy.setNotificationReadingEnabled(context, true)
        policy.setAllowedNotificationApps(context, setOf("com.whatsapp"))
        assertTrue(policy.notificationAllowed(context, "com.whatsapp"))
        assertFalse(policy.notificationAllowed(context, "com.outro"))
        policy.denyAllNotificationApps(context)
        assertFalse(policy.notificationAllowed(context, "com.whatsapp"))
        policy.allowAllNotificationApps(context)
        assertTrue(policy.notificationAllowed(context, "com.outro"))
        policy.setNotificationAppAllowed(context, "com.outro", false, listOf("com.whatsapp", "com.outro"))
        assertTrue(policy.notificationAllowed(context, "com.whatsapp"))
        assertFalse(policy.notificationAllowed(context, "com.outro"))
        policy.allowAllNotificationApps(context)
        // Pausa do microfone
        policy.pauseMic(context, 60_000L)
        assertTrue(policy.isMicPaused(context))
        policy.resumeMic(context)
        assertFalse(policy.isMicPaused(context))
    }
}
