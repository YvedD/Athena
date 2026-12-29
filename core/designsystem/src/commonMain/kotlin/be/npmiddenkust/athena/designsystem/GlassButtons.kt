package be.npmiddenkust.athena.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp

/**
 * Interne basis voor alle Glassmorph knoppen met gegarandeerde minimale tikhoogte (≥ 44dp),
 * hoekradius 16dp, exacte rand, ripple en uitgeschakelde status.
 */
@Composable
private fun GlassButtonBase(
    text: String,
    onClick: () -> Unit,
    containerColor: Color,
    borderColor: Color,
    borderWidth: Dp,
    contentColor: Color,
    rippleColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = GlassDimensions.PreferredButtonHeight,
    cornerRadius: Dp = GlassRadii.Button,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    textFontSize: TextUnit = TextUnit.Unspecified,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val safeMinHeight = if (minHeight < GlassDimensions.MinTouchTarget) {
        GlassDimensions.MinTouchTarget
    } else {
        minHeight
    }
    val resolvedTextStyle = if (textFontSize.isSpecified) {
        val safeFontSize = if (textFontSize.value < 11f) 11.sp else textFontSize
        MaterialTheme.typography.labelLarge.copy(
            fontWeight = FontWeight.Bold,
            fontSize = safeFontSize,
        )
    } else {
        MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
    }
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = safeMinHeight)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = rippleColor),
                onClick = onClick,
            ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = safeMinHeight)
                    .padding(contentPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    color = contentColor,
                    style = resolvedTextStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (trailingIcon != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    trailingIcon()
                }
            }
        }
    }
}

/**
 * Primaire actieknop (`Widget.VT5.Button.Primary` + `vt5_btn_glass_primary.xml`):
 * blauw glas `#7709334D`, groene rand `#80D97A` 2dp, tekst wit, ripple `#4080D97A`.
 */
@Composable
fun GlassPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = GlassDimensions.PreferredButtonHeight,
    cornerRadius: Dp = GlassRadii.Button,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    textFontSize: TextUnit = TextUnit.Unspecified,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = AthenaGlassTheme.colors
    GlassButtonBase(
        text = text,
        onClick = onClick,
        containerColor = colors.primaryButtonBg,
        borderColor = colors.green,
        borderWidth = GlassBorders.ButtonPrimary,
        contentColor = colors.white,
        rippleColor = colors.primaryButtonRipple,
        modifier = modifier,
        enabled = enabled,
        minHeight = minHeight,
        cornerRadius = cornerRadius,
        contentPadding = contentPadding,
        textFontSize = textFontSize,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
    )
}

/**
 * Secundaire actieknop (`Widget.VT5.Button.Secondary` + `vt5_btn_glass_secondary.xml`):
 * donker glas `#66121A24`, cyaan rand `cyanStroke` 1.5dp, tekst wit, ripple `#40117CAF`.
 */
@Composable
fun GlassSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = GlassDimensions.PreferredButtonHeight,
    cornerRadius: Dp = GlassRadii.Button,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    textFontSize: TextUnit = TextUnit.Unspecified,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = AthenaGlassTheme.colors
    GlassButtonBase(
        text = text,
        onClick = onClick,
        containerColor = colors.secondaryButtonBg,
        borderColor = colors.cyanStroke,
        borderWidth = GlassBorders.ButtonSecondary,
        contentColor = colors.white,
        rippleColor = colors.secondaryButtonRipple,
        modifier = modifier,
        enabled = enabled,
        minHeight = minHeight,
        cornerRadius = cornerRadius,
        contentPadding = contentPadding,
        textFontSize = textFontSize,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
    )
}

/**
 * Outlined / navigatie- / toggleknop (`Widget.VT5.Button.Outlined`):
 * vulling `subcardBg` (`#990E141D`), rand `cyanStroke` 1.5dp (of `cyanBright` bij [selected]),
 * hoekradius 16dp, tekst wit.
 */
@Composable
fun GlassOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    minHeight: Dp = GlassDimensions.PreferredButtonHeight,
    cornerRadius: Dp = GlassRadii.Button,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    textFontSize: TextUnit = TextUnit.Unspecified,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = AthenaGlassTheme.colors
    val containerColor = if (selected) colors.chipActiveBg else colors.subcardBg
    val borderColor = if (selected) colors.cyanBright else colors.cyanStroke
    GlassButtonBase(
        text = text,
        onClick = onClick,
        containerColor = containerColor,
        borderColor = borderColor,
        borderWidth = GlassBorders.ButtonOutlined,
        contentColor = colors.white,
        rippleColor = colors.cyanBright.copy(alpha = 0.25f),
        modifier = modifier,
        enabled = enabled,
        minHeight = minHeight,
        cornerRadius = cornerRadius,
        contentPadding = contentPadding,
        textFontSize = textFontSize,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
    )
}

/**
 * Pauzeknop voor protocol/navigatie (`vt5_btn_glass_pause.xml`):
 * warm glas `#BD2B1609`, oranje rand `#FFA94D` 2dp, tekst wit, ripple `#45FFA94D`.
 */
@Composable
fun GlassPauseButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = GlassDimensions.PreferredButtonHeight,
    cornerRadius: Dp = GlassRadii.Button,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    textFontSize: TextUnit = TextUnit.Unspecified,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = AthenaGlassTheme.colors
    GlassButtonBase(
        text = text,
        onClick = onClick,
        containerColor = colors.tilePendingBg,
        borderColor = colors.orange,
        borderWidth = GlassBorders.ButtonPause,
        contentColor = colors.white,
        rippleColor = colors.pauseButtonRipple,
        modifier = modifier,
        enabled = enabled,
        minHeight = minHeight,
        cornerRadius = cornerRadius,
        contentPadding = contentPadding,
        textFontSize = textFontSize,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
    )
}

/**
 * Noodstopknop voor veldprotocol (`vt5_btn_glass_emergency.xml`):
 * donkerrood glas `#CC8E1616`, rode rand `#FF6B6B` 2dp, tekst wit, ripple `#55FF6B6B`.
 */
@Composable
fun GlassEmergencyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = GlassDimensions.PreferredButtonHeight,
    cornerRadius: Dp = GlassRadii.Button,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    textFontSize: TextUnit = TextUnit.Unspecified,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = AthenaGlassTheme.colors
    GlassButtonBase(
        text = text,
        onClick = onClick,
        containerColor = colors.emergencyButtonBg,
        borderColor = colors.red,
        borderWidth = GlassBorders.ButtonEmergency,
        contentColor = colors.white,
        rippleColor = colors.emergencyButtonRipple,
        modifier = modifier,
        enabled = enabled,
        minHeight = minHeight,
        cornerRadius = cornerRadius,
        contentPadding = contentPadding,
        textFontSize = textFontSize,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
    )
}

/**
 * Destructieve knop (`Widget.VT5.Button.Outlined` met `vt5_red` tekst en rand,
 * zoals in `dialog_glass_confirm.xml` en `GLASSMORPH-HUISSTIJL.md` §6).
 */
@Composable
fun GlassDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = GlassDimensions.PreferredButtonHeight,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = AthenaGlassTheme.colors
    GlassButtonBase(
        text = text,
        onClick = onClick,
        containerColor = colors.subcardBg,
        borderColor = colors.red,
        borderWidth = GlassBorders.ButtonOutlined,
        contentColor = colors.red,
        rippleColor = colors.emergencyButtonRipple,
        modifier = modifier,
        enabled = enabled,
        minHeight = minHeight,
        contentPadding = contentPadding,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
    )
}

/**
 * Glazen icoonknop (`Widget.VT5.Button.Outlined.IconOnly`), altijd minstens 44×44dp.
 */
@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    size: Dp = GlassDimensions.MinTouchTarget,
    cornerRadius: Dp = GlassRadii.SubCard,
    content: @Composable () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val safeSize = if (size < GlassDimensions.MinTouchTarget) GlassDimensions.MinTouchTarget else size
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier
            .defaultMinSize(minWidth = safeSize, minHeight = safeSize)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = colors.cyanBright.copy(alpha = 0.25f)),
                onClick = onClick,
            ),
        shape = shape,
        color = if (selected) colors.chipActiveBg else colors.subcardBg,
        border = BorderStroke(
            width = GlassBorders.ButtonOutlined,
            color = if (selected) colors.cyanBright else colors.cyanStroke,
        ),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.white) {
            Box(
                modifier = Modifier.defaultMinSize(minWidth = safeSize, minHeight = safeSize),
                contentAlignment = Alignment.Center,
            ) {
                content()
            }
        }
    }
}
