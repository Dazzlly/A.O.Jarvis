package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.AppThemeMode
import com.example.data.DEFAULT_CUSTOM_ACCENT_COLOR
import kotlin.math.max
import kotlin.math.min

val LocalAppThemeMode = staticCompositionLocalOf { AppThemeMode.TRON }

/**
 * Tokens dinâmicos de alto contraste calculados automaticamente a partir da superfície atual.
 * Garante alternância automática entre texto branco (fundos escuros) e preto (fundos claros).
 */
data class DynamicThemeColors(
    val isDarkSurface: Boolean,
    val backgroundSurface: Color,
    val cardSurface: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val cardPrimaryText: Color,
    val cardSecondaryText: Color
) {
    fun textColorFor(surfaceColor: Color): Color = resolveContrastTextColor(surfaceColor)
    fun secondaryTextColorFor(surfaceColor: Color): Color = resolveSecondaryContrastTextColor(surfaceColor)
}

val LocalDynamicThemeColors = staticCompositionLocalOf {
    DynamicThemeColors(
        isDarkSurface = true,
        backgroundSurface = TronAbyss,
        cardSurface = TronPanel,
        primaryText = Color.White,
        secondaryText = Color(0xFFC4D4E4),
        cardPrimaryText = Color.White,
        cardSecondaryText = Color(0xFFC4D4E4)
    )
}

/**
 * Calcula a razão de contraste WCAG 2.1 entre duas cores (1.0 a 21.0).
 */
fun contrastRatio(foreground: Color, background: Color): Float {
    val effectiveBg = if (background.alpha < 1f) background.compositeOver(Color.Black) else background
    val effectiveFg = if (foreground.alpha < 1f) foreground.compositeOver(effectiveBg) else foreground
    val l1 = effectiveFg.luminance()
    val l2 = effectiveBg.luminance()
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/**
 * Retorna automaticamente branco ou preto (alto contraste) com base na cor da superfície de fundo.
 */
fun resolveContrastTextColor(
    surfaceColor: Color,
    lightText: Color = Color.White,
    darkText: Color = Color(0xFF0A0F18)
): Color {
    val whiteContrast = contrastRatio(lightText, surfaceColor)
    val blackContrast = contrastRatio(darkText, surfaceColor)
    return if (whiteContrast >= blackContrast) lightText else darkText
}

/**
 * Retorna cor secundária legível (cinza claro em superfícies escuras, ardósia escuro em claras)
 * garantindo contraste mínimo WCAG AA (>= 4.5:1).
 */
fun resolveSecondaryContrastTextColor(surfaceColor: Color): Color {
    val isDark = resolveContrastTextColor(surfaceColor) == Color.White
    val candidate = if (isDark) Color(0xFFC4D4E4) else Color(0xFF334155)
    return if (contrastRatio(candidate, surfaceColor) >= 4.5f) {
        candidate
    } else {
        resolveContrastTextColor(surfaceColor)
    }
}

/**
 * Mantém a cor preferida apenas se ela atender ao contraste mínimo sobre `surfaceColor`;
 * caso contrário, alterna automaticamente para branco ou preto de maior contraste.
 */
fun ensureReadableOnColor(
    preferred: Color,
    surfaceColor: Color,
    minRatio: Float = 4.5f
): Color {
    return if (contrastRatio(preferred, surfaceColor) >= minRatio) {
        preferred
    } else {
        resolveContrastTextColor(surfaceColor)
    }
}

/**
 * Aplica verificação global de contraste sobre todo o Material 3 `ColorScheme`,
 * garantindo legibilidade automática em temas escuros, claros e cores personalizadas.
 */
fun enforceContrastColorScheme(base: ColorScheme): ColorScheme {
    val onBg = ensureReadableOnColor(base.onBackground, base.background, minRatio = 7.0f)
    val onSurf = ensureReadableOnColor(base.onSurface, base.surface, minRatio = 7.0f)
    val onSurfVar = ensureReadableOnColor(
        preferred = base.onSurfaceVariant,
        surfaceColor = base.surface,
        minRatio = 4.5f
    )
    return base.copy(
        onBackground = onBg,
        onSurface = onSurf,
        onSurfaceVariant = onSurfVar,
        onPrimary = ensureReadableOnColor(base.onPrimary, base.primary, minRatio = 4.5f),
        onPrimaryContainer = ensureReadableOnColor(base.onPrimaryContainer, base.primaryContainer, minRatio = 4.5f),
        onSecondary = ensureReadableOnColor(base.onSecondary, base.secondary, minRatio = 4.5f),
        onSecondaryContainer = ensureReadableOnColor(base.onSecondaryContainer, base.secondaryContainer, minRatio = 4.5f),
        onTertiary = ensureReadableOnColor(base.onTertiary, base.tertiary, minRatio = 4.5f),
        onTertiaryContainer = ensureReadableOnColor(base.onTertiaryContainer, base.tertiaryContainer, minRatio = 4.5f),
        onError = ensureReadableOnColor(base.onError, base.error, minRatio = 4.5f),
        onErrorContainer = ensureReadableOnColor(base.onErrorContainer, base.errorContainer, minRatio = 4.5f)
    )
}

/**
 * Provider auxiliar para blocos com cor de fundo própria (banners, badges, cards coloridos)
 * que ajusta `LocalContentColor` automaticamente para branco ou preto conforme o fundo.
 */
@Composable
fun ProvideSurfaceContrastContentColor(
    surfaceColor: Color,
    content: @Composable () -> Unit
) {
    val contentColor = remember(surfaceColor) { resolveContrastTextColor(surfaceColor) }
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        content()
    }
}

private val TronLegacyColorScheme = darkColorScheme(
    primary = TronNeonCyan,
    onPrimary = OnTronNeonCyan,
    primaryContainer = TronNeonCyanContainer,
    onPrimaryContainer = TronNeonCyanBright,
    secondary = TronCluOrange,
    onSecondary = OnTronCluOrange,
    secondaryContainer = TronCluOrangeContainer,
    onSecondaryContainer = TronCluOrangeBright,
    tertiary = TronGridMint,
    onTertiary = OnTronGridMint,
    tertiaryContainer = TronGridMintContainer,
    onTertiaryContainer = TronGridMintBright,
    error = TronRecognizerRed,
    onError = Color.White,
    errorContainer = TronRecognizerRedContainer,
    onErrorContainer = TronRecognizerRedBright,
    background = TronAbyss,
    onBackground = TronInkPrimary,
    surface = TronPanel,
    onSurface = TronInkPrimary,
    surfaceVariant = TronPanelHigh,
    onSurfaceVariant = TronInkSecondary,
    surfaceContainerLowest = TronAbyss,
    surfaceContainerLow = TronPanel,
    surfaceContainer = TronPanelHigh,
    surfaceContainerHigh = TronPanelHighest,
    outline = TronOutline,
    outlineVariant = TronOutlineSubtle
)

private val ObsidianProColorScheme = darkColorScheme(
    primary = ObsidianAmethyst,
    onPrimary = OnObsidianAmethyst,
    primaryContainer = ObsidianAmethystContainer,
    onPrimaryContainer = ObsidianAmethystBright,
    secondary = ObsidianGold,
    onSecondary = OnObsidianGold,
    secondaryContainer = ObsidianGoldContainer,
    onSecondaryContainer = ObsidianGoldBright,
    tertiary = ObsidianEmerald,
    onTertiary = OnObsidianEmerald,
    tertiaryContainer = ObsidianEmeraldContainer,
    onTertiaryContainer = ObsidianEmeraldBright,
    error = PulseCrimson,
    onError = Color.White,
    errorContainer = PulseCrimsonContainer,
    onErrorContainer = Color(0xFFFECDD3),
    background = ObsidianVoid,
    onBackground = InkLightPrimary,
    surface = ObsidianSurface,
    onSurface = InkLightPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = InkLightSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorderSubtle
)

private val DaylightColorScheme = lightColorScheme(
    primary = DaylightCyan,
    onPrimary = Color.White,
    primaryContainer = DaylightCyanContainer,
    onPrimaryContainer = Color(0xFF082F49),
    secondary = DaylightAmber,
    onSecondary = Color.White,
    secondaryContainer = DaylightAmberContainer,
    onSecondaryContainer = Color(0xFF451A03),
    tertiary = DaylightEmerald,
    onTertiary = Color.White,
    tertiaryContainer = DaylightEmeraldContainer,
    onTertiaryContainer = Color(0xFF022C22),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    background = DaylightCanvas,
    onBackground = InkDarkPrimary,
    surface = DaylightSurface,
    onSurface = InkDarkPrimary,
    surfaceVariant = DaylightSurfaceVariant,
    onSurfaceVariant = InkDarkSecondary,
    surfaceContainerLowest = DaylightSurface,
    surfaceContainerLow = DaylightCanvas,
    surfaceContainer = DaylightSurfaceVariant,
    surfaceContainerHigh = Color(0xFFD7E5F2),
    outline = DaylightBorder,
    outlineVariant = Color(0xFFDCE6F0)
)

/**
 * Tema Custom: base escura fixa de alto contraste, personalizando exclusivamente
 * a cor de destaque (primary, containers, bordas e brilho ambiente) a partir da cor escolhida.
 */
fun buildCustomColorScheme(accentArgb: Long): ColorScheme {
    val accent = Color(accentArgb.toInt())
    val baseVoid = Color(0xFF07090D)
    val baseSurface = Color(0xFF10131A)
    val baseSurfaceHigh = Color(0xFF171B24)
    val baseSurfaceHighest = Color(0xFF202532)
    val onAccent = if (accent.luminance() > 0.42f) Color(0xFF060A10) else Color.White
    val accentContainer = lerp(baseSurface, accent, 0.24f)
    val onAccentContainer = lerp(Color.White, accent, 0.30f)
    val secondaryAccent = lerp(accent, Color.White, 0.18f)
    val secondaryContainer = lerp(baseSurface, accent, 0.16f)
    val outline = lerp(Color(0xFF2C3240), accent, 0.45f)
    val outlineVariant = lerp(Color(0xFF1C202B), accent, 0.18f)

    return darkColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentContainer,
        onPrimaryContainer = onAccentContainer,
        secondary = secondaryAccent,
        onSecondary = onAccent,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onAccentContainer,
        tertiary = ObsidianEmerald,
        onTertiary = OnObsidianEmerald,
        tertiaryContainer = ObsidianEmeraldContainer,
        onTertiaryContainer = ObsidianEmeraldBright,
        error = PulseCrimson,
        onError = Color.White,
        errorContainer = PulseCrimsonContainer,
        onErrorContainer = Color(0xFFFECDD3),
        background = baseVoid,
        onBackground = InkLightPrimary,
        surface = baseSurface,
        onSurface = InkLightPrimary,
        surfaceVariant = baseSurfaceHigh,
        onSurfaceVariant = InkLightSecondary,
        surfaceContainerLowest = baseVoid,
        surfaceContainerLow = baseSurface,
        surfaceContainer = baseSurfaceHigh,
        surfaceContainerHigh = baseSurfaceHighest,
        outline = outline,
        outlineVariant = outlineVariant
    )
}

// Precision angular geometry for Tron Legacy
val TronShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

// Sculpted obsidian-glass geometry for Obsidian Pro, Daylight & Custom
val OpenJarvisShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun OpenJarvisTheme(
    themeMode: AppThemeMode = AppThemeMode.TRON,
    customAccentArgb: Long = DEFAULT_CUSTOM_ACCENT_COLOR,
    content: @Composable () -> Unit
) {
    val customColorScheme = remember(customAccentArgb) {
        buildCustomColorScheme(customAccentArgb)
    }
    val rawColorScheme = when (themeMode) {
        AppThemeMode.TRON -> TronLegacyColorScheme
        AppThemeMode.OBSIDIAN -> ObsidianProColorScheme
        AppThemeMode.DAYLIGHT -> DaylightColorScheme
        AppThemeMode.CUSTOM -> customColorScheme
    }
    val colorScheme = remember(rawColorScheme) {
        enforceContrastColorScheme(rawColorScheme)
    }
    val dynamicThemeColors = remember(colorScheme) {
        val primaryOnBg = resolveContrastTextColor(colorScheme.background)
        DynamicThemeColors(
            isDarkSurface = primaryOnBg == Color.White,
            backgroundSurface = colorScheme.background,
            cardSurface = colorScheme.surface,
            primaryText = colorScheme.onBackground,
            secondaryText = resolveSecondaryContrastTextColor(colorScheme.background),
            cardPrimaryText = colorScheme.onSurface,
            cardSecondaryText = resolveSecondaryContrastTextColor(colorScheme.surface)
        )
    }
    val shapes = when (themeMode) {
        AppThemeMode.TRON -> TronShapes
        AppThemeMode.OBSIDIAN, AppThemeMode.DAYLIGHT, AppThemeMode.CUSTOM -> OpenJarvisShapes
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            val useLightSystemBars = !dynamicThemeColors.isDarkSurface
            insetsController.isAppearanceLightStatusBars = useLightSystemBars
            insetsController.isAppearanceLightNavigationBars = useLightSystemBars
        }
    }

    CompositionLocalProvider(
        LocalAppThemeMode provides themeMode,
        LocalDynamicThemeColors provides dynamicThemeColors,
        LocalContentColor provides colorScheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = OpenJarvisTypography,
            shapes = shapes
        ) {
            CompositionLocalProvider(
                LocalDynamicThemeColors provides dynamicThemeColors,
                LocalContentColor provides MaterialTheme.colorScheme.onBackground
            ) {
                content()
            }
        }
    }
}

/**
 * Atmospheric backdrop layered behind the app Scaffold:
 * - TRON: Deep abyss with electric cyan radial horizon bloom and subtle precision Tron Grid lines.
 * - OBSIDIAN: Volcanic OLED canvas with understated amethyst-and-gold glass sheen.
 * - DAYLIGHT: Clean luminous daylight wash.
 * - CUSTOM: Clean dark canvas with ambient radial aura tinted exclusively by the user's chosen color.
 */
@Composable
fun JarvisThemeBackdrop(
    themeMode: AppThemeMode,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val baseBg = MaterialTheme.colorScheme.background
    val primaryGlow = MaterialTheme.colorScheme.primary
    val secondaryGlow = MaterialTheme.colorScheme.secondary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val maxDim = size.maxDimension.coerceAtLeast(1f)
            when (themeMode) {
                AppThemeMode.TRON -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryGlow.copy(alpha = 0.14f),
                                primaryGlow.copy(alpha = 0.04f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.06f),
                            radius = (maxDim * 0.72f).coerceAtLeast(1f)
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                secondaryGlow.copy(alpha = 0.06f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.92f, size.height * 0.88f),
                            radius = (maxDim * 0.45f).coerceAtLeast(1f)
                        )
                    )
                    val gridStep = 44.dp.toPx().coerceAtLeast(8f)
                    val lineColor = primaryGlow.copy(alpha = 0.055f)
                    val accentNodeColor = primaryGlow.copy(alpha = 0.12f)
                    var x = 0f
                    while (x <= size.width) {
                        drawLine(
                            color = lineColor,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1f
                        )
                        x += gridStep
                    }
                    var y = 0f
                    while (y <= size.height) {
                        drawLine(
                            color = lineColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f
                        )
                        y += gridStep
                    }
                    var gx = gridStep
                    while (gx < size.width) {
                        var gy = gridStep
                        while (gy < size.height * 0.45f) {
                            drawCircle(
                                color = accentNodeColor,
                                radius = 1.6f,
                                center = Offset(gx, gy)
                            )
                            gy += gridStep * 2
                        }
                        gx += gridStep * 2
                    }
                }

                AppThemeMode.OBSIDIAN -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryGlow.copy(alpha = 0.11f),
                                primaryGlow.copy(alpha = 0.03f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.85f, size.height * 0.08f),
                            radius = (maxDim * 0.65f).coerceAtLeast(1f)
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                secondaryGlow.copy(alpha = 0.06f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.12f, size.height * 0.86f),
                            radius = (maxDim * 0.52f).coerceAtLeast(1f)
                        )
                    )
                }

                AppThemeMode.CUSTOM -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryGlow.copy(alpha = 0.13f),
                                primaryGlow.copy(alpha = 0.035f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.07f),
                            radius = (maxDim * 0.70f).coerceAtLeast(1f)
                        )
                    )
                }

                AppThemeMode.DAYLIGHT -> {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                primaryGlow.copy(alpha = 0.05f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = (size.height * 0.35f).coerceAtLeast(1f)
                        )
                    )
                }
            }
        }
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}
