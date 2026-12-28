package be.npmiddenkust.athena.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.resources.Res
import be.npmiddenkust.athena.designsystem.resources.ic_dropdown_arrow
import org.jetbrains.compose.resources.painterResource

/**
 * Badgestijlen voor [GlassBadge], overeenkomstig `bg_vt5_glass_badge_*.xml` en de statuskleuren.
 */
enum class GlassBadgeStyle {
    NEW,
    IMPROVED,
    BASE,
    OK,
    ERROR,
}

/**
 * Glazen tekstinvoerveld conform `Widget.VT5.TextInputLayout.Glass` en `view_field.xml`:
 * subcard-achtergrond (`#990E141D`), hoekradius 10dp, cyaan focusrand (`cyanBright`),
 * standaard cyaan rand (`cyanStroke`), witte invoertekst en `subtitleText` voor hints.
 */
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val colors = AthenaGlassTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = GlassDimensions.PreferredButtonHeight),
        enabled = enabled,
        readOnly = readOnly,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        isError = isError,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = colors.titleText,
            fontSize = 15.sp,
        ),
        label = label?.let { text ->
            {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        placeholder = placeholder?.let { text ->
            {
                Text(
                    text = text,
                    color = colors.subtitleText,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        supportingText = supportingText?.let { text ->
            {
                Text(
                    text = text,
                    color = if (isError) colors.red else colors.subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = RoundedCornerShape(GlassRadii.Input),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.titleText,
            unfocusedTextColor = colors.titleText,
            disabledTextColor = colors.subtitleText.copy(alpha = 0.6f),
            errorTextColor = colors.titleText,
            focusedContainerColor = colors.subcardBg,
            unfocusedContainerColor = colors.subcardBg,
            disabledContainerColor = colors.subcardBg.copy(alpha = 0.5f),
            errorContainerColor = colors.subcardBg,
            cursorColor = colors.cyanBright,
            errorCursorColor = colors.red,
            focusedBorderColor = colors.cyanBright,
            unfocusedBorderColor = colors.cyanStroke,
            disabledBorderColor = colors.divider,
            errorBorderColor = colors.red,
            focusedLabelColor = colors.cyanBright,
            unfocusedLabelColor = colors.subtitleText,
            disabledLabelColor = colors.subtitleText.copy(alpha = 0.6f),
            errorLabelColor = colors.red,
            focusedPlaceholderColor = colors.subtitleText,
            unfocusedPlaceholderColor = colors.subtitleText,
            focusedLeadingIconColor = colors.cyanBright,
            unfocusedLeadingIconColor = colors.subtitleText,
            focusedTrailingIconColor = colors.cyanBright,
            unfocusedTrailingIconColor = colors.subtitleText,
        ),
    )
}

/**
 * Generieke Glassmorph dropdown (`bg_vt5_glass_spinner.xml` + `bg_vt5_glass_dropdown.xml` +
 * `item_glass_dropdown.xml`).
 *
 * Toont ALTIJD een donkere glass-popup (`#EB121A24`, cyaan rand 1.5dp, hoekradius 12dp)
 * met items ≥ 48dp hoog — nooit een standaard witte dropdown.
 */
@Composable
fun <T> GlassDropdown(
    items: List<T>,
    selectedItem: T?,
    onItemSelected: (T) -> Unit,
    itemLabel: (T) -> String,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "Kies een optie…",
    enabled: Boolean = true,
    itemSubtitle: ((T) -> String?)? = null,
) {
    val colors = AthenaGlassTheme.colors
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(targetValue = if (expanded) 180f else 0f)
    val triggerShape = RoundedCornerShape(GlassRadii.Spinner)
    val interactionSource = remember { MutableInteractionSource() }

    Column(modifier = modifier.fillMaxWidth()) {
        if (!label.isNullOrBlank()) {
            GlassSectionHeader(text = label)
            Spacer(modifier = Modifier.height(6.dp))
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = GlassDimensions.PreferredButtonHeight)
                    .alpha(if (enabled) 1f else 0.45f)
                    .clip(triggerShape)
                    .clickable(
                        enabled = enabled && items.isNotEmpty(),
                        role = Role.DropdownList,
                        interactionSource = interactionSource,
                        indication = ripple(color = colors.cyanBright.copy(alpha = 0.25f)),
                        onClick = { expanded = !expanded },
                    ),
                shape = triggerShape,
                color = colors.subcardBg,
                border = BorderStroke(
                    width = if (expanded) GlassBorders.Dropdown else GlassBorders.Input,
                    color = if (expanded) colors.cyanBright else colors.cyanStroke,
                ),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = GlassDimensions.PreferredButtonHeight)
                        .padding(start = 14.dp, top = 10.dp, end = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selectedItem?.let(itemLabel) ?: placeholder,
                        color = if (selectedItem != null) colors.titleText else colors.subtitleText,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        painter = painterResource(Res.drawable.ic_dropdown_arrow),
                        contentDescription = null,
                        tint = colors.cyanBright,
                        modifier = Modifier
                            .size(24.dp)
                            .rotate(arrowRotation),
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                shape = RoundedCornerShape(GlassRadii.Dropdown),
                containerColor = colors.dropdownBg,
                border = BorderStroke(GlassBorders.Dropdown, colors.cyanStroke),
                tonalElevation = 0.dp,
                shadowElevation = 8.dp,
            ) {
                items.forEach { item ->
                    val isSelected = item == selectedItem
                    val subtitle = itemSubtitle?.invoke(item)
                    DropdownMenuItem(
                        modifier = Modifier
                            .defaultMinSize(minHeight = GlassDimensions.DropdownItemMinHeight)
                            .background(if (isSelected) colors.tileRecentBg else colors.dropdownBg),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        text = {
                            Column {
                                Text(
                                    text = itemLabel(item),
                                    color = if (isSelected) colors.cyanBright else colors.titleText,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!subtitle.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = subtitle,
                                        color = colors.subtitleText,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        },
                        onClick = {
                            expanded = false
                            onItemSelected(item)
                        },
                    )
                }
            }
        }
    }
}

/**
 * Filter- of selectiechip conform `view_chip.xml`, `vt5_chip_*.xml` en `vt5_chip_red_light_*.xml`.
 *
 * Volledig afgerond (999dp), minimale hoogte 44dp, vette tekst, en schakelt automatisch over
 * op de roodlicht-stijl wanneer [NightVisionMode.RED_LIGHT] actief is.
 */
@Composable
fun GlassChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    useRedLightStyle: Boolean = AthenaGlassTheme.nightVisionMode == NightVisionMode.RED_LIGHT,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = AthenaGlassTheme.colors
    val shape = RoundedCornerShape(GlassRadii.Pill)
    val interactionSource = remember { MutableInteractionSource() }

    val backgroundColor = when {
        selected && useRedLightStyle -> colors.nightVisionRedChipBg
        selected -> colors.chipActiveBg
        else -> colors.chipInactiveBg
    }
    val borderColor = when {
        selected && useRedLightStyle -> colors.nightVisionRedChipStroke
        selected -> colors.cyanBright
        else -> colors.chipInactiveStroke
    }
    val borderWidth = if (selected) GlassBorders.ChipActive else GlassBorders.ChipInactive
    val textColor = when {
        selected && useRedLightStyle -> colors.nightVisionRedChipText
        selected -> colors.white
        else -> colors.subtitleText
    }
    val rippleColor = if (useRedLightStyle) {
        colors.nightVisionRedAccent.copy(alpha = 0.30f)
    } else {
        colors.cyanBright.copy(alpha = 0.25f)
    }

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .clickable(
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                indication = ripple(color = rippleColor),
                onClick = onClick,
            ),
        shape = shape,
        color = backgroundColor,
        border = BorderStroke(borderWidth, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                color = textColor,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (trailingIcon != null) {
                Spacer(modifier = Modifier.width(6.dp))
                trailingIcon()
            }
        }
    }
}

/**
 * Pill-badge voor status- en releaselabels (`NEW`, `IMPROVED`, `BASE`, `OK`, `ERROR`),
 * conform `bg_vt5_glass_badge_*.xml` en de statuskleuren. Tekst nooit kleiner dan 11sp.
 */
@Composable
fun GlassBadge(
    text: String,
    modifier: Modifier = Modifier,
    style: GlassBadgeStyle = GlassBadgeStyle.BASE,
) {
    val colors = AthenaGlassTheme.colors
    val bgColor = when (style) {
        GlassBadgeStyle.NEW -> colors.tileSelectedBg
        GlassBadgeStyle.IMPROVED -> colors.tileRecentBg
        GlassBadgeStyle.BASE -> colors.subcardBg
        GlassBadgeStyle.OK -> colors.statusOkBg
        GlassBadgeStyle.ERROR -> colors.statusErrorBg
    }
    val borderColor = when (style) {
        GlassBadgeStyle.NEW -> colors.green
        GlassBadgeStyle.IMPROVED -> colors.cyanBright
        GlassBadgeStyle.BASE -> colors.cyanStroke
        GlassBadgeStyle.OK -> colors.green
        GlassBadgeStyle.ERROR -> colors.red
    }
    val textColor = when (style) {
        GlassBadgeStyle.NEW -> colors.green
        GlassBadgeStyle.IMPROVED -> colors.cyanBright
        GlassBadgeStyle.BASE -> colors.subtitleText
        GlassBadgeStyle.OK -> colors.green
        GlassBadgeStyle.ERROR -> colors.red
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GlassRadii.Pill),
        color = bgColor,
        border = BorderStroke(GlassBorders.Badge, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Text(
            text = text,
            color = textColor,
            style = GlassTypography.Badge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
