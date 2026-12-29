package be.npmiddenkust.athena.feature.observations.manager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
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
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalMaterial3Api::class, ExperimentalTime::class)
@Composable
fun GlassDatePickerDialog(
    initialYear: Int,
    initialMonth: Int,
    initialDay: Int,
    onDateSelected: (year: Int, month: Int, day: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val initialMillis = LocalDateTime(
        LocalDate(initialYear, initialMonth, initialDay),
        LocalTime(12, 0),
    ).toInstant(TimeZone.UTC).toEpochMilliseconds()

    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    GlassFloatingDialog(
        onDismissRequest = onDismiss,
        contentPadding = PaddingValues(start = 12.dp, top = 14.dp, end = 12.dp, bottom = 14.dp),
    ) {
        DatePicker(
            state = datePickerState,
            showModeToggle = false,
            colors = DatePickerDefaults.colors(
                containerColor = colors.cardBg,
                titleContentColor = colors.cyanBright,
                headlineContentColor = colors.titleText,
                weekdayContentColor = colors.subtitleText,
                subheadContentColor = colors.subtitleText,
                navigationContentColor = colors.cyanBright,
                yearContentColor = colors.titleText,
                currentYearContentColor = colors.cyanBright,
                selectedYearContentColor = colors.onPrimary,
                selectedYearContainerColor = colors.cyanBright,
                dayContentColor = colors.titleText,
                selectedDayContentColor = colors.onPrimary,
                selectedDayContainerColor = colors.cyanBright,
                todayContentColor = colors.green,
                todayDateBorderColor = colors.green,
                dividerColor = colors.divider,
            ),
        )

        Spacer(modifier = Modifier.height(8.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassOutlinedButton(
                text = "Annuleren",
                onClick = onDismiss,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            GlassPrimaryButton(
                text = "Bevestigen",
                onClick = {
                    val selectedMillis = datePickerState.selectedDateMillis
                    if (selectedMillis != null) {
                        val pickedDate = Instant.fromEpochMilliseconds(selectedMillis)
                            .toLocalDateTime(TimeZone.UTC).date
                        onDateSelected(pickedDate.year, pickedDate.month.number, pickedDate.day)
                    } else {
                        onDismiss()
                    }
                },
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onTimeSelected: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AthenaGlassTheme.colors
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = true,
    )

    GlassFloatingDialog(onDismissRequest = onDismiss) {
        Text(
            text = "Tijdstip kiezen",
            color = colors.titleText,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TimePicker(
                state = timePickerState,
                colors = TimePickerDefaults.colors(
                    clockDialColor = colors.subcardBg,
                    selectorColor = colors.cyanBright,
                    containerColor = colors.cardBg,
                    clockDialSelectedContentColor = colors.onPrimary,
                    clockDialUnselectedContentColor = colors.titleText,
                    timeSelectorSelectedContainerColor = colors.tileRecentBg,
                    timeSelectorUnselectedContainerColor = colors.subcardBg,
                    timeSelectorSelectedContentColor = colors.cyanBright,
                    timeSelectorUnselectedContentColor = colors.titleText,
                ),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        GlassDivider()
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassOutlinedButton(
                text = "Annuleren",
                onClick = onDismiss,
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            GlassPrimaryButton(
                text = "Bevestigen",
                onClick = { onTimeSelected(timePickerState.hour, timePickerState.minute) },
                minHeight = GlassDimensions.MinTouchTarget,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}
