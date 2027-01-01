package com.example

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.core.FullPermissionsCatalog
import com.example.core.PermissionGroup
import com.example.localmodels.OnDeviceModelCatalog
import com.example.ui.screens.PermissionsCenterCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Testes instrumentados (DECIDIDO 6): o que só se prova no aparelho/emulador.
 * Rodam no CI em emulador e no aparelho do Lucas via Android Studio/adb.
 */
@RunWith(AndroidJUnit4::class)
class PermissionsAndOfflineInstrumentedTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun catalogoTemAsTresListasEIncluiPermissoesCentrais() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val snapshot = FullPermissionsCatalog.snapshot(context)
        assertTrue(snapshot.isNotEmpty())
        assertEquals(
            PermissionGroup.entries.toSet(),
            snapshot.map { it.group }.toSet()
        )
        val runtime = FullPermissionsCatalog.allRuntimePermissions().toList()
        assertTrue(Manifest.permission.RECORD_AUDIO in runtime)
        assertTrue(Manifest.permission.CAMERA in runtime)
        assertTrue(Manifest.permission.SEND_SMS in runtime)
        // Estado real, sem fingir concessão:
        snapshot.forEach { item ->
            if (item.runtimePermissions.isNotEmpty() && !item.privilegedOnly) {
                val anyGranted = item.runtimePermissions.any {
                    FullPermissionsCatalog.isGranted(context, it)
                }
                assertEquals(anyGranted, item.isGranted)
            }
        }
    }

    @Test
    fun centralDePermissoesApareceNaTela() {
        composeRule.setContent { PermissionsCenterCard() }
        composeRule.onNodeWithText("Central de Permissões", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun catalogoOfflineSoTemModeloTask() {
        val models = OnDeviceModelCatalog.MODELS
        assertTrue(models.isNotEmpty())
        models.forEach { model ->
            assertTrue(model.fileName.endsWith(".task"))
            assertTrue(model.downloadUrl.startsWith("https://"))
        }
    }
}
