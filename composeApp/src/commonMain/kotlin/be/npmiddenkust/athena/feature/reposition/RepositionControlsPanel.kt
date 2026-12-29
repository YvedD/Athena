package be.npmiddenkust.athena.feature.reposition

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBadge
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassBorders
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.GlassSubCard

@Composable
internal fun RepositionHeaderCard(
    uiState: RepositionUiState,
    onBackClick: () -> Unit,
    onSelectBaseLayer: (RepositionBaseMapLayer) -> Unit,
    onToggleRedLight: () -> Unit,
    onRecenterClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    GlassCard(
        modifier = modifier.then(
            if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
        ),
        cornerRadius = GlassRadii.DialogCompact,
        showTopHighlight = true,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassOutlinedButton(
                text = RepositionStrings.BACK,
                onClick = onBackClick,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = uiState.headerTitle,
                    color = colors.titleText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = uiState.headerHint,
                    color = colors.subtitleText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                )
            }
            uiState.changeBadgeText?.let { badge ->
                Spacer(modifier = Modifier.width(8.dp))
                GlassBadge(text = badge, style = GlassBadgeStyle.IMPROVED)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassChip(
                text = RepositionStrings.LAYER_TOPO,
                selected = uiState.isTopoChipSelected,
                onClick = { onSelectBaseLayer(RepositionBaseMapLayer.TOPO) },
            )
            GlassChip(
                text = RepositionStrings.LAYER_DARK,
                selected = uiState.isDarkChipSelected,
                onClick = { onSelectBaseLayer(RepositionBaseMapLayer.DARK) },
            )
            GlassChip(
                text = RepositionStrings.LAYER_SATELLITE,
                selected = uiState.isSatelliteChipSelected,
                onClick = { onSelectBaseLayer(RepositionBaseMapLayer.SATELLITE) },
            )
            GlassChip(
                text = RepositionStrings.LAYER_RED_LIGHT,
                selected = uiState.isRedLightEnabled,
                onClick = onToggleRedLight,
                useRedLightStyle = true,
            )
            GlassChip(
                text = RepositionStrings.RECENTER,
                selected = false,
                onClick = onRecenterClick,
            )
        }
    }
}

@Composable
internal fun RepositionBottomPanel(
    uiState: RepositionUiState,
    onSelectOwl: (String) -> Unit,
    onResetSelectedClick: () -> Unit,
    onProvisionalConfirmClick: () -> Unit,
    onResetAllClick: () -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val isTablet = AthenaGlassTheme.isTabletLayout
    GlassCard(
        modifier = modifier.then(
            if (isTablet) Modifier.widthIn(max = GlassDimensions.TabletMapPanelMaxWidth) else Modifier,
        ),
        cornerRadius = GlassRadii.DialogCompact,
        showTopHighlight = true,
        contentPadding = PaddingValues(12.dp),
    ) {
        if (uiState.mode == RepositionMode.OWLS && uiState.owls.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                uiState.owls.forEach { owl ->
                    OwlSelectorChip(
                        owl = owl,
                        selected = owl.id == uiState.selectedOwlId,
                        onClick = { onSelectOwl(owl.id) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        GlassSubCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 12.dp, top = 10.dp, end = 10.dp, bottom = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.activeItemTitle,
                        color = colors.titleText,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = uiState.activeItemDetails,
                        color = colors.subtitleText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        ),
                    )
                    uiState.activeItemDelta?.let { delta ->
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = delta,
                            color = colors.cyanBright,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }

                if (uiState.canResetSelected) {
                    Spacer(modifier = Modifier.width(8.dp))
                    OrangeResetButton(
                        text = RepositionStrings.RESET_SINGLE,
                        onClick = onResetSelectedClick,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(10.dp))

        GlassPrimaryButton(
            text = uiState.confirmButtonText,
            onClick = onProvisionalConfirmClick,
            enabled = uiState.hasPendingChanges && !uiState.isSaving,
            minHeight = GlassDimensions.PreferredButtonHeight,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassOutlinedButton(
                text = RepositionStrings.RESET_ALL,
                onClick = onResetAllClick,
                enabled = uiState.hasPendingChanges && !uiState.isSaving,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f),
            )
            GlassOutlinedButton(
                text = RepositionStrings.CANCEL,
                onClick = onCancelClick,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun OwlSelectorChip(
    owl: EditableOwl,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val shape = RoundedCornerShape(GlassRadii.Pill)
    val bgColor = if (selected) colors.chipActiveBg else colors.chipInactiveBg
    val borderColor = when {
        owl.isModified -> colors.orange
        selected -> colors.cyanBright
        else -> colors.chipInactiveStroke
    }
    val textColor = if (selected) colors.white else colors.subtitleText

    Surface(
        modifier = Modifier
            .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
            .clip(shape)
            .clickable(
                role = Role.Checkbox,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = borderColor.copy(alpha = 0.25f)),
                onClick = onClick,
            ),
        shape = shape,
        color = bgColor,
        border = BorderStroke(GlassBorders.ChipActive, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val label = RepositionStrings.owlChipLabel(owl)
            Text(
                text = if (selected) "✓ $label" else label,
                color = textColor,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun OrangeResetButton(
    text: String,
    onClick: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val shape = RoundedCornerShape(GlassRadii.Button)
    Surface(
        modifier = Modifier
            .defaultMinSize(minWidth = GlassDimensions.MinTouchTarget, minHeight = GlassDimensions.MinTouchTarget)
            .clip(shape)
            .clickable(
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.pauseButtonRipple),
                onClick = onClick,
            ),
        shape = shape,
        color = colors.subcardBg,
        border = BorderStroke(GlassBorders.ButtonOutlined, colors.orange),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = colors.orange,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
    }
}
