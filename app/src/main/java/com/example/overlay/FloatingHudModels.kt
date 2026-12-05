package com.example.overlay

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.ui.graphics.vector.ImageVector

const val HUD_MIN_QUICK_ACTIONS = 4
const val HUD_MAX_QUICK_ACTIONS = 6
const val HUD_MIN_OPACITY = 0.35f
const val HUD_MAX_OPACITY = 1.0f
const val DEFAULT_HUD_OPACITY = 0.86f

// Botão disco flutuante: 40% translúcido (= 60% de transparência) por padrão, com tamanho ajustável
const val BUBBLE_MIN_OPACITY = 0.15f
const val BUBBLE_MAX_OPACITY = 1.0f
const val DEFAULT_BUBBLE_OPACITY = 0.40f
const val BUBBLE_MIN_SIZE_DP = 42
const val BUBBLE_MAX_SIZE_DP = 96
const val DEFAULT_BUBBLE_SIZE_DP = 60

/**
 * Ações reais estilo AssistiveTouch disponíveis para a fileira superior do HUD flutuante.
 */
enum class HudQuickAction(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String,
    val icon: ImageVector
) {
    HOME(
        id = "HOME",
        label = "Tela Inicial",
        shortLabel = "Início",
        description = "Retorna imediatamente para a tela inicial do celular",
        icon = Icons.Rounded.Home
    ),
    TORCH(
        id = "TORCH",
        label = "Lanterna",
        shortLabel = "Lanterna",
        description = "Liga ou desliga o flash da câmera",
        icon = Icons.Rounded.FlashlightOn
    ),
    WIFI(
        id = "WIFI",
        label = "Wi-Fi",
        shortLabel = "Wi-Fi",
        description = "Alterna Wi-Fi ou abre o painel rápido de Internet",
        icon = Icons.Rounded.Wifi
    ),
    BLUETOOTH(
        id = "BLUETOOTH",
        label = "Bluetooth",
        shortLabel = "BT",
        description = "Alterna Bluetooth ou abre o painel rápido",
        icon = Icons.Rounded.Bluetooth
    ),
    VOLUME_UP(
        id = "VOLUME_UP",
        label = "Volume +",
        shortLabel = "Vol +",
        description = "Aumenta o volume de mídia do aparelho",
        icon = Icons.Rounded.VolumeUp
    ),
    VOLUME_DOWN(
        id = "VOLUME_DOWN",
        label = "Volume -",
        shortLabel = "Vol -",
        description = "Diminui o volume de mídia do aparelho",
        icon = Icons.Rounded.VolumeDown
    ),
    MUTE_TOGGLE(
        id = "MUTE_TOGGLE",
        label = "Silenciar",
        shortLabel = "Mudo",
        description = "Alterna entre modo Vibrar/Silencioso e Normal",
        icon = Icons.Rounded.VolumeOff
    ),
    BRIGHTNESS_UP(
        id = "BRIGHTNESS_UP",
        label = "Brilho +",
        shortLabel = "Brilho +",
        description = "Aumenta o brilho da tela em 20%",
        icon = Icons.Rounded.BrightnessHigh
    ),
    BRIGHTNESS_DOWN(
        id = "BRIGHTNESS_DOWN",
        label = "Brilho -",
        shortLabel = "Brilho -",
        description = "Reduz o brilho da tela em 20%",
        icon = Icons.Rounded.BrightnessLow
    ),
    AUTO_ROTATE(
        id = "AUTO_ROTATE",
        label = "Rotação",
        shortLabel = "Rotação",
        description = "Trava ou destrava a rotação automática da tela",
        icon = Icons.Rounded.ScreenRotation
    ),
    DND(
        id = "DND",
        label = "Não Perturbe",
        shortLabel = "Foco",
        description = "Ativa ou desativa o modo Não Perturbe",
        icon = Icons.Rounded.DoNotDisturbOn
    ),
    POWER_SAVE(
        id = "POWER_SAVE",
        label = "Economia",
        shortLabel = "Bateria",
        description = "Aplica perfil rápido de economia de bateria",
        icon = Icons.Rounded.BatterySaver
    ),
    SETTINGS(
        id = "SETTINGS",
        label = "Ajustes",
        shortLabel = "Ajustes",
        description = "Abre as configurações do sistema Android",
        icon = Icons.Rounded.Settings
    ),
    OPEN_JARVIS(
        id = "OPEN_JARVIS",
        label = "Abrir Jarvis",
        shortLabel = "Jarvis",
        description = "Abre a tela completa do A.O.Jarvis",
        icon = Icons.Rounded.AutoAwesome
    );

    companion object {
        val DEFAULT_ACTIONS: List<HudQuickAction> = listOf(
            HOME,
            TORCH,
            WIFI,
            VOLUME_UP,
            BRIGHTNESS_UP
        )

        val DEFAULT_IDS: List<String> = DEFAULT_ACTIONS.map { it.id }

        fun fromId(rawId: String): HudQuickAction? =
            entries.firstOrNull { it.id.equals(rawId.trim(), ignoreCase = true) }
    }
}

data class FloatingHudRuntimeState(
    val isServiceRunning: Boolean = false,
    val isExpanded: Boolean = false,
    val isProcessingPrompt: Boolean = false,
    val lastReplyPreview: String = "",
    val lastActionFeedback: String? = null,
    val errorMessage: String? = null
)

/**
 * Normaliza, reordena, troca, adiciona e remove botões rápidos do HUD flutuante,
 * garantindo sempre entre 4 e 6 botões válidos e únicos.
 */
object FloatingHudConfigHelper {

    fun clampOpacity(raw: Float): Float = raw.coerceIn(HUD_MIN_OPACITY, HUD_MAX_OPACITY)

    fun transparencyPercent(opacity: Float): Int {
        val clamped = clampOpacity(opacity)
        return ((1f - clamped) * 100f).toInt().coerceIn(0, 65)
    }

    fun opacityFromTransparencyPercent(percent: Int): Float {
        val safePercent = percent.coerceIn(0, 65)
        return clampOpacity(1f - (safePercent / 100f))
    }

    fun clampBubbleOpacity(raw: Float): Float = raw.coerceIn(BUBBLE_MIN_OPACITY, BUBBLE_MAX_OPACITY)

    fun bubbleTransparencyPercent(opacity: Float): Int {
        val clamped = clampBubbleOpacity(opacity)
        return ((1f - clamped) * 100f).toInt().coerceIn(0, 85)
    }

    fun bubbleOpacityFromTransparencyPercent(percent: Int): Float {
        val safePercent = percent.coerceIn(0, 85)
        return clampBubbleOpacity(1f - (safePercent / 100f))
    }

    fun clampBubbleSizeDp(rawDp: Int): Int = rawDp.coerceIn(BUBBLE_MIN_SIZE_DP, BUBBLE_MAX_SIZE_DP)

    fun normalizeQuickActions(rawIds: List<String>): List<HudQuickAction> {
        val resolved = rawIds
            .mapNotNull { HudQuickAction.fromId(it) }
            .distinct()
            .take(HUD_MAX_QUICK_ACTIONS)
            .toMutableList()

        if (resolved.size < HUD_MIN_QUICK_ACTIONS) {
            for (fallback in HudQuickAction.DEFAULT_ACTIONS + HudQuickAction.entries) {
                if (resolved.size >= HUD_MIN_QUICK_ACTIONS) break
                if (fallback !in resolved) {
                    resolved.add(fallback)
                }
            }
        }
        return resolved.toList()
    }

    fun parseCsv(rawCsv: String?): List<HudQuickAction> {
        if (rawCsv.isNullOrBlank()) return HudQuickAction.DEFAULT_ACTIONS
        return normalizeQuickActions(rawCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() })
    }

    fun toCsv(actions: List<HudQuickAction>): String =
        normalizeQuickActions(actions.map { it.id }).joinToString(",") { it.id }

    fun moveAction(actions: List<HudQuickAction>, fromIndex: Int, delta: Int): List<HudQuickAction> {
        val current = normalizeQuickActions(actions.map { it.id }).toMutableList()
        val toIndex = fromIndex + delta
        if (fromIndex !in current.indices || toIndex !in current.indices) return current
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        return current
    }

    fun addAction(actions: List<HudQuickAction>, action: HudQuickAction): List<HudQuickAction> {
        val current = normalizeQuickActions(actions.map { it.id }).toMutableList()
        if (current.size >= HUD_MAX_QUICK_ACTIONS || action in current) return current
        current.add(action)
        return current
    }

    fun removeAction(actions: List<HudQuickAction>, action: HudQuickAction): List<HudQuickAction> {
        val current = normalizeQuickActions(actions.map { it.id }).toMutableList()
        if (current.size <= HUD_MIN_QUICK_ACTIONS) return current
        current.remove(action)
        return current
    }

    fun replaceAction(
        actions: List<HudQuickAction>,
        index: Int,
        replacement: HudQuickAction
    ): List<HudQuickAction> {
        val current = normalizeQuickActions(actions.map { it.id }).toMutableList()
        if (index !in current.indices) return current
        val existingIndex = current.indexOf(replacement)
        if (existingIndex >= 0 && existingIndex != index) {
            val previous = current[index]
            current[index] = replacement
            current[existingIndex] = previous
        } else {
            current[index] = replacement
        }
        return current
    }
}
