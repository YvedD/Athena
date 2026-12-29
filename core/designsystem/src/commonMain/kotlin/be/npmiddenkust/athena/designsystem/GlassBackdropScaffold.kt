package be.npmiddenkust.athena.designsystem

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.resources.Res
import be.npmiddenkust.athena.designsystem.resources.ic_arrow_back
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Sterkte van de donkere scrim boven de achtergrondfoto:
 * - [LIGHT] (`overlayBg`, `#85080E14`) voor hero- en menuschermen
 * - [STRONG] (`overlayBgStrong`, `#C2080E14`) voor data-zware schermen, lijsten en veldschermen
 */
enum class GlassScrimStrength {
    LIGHT,
    STRONG,
}

/**
 * Zachte rode scrim die over de root-layout ligt wanneer [NightVisionMode.RED_LIGHT] actief is,
 * conform `NightVisionHelper.applyWindowNightDimming`. Blokkeert geen aanrakingen.
 */
@Composable
fun NightVisionRedScrim(
    modifier: Modifier = Modifier,
    visible: Boolean = AthenaGlassTheme.nightVisionMode == NightVisionMode.RED_LIGHT,
) {
    if (!visible) return
    val colors = AthenaGlassTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.nightVisionRedScrim),
    )
}

/**
 * Standaard Glassmorph schermheader zonder Android ActionBar:
 * subcard-achtergrond, terugknop (`GlassOutlinedButton`), vette titel, optionele subtitel,
 * badge, extra actieknoppen en onderaan een 1dp [GlassDivider].
 */
@Composable
fun GlassScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBackClick: (() -> Unit)? = null,
    backLabel: String = "Terug",
    showBackIcon: Boolean = true,
    badgeText: String? = null,
    badgeStyle: GlassBadgeStyle = GlassBadgeStyle.IMPROVED,
    badgeContent: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.subcardBg)
                .padding(horizontal = if (isTablet) 20.dp else 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBackClick != null) {
                GlassOutlinedButton(
                    text = backLabel,
                    onClick = onBackClick,
                    minHeight = GlassDimensions.MinTouchTarget,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    leadingIcon = if (showBackIcon) {
                        {
                            Icon(
                                painter = painterResource(Res.drawable.ic_arrow_back),
                                contentDescription = backLabel,
                                tint = colors.cyanBright,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                )
                Spacer(modifier = Modifier.width(10.dp))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        color = colors.titleText,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (badgeContent != null) {
                        badgeContent()
                    } else if (!badgeText.isNullOrBlank()) {
                        GlassBadge(text = badgeText, style = badgeStyle)
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            actions()
        }
        GlassDivider()
    }
}

/**
 * 3-laags Glassmorph achtergrondstructuur conform `GLASSMORPH-HUISSTIJL.md` §4:
 * 1. Gradient-basis (`bg_vt5_backdrop`) + optionele achtergrondafbeelding (CENTER_CROP, blur + dim).
 * 2. Donkere scrim (`overlayBg` of `overlayBgStrong`).
 * 3. Voorgrondcontainer met optionele [GlassScreenHeader], hoofdinhoud en optionele onderbalk.
 * 4. Automatische [NightVisionRedScrim] wanneer [NightVisionMode.RED_LIGHT] actief is.
 */
@Composable
fun GlassBackdropScaffold(
    modifier: Modifier = Modifier,
    backdropResource: DrawableResource? = null,
    backdropPainter: Painter? = null,
    backdropBlurRadius: Dp = Dp.Unspecified,
    backdropImageAlpha: Float = GlassDimensions.BackdropImageAlpha,
    backdropDimAlpha: Float? = null,
    scrimStrength: GlassScrimStrength = GlassScrimStrength.STRONG,
    applySystemBarsPadding: Boolean = true,
    includeNightVisionScrim: Boolean = true,
    maxContentWidth: Dp = Dp.Unspecified,
    applyTabletHorizontalPadding: Boolean = true,
    header: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val windowSizeClass = AthenaGlassTheme.windowSizeClass
    val isTablet = windowSizeClass.isTabletLayout
    val resolvedPainter = backdropPainter ?: backdropResource?.let { painterResource(it) }
    val scrimColor = when (scrimStrength) {
        GlassScrimStrength.LIGHT -> colors.overlayBg
        GlassScrimStrength.STRONG -> colors.overlayBgStrong
    }
    val effectiveBlurRadius = when {
        isTablet && (backdropBlurRadius == Dp.Unspecified || backdropBlurRadius == GlassDimensions.BackdropBlurPhone) ->
            GlassDimensions.BackdropBlurTablet
        backdropBlurRadius == Dp.Unspecified -> 0.dp
        else -> backdropBlurRadius
    }
    val effectiveDimAlpha = when {
        isTablet && (backdropDimAlpha == null || backdropDimAlpha == GlassDimensions.BackdropDimAlphaPhone) ->
            GlassDimensions.BackdropDimAlphaTablet
        backdropDimAlpha == null -> 0f
        else -> backdropDimAlpha
    }
    val effectiveHorizontalPadding = if (isTablet && applyTabletHorizontalPadding) {
        when (windowSizeClass) {
            AthenaWindowSizeClass.EXPANDED -> GlassDimensions.TabletHorizontalPaddingExpanded
            AthenaWindowSizeClass.MEDIUM -> GlassDimensions.TabletHorizontalPaddingMedium
            AthenaWindowSizeClass.COMPACT -> 0.dp
        }
    } else {
        0.dp
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(colors.backdropTop, colors.backdropBottom),
                ),
            ),
    ) {
        // Laag 1: Achtergrondafbeelding met optionele hardware-blur en dim-laag
        if (resolvedPainter != null) {
            val imageModifier = if (effectiveBlurRadius > 0.dp) {
                Modifier
                    .fillMaxSize()
                    .alpha(backdropImageAlpha)
                    .blur(effectiveBlurRadius)
            } else {
                Modifier
                    .fillMaxSize()
                    .alpha(backdropImageAlpha)
            }
            Image(
                painter = resolvedPainter,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = imageModifier,
            )
            if (effectiveDimAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = effectiveDimAlpha.coerceIn(0f, 1f))),
                )
            }
        }

        // Laag 2: Glass scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor),
        )

        // Laag 3: Voorgrond (header + content + optionele bottomBar)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (applySystemBarsPadding) Modifier.systemBarsPadding() else Modifier),
        ) {
            header?.invoke()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .then(
                            if (effectiveHorizontalPadding > 0.dp) {
                                Modifier.padding(horizontal = effectiveHorizontalPadding)
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (isTablet && maxContentWidth != Dp.Unspecified) {
                                Modifier.widthIn(max = maxContentWidth)
                            } else {
                                Modifier
                            },
                        )
                        .fillMaxWidth(),
                    content = content,
                )
            }
            bottomBar?.invoke()
        }

        // Laag 4: Roodlicht-scrim (niet-klikkend)
        if (includeNightVisionScrim) {
            NightVisionRedScrim()
        }
    }
}

/**
 * Convenience-variant van [GlassBackdropScaffold] met ingebouwde [GlassScreenHeader].
 */
@Composable
fun GlassBackdropScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBackClick: (() -> Unit)? = null,
    backLabel: String = "Terug",
    badgeText: String? = null,
    badgeStyle: GlassBadgeStyle = GlassBadgeStyle.IMPROVED,
    headerActions: @Composable RowScope.() -> Unit = {},
    backdropResource: DrawableResource? = null,
    backdropPainter: Painter? = null,
    backdropBlurRadius: Dp = Dp.Unspecified,
    backdropImageAlpha: Float = GlassDimensions.BackdropImageAlpha,
    backdropDimAlpha: Float? = null,
    scrimStrength: GlassScrimStrength = GlassScrimStrength.STRONG,
    applySystemBarsPadding: Boolean = true,
    includeNightVisionScrim: Boolean = true,
    maxContentWidth: Dp = Dp.Unspecified,
    applyTabletHorizontalPadding: Boolean = true,
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassBackdropScaffold(
        modifier = modifier,
        backdropResource = backdropResource,
        backdropPainter = backdropPainter,
        backdropBlurRadius = backdropBlurRadius,
        backdropImageAlpha = backdropImageAlpha,
        backdropDimAlpha = backdropDimAlpha,
        scrimStrength = scrimStrength,
        applySystemBarsPadding = applySystemBarsPadding,
        includeNightVisionScrim = includeNightVisionScrim,
        maxContentWidth = maxContentWidth,
        applyTabletHorizontalPadding = applyTabletHorizontalPadding,
        header = {
            GlassScreenHeader(
                title = title,
                subtitle = subtitle,
                onBackClick = onBackClick,
                backLabel = backLabel,
                badgeText = badgeText,
                badgeStyle = badgeStyle,
                actions = headerActions,
            )
        },
        bottomBar = bottomBar,
        content = content,
    )
}
