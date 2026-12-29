package be.npmiddenkust.athena.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Zwevende Glassmorph dialoogkaart conform `dialog_glass_confirm.xml` en `dialog_whats_new.xml`:
 * transparant venster, `cardBg` (`#CC121A24`), hoekradius 20dp, rand `cyanStroke` 1.5dp
 * en bovenaan de 2dp [GlassTopHighlight].
 */
@Composable
fun GlassFloatingDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    borderColor: Color = AthenaGlassTheme.colors.cyanStroke,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    showTopHighlight: Boolean = true,
    includeNightVisionScrim: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(
        start = 20.dp,
        top = 18.dp,
        end = 20.dp,
        bottom = 16.dp,
    ),
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside,
            usePlatformDefaultWidth = false,
        ),
    ) {
        GlassDialogCardSurface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = GlassDimensions.DialogMaxWidth),
            borderColor = borderColor,
            showTopHighlight = showTopHighlight,
            includeNightVisionScrim = includeNightVisionScrim,
            contentPadding = contentPadding,
            content = content,
        )
    }
}

/**
 * Herbruikbare kaartcontainer van [GlassFloatingDialog], ook rechtstreeks in previews bruikbaar
 * zonder apart Android-dialoogvenster.
 */
@Composable
fun GlassDialogCardSurface(
    modifier: Modifier = Modifier,
    borderColor: Color = AthenaGlassTheme.colors.cyanStroke,
    showTopHighlight: Boolean = true,
    includeNightVisionScrim: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(
        start = 20.dp,
        top = 18.dp,
        end = 20.dp,
        bottom = 16.dp,
    ),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val shape = RoundedCornerShape(GlassRadii.Dialog)

    Surface(
        modifier = modifier.clip(shape),
        shape = shape,
        color = colors.cardBg,
        border = BorderStroke(GlassBorders.Dialog, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
    ) {
        Box {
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
            if (includeNightVisionScrim && AthenaGlassTheme.nightVisionMode == NightVisionMode.RED_LIGHT) {
                NightVisionRedScrim(modifier = Modifier.matchParentSize())
            }
        }
    }
}

/**
 * Bevestigingsdialoog 1-op-1 gebaseerd op `dialog_glass_confirm.xml`.
 *
 * Gebruikt [GlassDestructiveButton] wanneer [destructive] `true` is, anders [GlassPrimaryButton].
 */
@Composable
fun GlassConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissText: String? = "Annuleren",
    destructive: Boolean = false,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
) {
    GlassFloatingDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        dismissOnBackPress = dismissOnBackPress,
        dismissOnClickOutside = dismissOnClickOutside,
    ) {
        GlassConfirmDialogContent(
            title = title,
            message = message,
            confirmText = confirmText,
            onConfirm = onConfirm,
            dismissText = dismissText,
            onDismiss = onDismiss,
            destructive = destructive,
        )
    }
}

@Composable
internal fun GlassConfirmDialogContent(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String?,
    onDismiss: () -> Unit,
    destructive: Boolean,
) {
    val colors = AthenaGlassTheme.colors

    Text(
        text = title,
        color = colors.titleText,
        style = MaterialTheme.typography.titleLarge.copy(
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
        ),
    )

    Spacer(modifier = Modifier.height(10.dp))

    Text(
        text = message,
        color = colors.subtitleText,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
    )

    Spacer(modifier = Modifier.height(16.dp))
    GlassDivider()
    Spacer(modifier = Modifier.height(12.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!dismissText.isNullOrBlank()) {
            GlassOutlinedButton(
                text = dismissText,
                onClick = onDismiss,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
        }

        if (destructive) {
            GlassDestructiveButton(
                text = confirmText,
                onClick = onConfirm,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            )
        } else {
            GlassPrimaryButton(
                text = confirmText,
                onClick = onConfirm,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}

/**
 * Voortgangsdialoog 1-op-1 gebaseerd op `ProgressDialogHelper.kt`:
 * niet-annuleerbaar standaard, 40dp `CircularProgressIndicator` in `cyanBright`,
 * en 16sp bericht in `titleText`.
 */
@Composable
fun GlassProgressDialog(
    message: String,
    modifier: Modifier = Modifier,
    onDismissRequest: () -> Unit = {},
    dismissOnBackPress: Boolean = false,
    dismissOnClickOutside: Boolean = false,
) {
    GlassFloatingDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        dismissOnBackPress = dismissOnBackPress,
        dismissOnClickOutside = dismissOnClickOutside,
        contentPadding = PaddingValues(20.dp),
    ) {
        GlassProgressDialogContent(message = message)
    }
}

@Composable
internal fun GlassProgressDialogContent(message: String) {
    val colors = AthenaGlassTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            color = colors.cyanBright,
            trackColor = colors.divider,
            strokeWidth = 3.5.dp,
            modifier = Modifier.size(40.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = message,
            color = colors.titleText,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
            modifier = Modifier.weight(1f),
        )
    }
}
