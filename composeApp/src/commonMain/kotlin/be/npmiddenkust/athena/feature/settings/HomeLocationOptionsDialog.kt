package be.npmiddenkust.athena.feature.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassFloatingDialog
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassSecondaryButton

/**
 * Zwevende Glassmorph optiesdialoog voor het instellen of bijwerken van vertrekplaats Thuis,
 * 1-op-1 gebaseerd op `dialog_home_location_options.xml` en `SettingsActivity.showGlassHomeOptionsDialog`.
 */
@Composable
fun HomeLocationOptionsDialog(
    dialogState: HomeLocationDialogState,
    onUseAddressClick: () -> Unit,
    onConfirmGpsProposal: (HomeLocationDialogState.GpsProposal) -> Unit,
    onRequestCurrentGpsClick: () -> Unit,
    onPickOnMapClick: (overrideLat: Double?, overrideLon: Double?) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors

    val message: String
    val primaryText: String
    val onPrimary: () -> Unit
    val secondaryText: String?
    val onSecondary: (() -> Unit)?
    val tertiaryText: String?
    val onTertiary: (() -> Unit)?

    when (dialogState) {
        is HomeLocationDialogState.ChooseMethod -> {
            message = SettingsStrings.homeChooseMethodMessage(dialogState.addressLabel)
            primaryText = SettingsStrings.HOME_USE_ADDRESS_OPTION
            onPrimary = onUseAddressClick
            secondaryText = SettingsStrings.HOME_PICK_MAP_OPTION
            onSecondary = { onPickOnMapClick(null, null) }
            tertiaryText = SettingsStrings.HOME_USE_GPS_OPTION
            onTertiary = onRequestCurrentGpsClick
        }

        is HomeLocationDialogState.GpsProposal -> {
            message = SettingsStrings.homeGpsProposalMessage(
                label = dialogState.label,
                lat = dialogState.latitude,
                lon = dialogState.longitude,
            )
            primaryText = SettingsStrings.HOME_USE_CURRENT_LOCATION
            onPrimary = { onConfirmGpsProposal(dialogState) }
            secondaryText = SettingsStrings.HOME_PICK_MAP_OPTION
            onSecondary = { onPickOnMapClick(dialogState.latitude, dialogState.longitude) }
            tertiaryText = null
            onTertiary = null
        }

        is HomeLocationDialogState.NoGps -> {
            message = if (dialogState.permissionDenied) {
                SettingsStrings.HOME_GPS_PERMISSION_DENIED
            } else {
                SettingsStrings.HOME_GPS_NO_FIX
            }
            primaryText = SettingsStrings.HOME_PICK_MAP_OPTION
            onPrimary = { onPickOnMapClick(null, null) }
            secondaryText = null
            onSecondary = null
            tertiaryText = null
            onTertiary = null
        }
    }

    GlassFloatingDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        Text(
            text = SettingsStrings.HOME_DIALOG_TITLE,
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
        Spacer(modifier = Modifier.height(14.dp))

        GlassPrimaryButton(
            text = primaryText,
            onClick = onPrimary,
            modifier = Modifier.fillMaxWidth(),
        )

        if (secondaryText != null && onSecondary != null) {
            Spacer(modifier = Modifier.height(10.dp))
            GlassSecondaryButton(
                text = secondaryText,
                onClick = onSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (tertiaryText != null && onTertiary != null) {
            Spacer(modifier = Modifier.height(10.dp))
            GlassOutlinedButton(
                text = tertiaryText,
                onClick = onTertiary,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        GlassOutlinedButton(
            text = SettingsStrings.ACTION_CANCEL,
            onClick = onDismissRequest,
            minHeight = GlassDimensions.MinTouchTarget,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
