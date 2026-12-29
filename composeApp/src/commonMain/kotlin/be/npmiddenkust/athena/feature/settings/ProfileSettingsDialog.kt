package be.npmiddenkust.athena.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.UserRole
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBadge
import be.npmiddenkust.athena.designsystem.GlassBadgeStyle
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassFloatingDialog
import be.npmiddenkust.athena.designsystem.GlassOutlinedButton
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassTextField

/**
 * Zwevende Glassmorph profieldialoog (`ProfileSettingsDialog`), gebaseerd op
 * `dialog_profile_settings.xml` en de profielvalidatieregels uit `SettingsActivity` /
 * `AdministrationActivity`:
 * - Enkel volledige naam, geldig e-mailadres en rol zijn verplicht.
 * - Adres (straat, postnummer, woonplaats), telefoon en projectverantwoordelijke zijn optioneel.
 */
@Composable
fun ProfileSettingsDialog(
    formState: ProfileFormState,
    isBusy: Boolean,
    onFormChange: ((ProfileFormState) -> ProfileFormState) -> Unit,
    onSaveClick: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors
    val scrollState = rememberScrollState()

    GlassFloatingDialog(
        onDismissRequest = { if (!isBusy) onDismissRequest() },
        modifier = modifier,
        dismissOnBackPress = !isBusy,
        dismissOnClickOutside = !isBusy,
    ) {
        Text(
            text = SettingsStrings.PROFILE_CARD_TITLE,
            color = colors.titleText,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            ),
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = SettingsStrings.PROFILE_DIALOG_SUBTITLE,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
        )

        Spacer(modifier = Modifier.height(12.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassTextField(
                value = formState.fullName,
                onValueChange = { value ->
                    onFormChange { it.copy(fullName = value, fullNameError = null) }
                },
                label = SettingsStrings.HINT_FULL_NAME_REQUIRED,
                isError = formState.fullNameError != null,
                supportingText = formState.fullNameError,
                enabled = !isBusy,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
            )

            GlassTextField(
                value = formState.email,
                onValueChange = { value ->
                    onFormChange { it.copy(email = value, emailError = null) }
                },
                label = SettingsStrings.HINT_EMAIL_REQUIRED,
                isError = formState.emailError != null,
                supportingText = formState.emailError,
                enabled = !isBusy,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                ),
            )

            GlassTextField(
                value = formState.streetAndNumber,
                onValueChange = { value ->
                    onFormChange { it.copy(streetAndNumber = value) }
                },
                label = SettingsStrings.HINT_STREET_OPTIONAL,
                enabled = !isBusy,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next,
                ),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassTextField(
                    value = formState.postalCode,
                    onValueChange = { value ->
                        onFormChange { it.copy(postalCode = value) }
                    },
                    label = SettingsStrings.HINT_POSTAL_CODE_OPTIONAL,
                    enabled = !isBusy,
                    modifier = Modifier.weight(0.9f),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                    ),
                )

                GlassTextField(
                    value = formState.municipality,
                    onValueChange = { value ->
                        onFormChange { it.copy(municipality = value) }
                    },
                    label = SettingsStrings.HINT_MUNICIPALITY_OPTIONAL,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1.1f),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                )
            }

            GlassTextField(
                value = formState.phone,
                onValueChange = { value ->
                    onFormChange { it.copy(phone = value) }
                },
                label = SettingsStrings.HINT_PHONE_OPTIONAL,
                enabled = !isBusy,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Next,
                ),
            )

            Spacer(modifier = Modifier.height(4.dp))
            GlassSectionHeader(text = SettingsStrings.ROLE_TITLE_REQUIRED)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassChip(
                    text = SettingsStrings.ROLE_OBSERVER,
                    selected = formState.role == UserRole.OBSERVER,
                    enabled = !isBusy,
                    onClick = {
                        onFormChange { it.copy(role = UserRole.OBSERVER) }
                    },
                )

                GlassChip(
                    text = SettingsStrings.ROLE_COORDINATOR,
                    selected = formState.role == UserRole.PROJECT_COORDINATOR,
                    enabled = !isBusy,
                    onClick = {
                        onFormChange {
                            it.copy(
                                role = UserRole.PROJECT_COORDINATOR,
                                coordinatorEmailError = null,
                            )
                        }
                    },
                )
            }

            if (formState.role == UserRole.OBSERVER) {
                GlassTextField(
                    value = formState.coordinatorName,
                    onValueChange = { value ->
                        onFormChange { it.copy(coordinatorName = value) }
                    },
                    label = SettingsStrings.HINT_COORDINATOR_NAME_OPTIONAL,
                    enabled = !isBusy,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                )

                GlassTextField(
                    value = formState.coordinatorEmail,
                    onValueChange = { value ->
                        onFormChange {
                            it.copy(coordinatorEmail = value, coordinatorEmailError = null)
                        }
                    },
                    label = SettingsStrings.HINT_COORDINATOR_EMAIL_OPTIONAL,
                    isError = formState.coordinatorEmailError != null,
                    supportingText = formState.coordinatorEmailError,
                    enabled = !isBusy,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                    ),
                )

                Text(
                    text = SettingsStrings.COORDINATOR_OPTIONAL_EXPLANATION,
                    color = colors.subtitleText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                )
            } else {
                Spacer(modifier = Modifier.height(2.dp))
                GlassBadge(
                    text = SettingsStrings.COORDINATOR_STATUS_ACTIVE,
                    style = GlassBadgeStyle.OK,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassOutlinedButton(
                text = SettingsStrings.ACTION_CANCEL,
                onClick = onDismissRequest,
                enabled = !isBusy,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            GlassPrimaryButton(
                text = SettingsStrings.ACTION_SAVE,
                onClick = onSaveClick,
                enabled = !isBusy,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}
