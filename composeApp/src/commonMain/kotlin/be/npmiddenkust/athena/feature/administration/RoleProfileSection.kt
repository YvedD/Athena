package be.npmiddenkust.athena.feature.administration

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.npmiddenkust.athena.UserRole
import be.npmiddenkust.athena.designsystem.AthenaGlassTheme
import be.npmiddenkust.athena.designsystem.GlassBorders
import be.npmiddenkust.athena.designsystem.GlassCard
import be.npmiddenkust.athena.designsystem.GlassChip
import be.npmiddenkust.athena.designsystem.GlassDimensions
import be.npmiddenkust.athena.designsystem.GlassDivider
import be.npmiddenkust.athena.designsystem.GlassPrimaryButton
import be.npmiddenkust.athena.designsystem.GlassRadii
import be.npmiddenkust.athena.designsystem.GlassSectionHeader
import be.npmiddenkust.athena.designsystem.GlassTextField

/**
 * Kaart 1 op het Administratiescherm: persoonsgegevens, rolkeuze
 * (Gewone waarnemer / Projectverantwoordelijke) en optionele gegevens van de projectverantwoordelijke.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoleProfileSection(
    form: AdministrationFormState,
    controlsEnabled: Boolean,
    onFormChange: ((AdministrationFormState) -> AdministrationFormState) -> Unit,
    onRoleSelected: (UserRole) -> Unit,
    onSaveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AthenaGlassTheme.colors

    GlassCard(modifier = modifier.fillMaxWidth()) {
        GlassSectionHeader(text = AdministrationStrings.CARD_PROFILE_ROLE_TITLE)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = AdministrationStrings.CARD_PROFILE_ROLE_SUBTITLE,
            color = colors.subtitleText,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
        )

        Spacer(modifier = Modifier.height(12.dp))
        GlassTextField(
            value = form.fullName,
            onValueChange = { value ->
                onFormChange { it.copy(fullName = value, fullNameError = null) }
            },
            label = AdministrationStrings.HINT_FULL_NAME,
            supportingText = form.fullNameError,
            isError = form.fullNameError != null,
            enabled = controlsEnabled,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            ),
        )

        Spacer(modifier = Modifier.height(10.dp))
        GlassTextField(
            value = form.email,
            onValueChange = { value ->
                onFormChange { it.copy(email = value, emailError = null) }
            },
            label = AdministrationStrings.HINT_EMAIL,
            supportingText = form.emailError,
            isError = form.emailError != null,
            enabled = controlsEnabled,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
        )

        Spacer(modifier = Modifier.height(10.dp))
        GlassTextField(
            value = form.streetAndNumber,
            onValueChange = { value ->
                onFormChange { it.copy(streetAndNumber = value) }
            },
            label = AdministrationStrings.HINT_STREET,
            enabled = controlsEnabled,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next,
            ),
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GlassTextField(
                value = form.postalCode,
                onValueChange = { value ->
                    onFormChange { it.copy(postalCode = value) }
                },
                label = AdministrationStrings.HINT_POSTAL_CODE,
                enabled = controlsEnabled,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.weight(0.4f),
            )
            GlassTextField(
                value = form.municipality,
                onValueChange = { value ->
                    onFormChange { it.copy(municipality = value) }
                },
                label = AdministrationStrings.HINT_MUNICIPALITY,
                enabled = controlsEnabled,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.weight(0.6f),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        GlassTextField(
            value = form.phone,
            onValueChange = { value ->
                onFormChange { it.copy(phone = value) }
            },
            label = AdministrationStrings.HINT_PHONE,
            enabled = controlsEnabled,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Next,
            ),
        )

        Spacer(modifier = Modifier.height(14.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = AdministrationStrings.ROLE_TITLE,
            color = colors.titleText,
            style = MaterialTheme.typography.titleSmall,
        )
        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassChip(
                text = AdministrationStrings.ROLE_OBSERVER,
                selected = form.role == UserRole.OBSERVER,
                onClick = { onRoleSelected(UserRole.OBSERVER) },
                enabled = controlsEnabled,
            )
            GlassChip(
                text = AdministrationStrings.ROLE_COORDINATOR,
                selected = form.role == UserRole.PROJECT_COORDINATOR,
                onClick = { onRoleSelected(UserRole.PROJECT_COORDINATOR) },
                enabled = controlsEnabled,
            )
        }

        if (form.role == UserRole.OBSERVER) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
                GlassTextField(
                    value = form.coordinatorName,
                    onValueChange = { value ->
                        onFormChange { it.copy(coordinatorName = value, coordinatorNameError = null) }
                    },
                    label = AdministrationStrings.HINT_COORDINATOR_NAME,
                    supportingText = form.coordinatorNameError,
                    isError = form.coordinatorNameError != null,
                    enabled = controlsEnabled,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                )
                Spacer(modifier = Modifier.height(10.dp))
                GlassTextField(
                    value = form.coordinatorEmail,
                    onValueChange = { value ->
                        onFormChange { it.copy(coordinatorEmail = value, coordinatorEmailError = null) }
                    },
                    label = AdministrationStrings.HINT_COORDINATOR_EMAIL,
                    supportingText = form.coordinatorEmailError,
                    isError = form.coordinatorEmailError != null,
                    enabled = controlsEnabled,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                    ),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = AdministrationStrings.COORDINATOR_OPTIONAL_EXPLANATION,
                    color = colors.subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        } else {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = GlassDimensions.MinTouchTarget),
                shape = RoundedCornerShape(GlassRadii.SubCard),
                color = colors.tileSelectedBg,
                border = BorderStroke(GlassBorders.Badge, colors.green),
                tonalElevation = 0.dp,
            ) {
                Text(
                    text = AdministrationStrings.COORDINATOR_STATUS_ACTIVE,
                    color = colors.green,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        GlassPrimaryButton(
            text = AdministrationStrings.SAVE_PROFILE_ROLE_BUTTON,
            onClick = onSaveClick,
            enabled = controlsEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
