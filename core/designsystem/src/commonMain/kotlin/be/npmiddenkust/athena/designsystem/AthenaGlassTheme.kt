package be.npmiddenkust.athena.designsystem

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Weergavemodus voor kaart- en veldschermen, conform `NightVisionHelper.MapThemeMode`.
 */
enum class NightVisionMode {
    DAY,
    DARK,
    RED_LIGHT,
}

val LocalGlassColors = staticCompositionLocalOf { GlassColors.Default }
val LocalNightVisionMode = staticCompositionLocalOf { NightVisionMode.DARK }

object AthenaGlassTheme {
    val colors: GlassColors
        @Composable
        @ReadOnlyComposable
        get() = LocalGlassColors.current

    val nightVisionMode: NightVisionMode
        @Composable
        @ReadOnlyComposable
        get() = LocalNightVisionMode.current

    val windowSizeClass: AthenaWindowSizeClass
        @Composable
        @ReadOnlyComposable
        get() = LocalAthenaWindowSizeClass.current

    val isTabletLayout: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalAthenaWindowSizeClass.current.isTabletLayout
}

/**
 * Hoofdthema voor alle Compose Multiplatform schermen in Athena.
 *
 * Biedt Material 3 donkere kleurtokens (`Base.Theme.Athena`), [LocalGlassColors],
 * [LocalNightVisionMode] (dag / donker / roodlicht) en [LocalAthenaWindowSizeClass]
 * via [BoxWithConstraints] (100% multiplatform voor Android en iOS/iPad).
 */
@Composable
fun AthenaGlassTheme(
    nightVisionMode: NightVisionMode = NightVisionMode.DARK,
    colors: GlassColors = GlassColors.Default,
    content: @Composable () -> Unit,
) {
    val colorScheme = darkColorScheme(
        primary = colors.cyanBright,
        onPrimary = colors.onPrimary,
        primaryContainer = colors.tileRecentBg,
        onPrimaryContainer = colors.titleText,
        secondary = colors.cyanStroke,
        onSecondary = colors.white,
        secondaryContainer = colors.subcardBg,
        onSecondaryContainer = colors.titleText,
        tertiary = colors.green,
        onTertiary = colors.onPrimary,
        background = colors.backdropBottom,
        onBackground = colors.titleText,
        surface = colors.surface,
        onSurface = colors.titleText,
        surfaceVariant = colors.subcardBg,
        onSurfaceVariant = colors.subtitleText,
        surfaceContainer = colors.surfaceContainer,
        surfaceContainerLow = colors.backdropBottom,
        surfaceContainerHigh = colors.cardBg,
        surfaceContainerHighest = colors.dropdownBg,
        outline = colors.cyanStroke,
        outlineVariant = colors.divider,
        error = colors.red,
        onError = colors.white,
        errorContainer = colors.statusErrorBg,
        onErrorContainer = colors.red,
    )

    BoxWithConstraints {
        val windowSizeClass = AthenaWindowSizeClass.fromWidth(maxWidth)
        CompositionLocalProvider(
            LocalGlassColors provides colors,
            LocalNightVisionMode provides nightVisionMode,
            LocalAthenaWindowSizeClass provides windowSizeClass,
        ) {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = GlassTypography.MaterialTypography,
                content = content,
            )
        }
    }
}
