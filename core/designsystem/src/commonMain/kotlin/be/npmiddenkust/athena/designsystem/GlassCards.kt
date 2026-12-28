package be.npmiddenkust.athena.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Statusvarianten voor [GlassTile], conform `colors_vt5_glass.xml`:
 * - [DEFAULT] (`vt5_glass_tile_bg`, `#AA121A24`)
 * - [SELECTED] (`vt5_glass_tile_selected_bg`, `#C4103B2A` groen glas)
 * - [RECENT] (`vt5_glass_tile_recent_bg`, `#B3142636` cyaan glas)
 * - [PENDING] (`vt5_glass_tile_pending_bg`, `#BD2B1609` warm amber glas)
 */
enum class GlassTileState {
    DEFAULT,
    SELECTED,
    RECENT,
    PENDING,
}

/**
 * 2dp cyaan lichtlijn bovenaan kaarten en dialogen (`bg_vt5_glass_top_highlight.xml`).
 */
@Composable
fun GlassTopHighlight(
    modifier: Modifier = Modifier,
    height: Dp = GlassBorders.TopHighlight,
) {
    val colors = AthenaGlassTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(
                brush = Brush.horizontalGradient(
                    colors = listOf(colors.topHighlightStart, colors.topHighlightEnd),
                ),
            ),
    )
}

/**
 * 1dp glazen scheidingslijn in `vt5_glass_divider` (`#40227CAF`). Nooit grijze lijnen gebruiken.
 */
@Composable
fun GlassDivider(
    modifier: Modifier = Modifier,
    color: Color = AthenaGlassTheme.colors.divider,
    thickness: Dp = GlassBorders.Divider,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
            .background(color),
    )
}

/**
 * Sectiekop conform `Widget.VT5.SectionHeader`: hoofdletters, 12sp Bold, letterSpacing 0.08em, `cyanBright`.
 */
@Composable
fun GlassSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = AthenaGlassTheme.colors.cyanBright,
) {
    Text(
        text = text.uppercase(),
        color = color,
        style = GlassTypography.SectionHeader,
        modifier = modifier,
    )
}

/**
 * Hoofdkaart (`vt5_glass_card_bg` `#CC121A24`, rand `cyanStroke` 1.2dp, hoekradius 16dp).
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = GlassRadii.Card,
    borderWidth: Dp = GlassBorders.Card,
    borderColor: Color = AthenaGlassTheme.colors.cyanStroke,
    containerColor: Color = AthenaGlassTheme.colors.cardBg,
    showTopHighlight: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val clickableModifier = if (onClick != null) {
        Modifier
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.cyanBright.copy(alpha = 0.25f)),
                onClick = onClick,
            )
    } else {
        Modifier
    }

    Surface(
        modifier = modifier.then(clickableModifier),
        shape = shape,
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (showTopHighlight) {
                GlassTopHighlight()
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content,
            )
        }
    }
}

/**
 * Geneste subkaart / subpaneel (`bg_vt5_glass_subpanel.xml`: `#990E141D`, rand `cyanStroke` 1dp, hoekradius 12dp).
 */
@Composable
fun GlassSubCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = GlassRadii.SubCard,
    borderWidth: Dp = GlassBorders.SubCard,
    borderColor: Color = AthenaGlassTheme.colors.cyanStroke,
    containerColor: Color = AthenaGlassTheme.colors.subcardBg,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassCard(
        modifier = modifier,
        cornerRadius = cornerRadius,
        borderWidth = borderWidth,
        borderColor = borderColor,
        containerColor = containerColor,
        showTopHighlight = false,
        contentPadding = contentPadding,
        onClick = onClick,
        content = content,
    )
}

/**
 * Voorbeeld- of uitlegkader conform `bg_vt5_glass_example.xml`
 * (`tileRecentBg`, rand `#5538BDF8` 1dp, hoekradius 8dp).
 */
@Composable
fun GlassExampleCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    GlassCard(
        modifier = modifier,
        cornerRadius = GlassRadii.Example,
        borderWidth = GlassBorders.SubCard,
        borderColor = colors.exampleStroke,
        containerColor = colors.tileRecentBg,
        showTopHighlight = false,
        contentPadding = contentPadding,
        content = content,
    )
}

/**
 * Interactieve of informatieve tegel/rij met statuskleuren (`DEFAULT`, `SELECTED`, `RECENT`, `PENDING`).
 * Respecteert een minimale tikhoogte van 44dp wanneer aanklikbaar.
 */
@Composable
fun GlassTile(
    modifier: Modifier = Modifier,
    state: GlassTileState = GlassTileState.DEFAULT,
    cornerRadius: Dp = GlassRadii.Tile,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val bgColor = when (state) {
        GlassTileState.DEFAULT -> colors.tileBg
        GlassTileState.SELECTED -> colors.tileSelectedBg
        GlassTileState.RECENT -> colors.tileRecentBg
        GlassTileState.PENDING -> colors.tilePendingBg
    }
    val strokeColor = when (state) {
        GlassTileState.DEFAULT -> colors.cyanStroke
        GlassTileState.SELECTED -> colors.green
        GlassTileState.RECENT -> colors.cyanBright
        GlassTileState.PENDING -> colors.orange
    }
    val strokeWidth = when (state) {
        GlassTileState.DEFAULT -> GlassBorders.TileDefault
        GlassTileState.SELECTED -> GlassBorders.TileSelected
        GlassTileState.RECENT, GlassTileState.PENDING -> GlassBorders.TileAccent
    }

    val tileModifier = if (onClick != null) {
        modifier.defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
    } else {
        modifier
    }

    GlassCard(
        modifier = tileModifier,
        cornerRadius = cornerRadius,
        borderWidth = strokeWidth,
        borderColor = strokeColor,
        containerColor = bgColor,
        showTopHighlight = false,
        contentPadding = contentPadding,
        onClick = onClick,
        content = content,
    )
}
