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
@Config(sdk = [36])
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
                      "package_name": "com.aistudio.openjarvis.vkmqrx"
                    }
                  },
                  "oauth_client": [
                    {
                      "client_id": "1234567890-androidclient.apps.googleusercontent.com",
                      "client_type": 1,
                      "android_info": {
                        "package_name": "com.aistudio.openjarvis.vkmqrx",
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
            packageName = "com.aistudio.openjarvis.vkmqrx"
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
}
