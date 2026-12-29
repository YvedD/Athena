package be.npmiddenkust.athena.designsystem

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Exacte kleurtokens van de Athena Glassmorph-huisstijl (VT5 Frosted Glass – Dark),
 * 1-op-1 overgenomen uit `colors_vt5_glass.xml`, `colors.xml`, `themes.xml` en de glass-drawables.
 *
 * Gebruik nooit losse hex-codes in schermen; verwijs altijd naar [AthenaGlassTheme.colors].
 */
@Immutable
data class GlassColors(
    // Scrims / overlays
    val overlayBg: Color = Color(0x85080E14),
    val overlayBgStrong: Color = Color(0xC2080E14),
    val mainBackgroundOverlay: Color = Color(0x66080E14),

    // Backdrop & Material 3 donkere basisoppervlakken
    val backdropTop: Color = Color(0xFF0F2A3D),
    val backdropBottom: Color = Color(0xFF0A1A14),
    val surface: Color = Color(0xFF131A17),
    val surfaceContainer: Color = Color(0xFF18211D),

    // Kaarten, subkaarten, tegels & popups
    val cardBg: Color = Color(0xCC121A24),
    val subcardBg: Color = Color(0x990E141D),
    val dropdownBg: Color = Color(0xEB121A24),
    val tileBg: Color = Color(0xAA121A24),
    val tileSelectedBg: Color = Color(0xC4103B2A),
    val tileRecentBg: Color = Color(0xB3142636),
    val tilePendingBg: Color = Color(0xBD2B1609),

    // Randen, accenten & scheidingslijnen
    val cyanStroke: Color = Color(0xFF227CAF),
    val cyanBright: Color = Color(0xFF38BDF8),
    val divider: Color = Color(0x40227CAF),
    val topHighlightStart: Color = Color(0x8038BDF8),
    val topHighlightEnd: Color = Color(0x0038BDF8),
    val exampleStroke: Color = Color(0x5538BDF8),

    // Tekstkleuren
    val titleText: Color = Color(0xFFFFFFFF),
    val subtitleText: Color = Color(0xFFB0BEC5),
    val accentText: Color = Color(0xFF227CAF),
    val onPrimary: Color = Color(0xFF08202E),

    // Semantische statuskleuren
    val white: Color = Color(0xFFFFFFFF),
    val green: Color = Color(0xFF80D97A),
    val orange: Color = Color(0xFFFFA94D),
    val red: Color = Color(0xFFFF6B6B),
    val purple: Color = Color(0xFF9103A9),
    val statusOkBg: Color = Color(0x3380D97A),
    val statusErrorBg: Color = Color(0x33FF6B6B),

    // Knopvullingen & ripples
    val primaryButtonBg: Color = Color(0x7709334D),
    val primaryButtonRipple: Color = Color(0x4080D97A),
    val secondaryButtonBg: Color = Color(0x66121A24),
    val secondaryButtonRipple: Color = Color(0x40117CAF),
    val pauseButtonRipple: Color = Color(0x45FFA94D),
    val emergencyButtonBg: Color = Color(0xCC8E1616),
    val emergencyButtonRipple: Color = Color(0x55FF6B6B),

    // Filterchips (standaard)
    val chipActiveBg: Color = Color(0xAA0E3B54),
    val chipInactiveBg: Color = Color(0x88121A24),
    val chipInactiveStroke: Color = Color(0x66227CAF),

    // Roodlicht-nachtzichtmodus (NightVisionHelper)
    val nightVisionRedScrim: Color = Color(0x334D0000),
    val nightVisionRedAccent: Color = Color(0xFFD94B2B),
    val nightVisionRedChipBg: Color = Color(0xAA4A0E0E),
    val nightVisionRedChipStroke: Color = Color(0xFFD94B2B),
    val nightVisionRedChipText: Color = Color(0xFFF5C6B8),
) {
    companion object {
        val Default: GlassColors = GlassColors()
    }
}

/**
 * Standaard hoekradiussen volgens `GLASSMORPH-HUISSTIJL.md` en de XML-drawables.
 */
object GlassRadii {
    val Example: Dp = 8.dp
    val Input: Dp = 10.dp
    val Spinner: Dp = 10.dp
    val SubCard: Dp = 12.dp
    val Tile: Dp = 12.dp
    val Dropdown: Dp = 12.dp
    val Panel: Dp = 14.dp
    val Card: Dp = 16.dp
    val Button: Dp = 16.dp
    val DialogCompact: Dp = 18.dp
    val Dialog: Dp = 20.dp
    val Pill: Dp = 999.dp
}

/**
 * Standaard randdiktes volgens de XML-drawables en stijlen.
 */
object GlassBorders {
    val Divider: Dp = 1.dp
    val SubCard: Dp = 1.dp
    val Input: Dp = 1.dp
    val Badge: Dp = 1.dp
    val ChipInactive: Dp = 1.dp
    val TileDefault: Dp = 1.dp
    val Card: Dp = 1.2.dp
    val TileAccent: Dp = 1.2.dp
    val ButtonSecondary: Dp = 1.5.dp
    val ButtonOutlined: Dp = 1.5.dp
    val Dropdown: Dp = 1.5.dp
    val Dialog: Dp = 1.5.dp
    val ChipActive: Dp = 1.5.dp
    val TileSelected: Dp = 1.5.dp
    val ButtonPrimary: Dp = 2.dp
    val ButtonPause: Dp = 2.dp
    val ButtonEmergency: Dp = 2.dp
    val TopHighlight: Dp = 2.dp
}

/**
 * Standaard maten voor leesbaarheid in het veld en aanraakdoelen (altijd ≥ 44dp).
 */
object GlassDimensions {
    val MinTouchTarget: Dp = 44.dp
    val PreferredButtonHeight: Dp = 48.dp
    val DropdownItemMinHeight: Dp = 48.dp
    val DialogMaxWidth: Dp = 520.dp
    val TabletBreakpoint: Dp = 600.dp
    val ExpandedBreakpoint: Dp = 840.dp
    val TabletHorizontalPaddingMedium: Dp = 16.dp
    val TabletHorizontalPaddingExpanded: Dp = 28.dp
    val TabletHeroCardMaxWidth: Dp = 560.dp
    val TabletFormMaxWidth: Dp = 1040.dp
    val TabletFieldPanelMaxWidth: Dp = 420.dp
    val TabletMapPanelMaxWidth: Dp = 440.dp
    val BackdropBlurPhone: Dp = 20.dp
    val BackdropBlurTablet: Dp = 24.dp
    const val BackdropImageAlpha: Float = 0.70f
    const val BackdropDimAlphaPhone: Float = 0.22f
    const val BackdropDimAlphaTablet: Float = 0.24f
}

/**
 * Typografie van de Athena Glassmorph-huisstijl.
 *
 * Harde regel: geen enkele tekststijl is kleiner dan 11sp.
 */
object GlassTypography {
    val SectionHeader: TextStyle = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.96.sp,
    )

    val Badge: TextStyle = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.3.sp,
    )

    val MaterialTypography: Typography = Typography(
        displaySmall = TextStyle(
            fontSize = 28.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.Bold,
        ),
        headlineMedium = TextStyle(
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
        ),
        headlineSmall = TextStyle(
            fontSize = 20.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight.Bold,
        ),
        titleLarge = TextStyle(
            fontSize = 18.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
        ),
        titleMedium = TextStyle(
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        titleSmall = TextStyle(
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
        ),
        bodyLarge = TextStyle(
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Normal,
        ),
        bodyMedium = TextStyle(
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Normal,
        ),
        bodySmall = TextStyle(
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Normal,
        ),
        labelLarge = TextStyle(
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        labelMedium = TextStyle(
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
        ),
        labelSmall = TextStyle(
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
        ),
    )
}
