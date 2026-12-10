package com.example.widget

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R
import com.example.data.AppThemeMode
import com.example.data.DEFAULT_CUSTOM_ACCENT_COLOR
import com.example.overlay.HudQuickAction

const val WIDGET_MIN_ACTIONS = 2
const val WIDGET_MAX_ACTIONS = 6
const val WIDGET_MIN_BG_OPACITY = 0.05f
const val WIDGET_MAX_BG_OPACITY = 1.0f
const val DEFAULT_WIDGET_BG_OPACITY = 0.88f
const val WIDGET_MIN_BTN_OPACITY = 0.0f
const val WIDGET_MAX_BTN_OPACITY = 1.0f
const val DEFAULT_WIDGET_BTN_OPACITY = 0.82f
const val WIDGET_MIN_CORNER_DP = 8
const val WIDGET_MAX_CORNER_DP = 28
const val DEFAULT_WIDGET_CORNER_DP = 20

/**
 * Unified catalog of customizable actions that can be pinned on any A.O.Jarvis home screen widget.
 * Hardware actions delegate directly to HudQuickAction + DeviceSettingsController for real execution.
 */
enum class WidgetQuickAction(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String,
    val icon: ImageVector,
    val drawableRes: Int,
    val linkedHudAction: HudQuickAction? = null
) {
    VOICE_CHAT(
        id = "VOICE_CHAT",
        label = "Chat de Voz",
        shortLabel = "Voz",
        description = "Abre o Console já ouvindo comando de voz nativo",
        icon = Icons.Rounded.Mic,
        drawableRes = R.drawable.ic_widget_mic
    ),
    LIVE_VOICE(
        id = "LIVE_VOICE",
        label = "Gemini Live",
        shortLabel = "Live",
        description = "Inicia conversa de voz em tempo real no Gemini Live",
        icon = Icons.Rounded.GraphicEq,
        drawableRes = R.drawable.ic_widget_live_wave
    ),
    OPEN_HUD(
        id = "OPEN_HUD",
        label = "Abrir HUD",
        shortLabel = "HUD",
        description = "Abre e expande o painel flutuante HUD sobre qualquer app",
        icon = Icons.Rounded.RadioButtonChecked,
        drawableRes = R.drawable.ic_widget_hud_disc
    ),
    TOGGLE_HUD(
        id = "TOGGLE_HUD",
        label = "Ligar/Desligar HUD",
        shortLabel = "HUD ±",
        description = "Ativa ou desativa o serviço do botão flutuante HUD",
        icon = Icons.Rounded.PowerSettingsNew,
        drawableRes = R.drawable.ic_widget_power
    ),
    EVERYDAY_TOOLS(
        id = "EVERYDAY_TOOLS",
        label = "Ferramentas IA",
        shortLabel = "IA+",
        description = "Abre Documentos, Pesquisa Profunda, Mapas, Decidir e Busca Semântica",
        icon = Icons.Rounded.AutoAwesome,
        drawableRes = R.drawable.ic_widget_sparkle
    ),
    SCREEN_SHARE(
        id = "SCREEN_SHARE",
        label = "Ver Tela",
        shortLabel = "Tela",
        description = "Compartilha a tela atual para análise em tempo real com o Jarvis",
        icon = Icons.Rounded.Cast,
        drawableRes = R.drawable.ic_widget_screen
    ),
    OPEN_APP(
        id = "OPEN_APP",
        label = "Abrir Jarvis",
        shortLabel = "Jarvis",
        description = "Abre a tela principal do A.O.Jarvis",
        icon = Icons.Rounded.AutoAwesome,
        drawableRes = R.drawable.ic_widget_hud_disc,
        linkedHudAction = HudQuickAction.OPEN_JARVIS
    ),
    TORCH(
        id = "TORCH",
        label = "Lanterna",
        shortLabel = "Lanterna",
        description = "Liga ou desliga o flash da câmera direto da tela inicial",
        icon = Icons.Rounded.FlashlightOn,
        drawableRes = R.drawable.ic_widget_torch,
        linkedHudAction = HudQuickAction.TORCH
    ),
    WIFI(
        id = "WIFI",
        label = "Wi-Fi",
        shortLabel = "Wi-Fi",
        description = "Alterna Wi-Fi ou abre o painel rápido de conectividade",
        icon = Icons.Rounded.Wifi,
        drawableRes = R.drawable.ic_widget_wifi,
        linkedHudAction = HudQuickAction.WIFI
    ),
    BLUETOOTH(
        id = "BLUETOOTH",
        label = "Bluetooth",
        shortLabel = "BT",
        description = "Alterna Bluetooth ou abre o controle rápido",
        icon = Icons.Rounded.Bluetooth,
        drawableRes = R.drawable.ic_widget_bluetooth,
        linkedHudAction = HudQuickAction.BLUETOOTH
    ),
    VOLUME_UP(
        id = "VOLUME_UP",
        label = "Volume +",
        shortLabel = "Vol +",
        description = "Aumenta o volume de mídia do aparelho",
        icon = Icons.Rounded.VolumeUp,
        drawableRes = R.drawable.ic_widget_volume,
        linkedHudAction = HudQuickAction.VOLUME_UP
    ),
    MUTE_TOGGLE(
        id = "MUTE_TOGGLE",
        label = "Silenciar",
        shortLabel = "Mudo",
        description = "Alterna entre Silencioso/Vibrar e Normal",
        icon = Icons.Rounded.VolumeOff,
        drawableRes = R.drawable.ic_widget_mute,
        linkedHudAction = HudQuickAction.MUTE_TOGGLE
    ),
    BRIGHTNESS_UP(
        id = "BRIGHTNESS_UP",
        label = "Brilho +",
        shortLabel = "Brilho +",
        description = "Aumenta o brilho da tela em 20%",
        icon = Icons.Rounded.BrightnessHigh,
        drawableRes = R.drawable.ic_widget_brightness,
        linkedHudAction = HudQuickAction.BRIGHTNESS_UP
    ),
    DND(
        id = "DND",
        label = "Não Perturbe",
        shortLabel = "Foco",
        description = "Ativa ou desativa o modo Não Perturbe",
        icon = Icons.Rounded.DoNotDisturbOn,
        drawableRes = R.drawable.ic_widget_dnd,
        linkedHudAction = HudQuickAction.DND
    ),
    HOME(
        id = "HOME",
        label = "Tela Inicial",
        shortLabel = "Início",
        description = "Atalho rápido de sistema para a tela inicial",
        icon = Icons.Rounded.Home,
        drawableRes = R.drawable.ic_widget_home,
        linkedHudAction = HudQuickAction.HOME
    ),
    SETTINGS(
        id = "SETTINGS",
        label = "Ajustes Android",
        shortLabel = "Ajustes",
        description = "Abre as configurações do sistema Android",
        icon = Icons.Rounded.Settings,
        drawableRes = R.drawable.ic_widget_settings,
        linkedHudAction = HudQuickAction.SETTINGS
    );

    companion object {
        val DEFAULT_ACTIONS: List<WidgetQuickAction> = listOf(
            VOICE_CHAT,
            LIVE_VOICE,
            OPEN_HUD,
            EVERYDAY_TOOLS,
            TORCH,
            WIFI
        )

        val DEFAULT_IDS: List<String> = DEFAULT_ACTIONS.map { it.id }

        fun fromId(rawId: String): WidgetQuickAction? =
            entries.firstOrNull { it.id.equals(rawId.trim(), ignoreCase = true) }
    }
}

/**
 * Full widget customization preferences persisted in SettingsDataStore and mirrored
 * live across all pinned home screen widgets following the active app theme.
 */
data class WidgetPreferences(
    val framelessMode: Boolean = false,
    val backgroundOpacity: Float = DEFAULT_WIDGET_BG_OPACITY,
    val buttonOpacity: Float = DEFAULT_WIDGET_BTN_OPACITY,
    val cornerRadiusDp: Int = DEFAULT_WIDGET_CORNER_DP,
    val showHeader: Boolean = true,
    val showLabels: Boolean = true,
    val showStatusInfo: Boolean = true,
    val showBorder: Boolean = true,
    val actionIds: List<String> = WidgetQuickAction.DEFAULT_IDS
) {
    val resolvedActions: List<WidgetQuickAction>
        get() = WidgetConfigHelper.normalizeActions(actionIds)
}

/**
 * Responsive layout tiers computed dynamically from the home screen launcher's allocated dp dimensions.
 */
enum class WidgetLayoutTier(
    val maxButtons: Int,
    val supportsHeader: Boolean,
    val supportsExtendedInfo: Boolean,
    val supportsTwoRows: Boolean
) {
    MICRO_1X1(maxButtons = 1, supportsHeader = false, supportsExtendedInfo = false, supportsTwoRows = false),
    COMPACT_2X1(maxButtons = 2, supportsHeader = false, supportsExtendedInfo = false, supportsTwoRows = false),
    COMPACT_3X1(maxButtons = 3, supportsHeader = false, supportsExtendedInfo = false, supportsTwoRows = false),
    WIDE_4X1(maxButtons = 4, supportsHeader = false, supportsExtendedInfo = false, supportsTwoRows = false),
    STANDARD_3X2(maxButtons = 3, supportsHeader = true, supportsExtendedInfo = false, supportsTwoRows = false),
    STANDARD_4X2(maxButtons = 4, supportsHeader = true, supportsExtendedInfo = true, supportsTwoRows = false),
    EXPANDED_GRID(maxButtons = 6, supportsHeader = true, supportsExtendedInfo = true, supportsTwoRows = true)
}

/**
 * Resolved ARGB palette derived directly from the active A.O.Jarvis app theme (TRON, OBSIDIAN, DAYLIGHT, CUSTOM).
 */
data class WidgetThemePalette(
    val isDark: Boolean,
    val cardBgRgb: Int,
    val cardBorderRgb: Int,
    val primaryTileBgRgb: Int,
    val secondaryTileBgRgb: Int,
    val tertiaryTileBgRgb: Int,
    val neutralTileBgRgb: Int,
    val accentRgb: Int,
    val secondaryAccentRgb: Int,
    val tertiaryAccentRgb: Int,
    val primaryTextRgb: Int,
    val secondaryTextRgb: Int,
    val badgeBgRgb: Int,
    val badgeTextRgb: Int
)

object WidgetConfigHelper {

    fun clampBgOpacity(raw: Float): Float = raw.coerceIn(WIDGET_MIN_BG_OPACITY, WIDGET_MAX_BG_OPACITY)
    fun clampBtnOpacity(raw: Float): Float = raw.coerceIn(WIDGET_MIN_BTN_OPACITY, WIDGET_MAX_BTN_OPACITY)
    fun clampCornerRadiusDp(raw: Int): Int = raw.coerceIn(WIDGET_MIN_CORNER_DP, WIDGET_MAX_CORNER_DP)

    fun transparencyPercentFromOpacity(opacity: Float): Int =
        ((1f - opacity.coerceIn(0f, 1f)) * 100f).toInt().coerceIn(0, 100)

    fun opacityFromTransparencyPercent(percent: Int, minOpacity: Float): Float =
        (1f - (percent.coerceIn(0, 100) / 100f)).coerceIn(minOpacity, 1f)

    fun normalizeActions(rawIds: List<String>): List<WidgetQuickAction> {
        val resolved = rawIds
            .mapNotNull { WidgetQuickAction.fromId(it) }
            .distinct()
            .take(WIDGET_MAX_ACTIONS)
            .toMutableList()

        if (resolved.size < WIDGET_MIN_ACTIONS) {
            for (fallback in WidgetQuickAction.DEFAULT_ACTIONS + WidgetQuickAction.entries) {
                if (resolved.size >= WIDGET_MIN_ACTIONS) break
                if (fallback !in resolved) resolved.add(fallback)
            }
        }
        return resolved.toList()
    }

    fun parseCsv(rawCsv: String?): List<WidgetQuickAction> {
        if (rawCsv.isNullOrBlank()) return WidgetQuickAction.DEFAULT_ACTIONS
        return normalizeActions(rawCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() })
    }

    fun toCsv(actions: List<WidgetQuickAction>): String =
        normalizeActions(actions.map { it.id }).joinToString(",") { it.id }

    fun moveAction(actions: List<WidgetQuickAction>, fromIndex: Int, delta: Int): List<WidgetQuickAction> {
        val current = normalizeActions(actions.map { it.id }).toMutableList()
        val toIndex = fromIndex + delta
        if (fromIndex !in current.indices || toIndex !in current.indices) return current
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        return current
    }

    fun addAction(actions: List<WidgetQuickAction>, action: WidgetQuickAction): List<WidgetQuickAction> {
        val current = normalizeActions(actions.map { it.id }).toMutableList()
        if (current.size >= WIDGET_MAX_ACTIONS || action in current) return current
        current.add(action)
        return current
    }

    fun removeAction(actions: List<WidgetQuickAction>, action: WidgetQuickAction): List<WidgetQuickAction> {
        val current = normalizeActions(actions.map { it.id }).toMutableList()
        if (current.size <= WIDGET_MIN_ACTIONS) return current
        current.remove(action)
        return current
    }

    fun replaceAction(
        actions: List<WidgetQuickAction>,
        index: Int,
        replacement: WidgetQuickAction
    ): List<WidgetQuickAction> {
        val current = normalizeActions(actions.map { it.id }).toMutableList()
        if (index !in current.indices) return current
        val existingIdx = current.indexOf(replacement)
        if (existingIdx >= 0 && existingIdx != index) {
            val prev = current[index]
            current[index] = replacement
            current[existingIdx] = prev
        } else {
            current[index] = replacement
        }
        return current
    }

    /**
     * Extracts compatible hardware favorites from widget actions to sync with HUD AssistiveTouch,
     * preserving existing HUD favorites for any remaining slots.
     */
    fun deriveSyncedHudActions(
        widgetActions: List<WidgetQuickAction>,
        currentHudActions: List<HudQuickAction>
    ): List<HudQuickAction> {
        val fromWidget = widgetActions.mapNotNull { it.linkedHudAction }
        val combined = (fromWidget + currentHudActions).distinct()
        return com.example.overlay.FloatingHudConfigHelper.normalizeQuickActions(combined.map { it.id })
    }

    /**
     * Resolves the adaptive layout tier from the widget's allocated width/height in dp.
     */
    fun resolveLayoutTier(widthDp: Int, heightDp: Int): WidgetLayoutTier {
        val w = widthDp.coerceAtLeast(48)
        val h = heightDp.coerceAtLeast(48)
        return when {
            w < 118 && h < 106 -> WidgetLayoutTier.MICRO_1X1
            h < 106 -> when {
                w < 190 -> WidgetLayoutTier.COMPACT_2X1
                w < 268 -> WidgetLayoutTier.COMPACT_3X1
                else -> WidgetLayoutTier.WIDE_4X1
            }
            h >= 186 && w >= 190 -> WidgetLayoutTier.EXPANDED_GRID
            w < 236 -> WidgetLayoutTier.STANDARD_3X2
            else -> WidgetLayoutTier.STANDARD_4X2
        }
    }

    /**
     * Computes exact widget colors synchronized with the active A.O.Jarvis app theme.
     */
    fun resolveThemePalette(
        themeMode: AppThemeMode,
        customAccentArgb: Long = DEFAULT_CUSTOM_ACCENT_COLOR
    ): WidgetThemePalette {
        val customRgb = (customAccentArgb and 0x00FFFFFFL).toInt()
        return when (themeMode) {
            AppThemeMode.TRON -> WidgetThemePalette(
                isDark = true,
                cardBgRgb = 0x060E1A,
                cardBorderRgb = 0x00F0FF,
                primaryTileBgRgb = 0x003340,
                secondaryTileBgRgb = 0x3B1A00,
                tertiaryTileBgRgb = 0x003824,
                neutralTileBgRgb = 0x0E1F36,
                accentRgb = 0x00F0FF,
                secondaryAccentRgb = 0xFF9F43,
                tertiaryAccentRgb = 0x00FFA3,
                primaryTextRgb = 0xECFCFF,
                secondaryTextRgb = 0x7BC4D8,
                badgeBgRgb = 0x003340,
                badgeTextRgb = 0x8BF9FF
            )

            AppThemeMode.OBSIDIAN -> WidgetThemePalette(
                isDark = true,
                cardBgRgb = 0x101116,
                cardBorderRgb = 0xA78BFA,
                primaryTileBgRgb = 0x261E47,
                secondaryTileBgRgb = 0x35260E,
                tertiaryTileBgRgb = 0x0C3124,
                neutralTileBgRgb = 0x1B1E2A,
                accentRgb = 0xA78BFA,
                secondaryAccentRgb = 0xF0B454,
                tertiaryAccentRgb = 0x34D399,
                primaryTextRgb = 0xF4F5F8,
                secondaryTextRgb = 0xA0A6B8,
                badgeBgRgb = 0x261E47,
                badgeTextRgb = 0xE5DCFF
            )

            AppThemeMode.DAYLIGHT -> WidgetThemePalette(
                isDark = false,
                cardBgRgb = 0xF5F9FD,
                cardBorderRgb = 0x0284C7,
                primaryTileBgRgb = 0xD6F1FE,
                secondaryTileBgRgb = 0xFEF3C7,
                tertiaryTileBgRgb = 0xD1FAE5,
                neutralTileBgRgb = 0xE4EDF6,
                accentRgb = 0x0284C7,
                secondaryAccentRgb = 0xB45309,
                tertiaryAccentRgb = 0x047857,
                primaryTextRgb = 0x0C1826,
                secondaryTextRgb = 0x475A70,
                badgeBgRgb = 0xD6F1FE,
                badgeTextRgb = 0x0369A1
            )

            AppThemeMode.CUSTOM -> {
                val r = (customRgb shr 16) and 0xFF
                val g = (customRgb shr 8) and 0xFF
                val b = customRgb and 0xFF
                val darkContainer = ((r * 0.24f).toInt() shl 16) or
                    ((g * 0.24f).toInt() shl 8) or
                    (b * 0.24f).toInt()
                val softerContainer = ((r * 0.16f + 16).toInt().coerceIn(0, 255) shl 16) or
                    ((g * 0.16f + 18).toInt().coerceIn(0, 255) shl 8) or
                    ((b * 0.16f + 24).toInt().coerceIn(0, 255))
                WidgetThemePalette(
                    isDark = true,
                    cardBgRgb = 0x0C1018,
                    cardBorderRgb = customRgb,
                    primaryTileBgRgb = darkContainer,
                    secondaryTileBgRgb = softerContainer,
                    tertiaryTileBgRgb = 0x0C2D24,
                    neutralTileBgRgb = 0x161D2A,
                    accentRgb = customRgb,
                    secondaryAccentRgb = 0xE2E8F0,
                    tertiaryAccentRgb = 0x34D399,
                    primaryTextRgb = 0xF4F7FB,
                    secondaryTextRgb = 0xA8B5C8,
                    badgeBgRgb = darkContainer,
                    badgeTextRgb = 0xF8FAFC
                )
            }
        }
    }

    fun applyAlpha(rgb: Int, opacity: Float): Int {
        val alpha = (opacity.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
        return (alpha shl 24) or (rgb and 0x00FFFFFF)
    }
}
