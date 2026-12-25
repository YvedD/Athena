package be.npmiddenkust.athena

import android.content.Context
import android.text.InputType
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.WeatherService
import java.util.Calendar

internal object ObservationEditorDialog {
    fun show(
        context: Context,
        observation: ObservationEntity,
        onSave: (ObservationEntity, (Result<Unit>) -> Unit) -> Unit,
        title: String = "Waarneming bewerken",
        onPickLocation: (() -> Unit)? = null,
        fetchWeatherAutomatically: Boolean = false,
        allowRoundSelection: Boolean = false
    ) {
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 8)
        }
        fun field(hint: String, value: String, inputType: Int = InputType.TYPE_CLASS_TEXT) =
            EditText(context).apply {
                this.hint = hint
                setText(value)
                this.inputType = inputType
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }.also(content::addView)

        val code = field("Waarnemingscode", observation.observationCode)
        val roundGroup = if (allowRoundSelection) {
            content.addView(TextView(context).apply { text = "Ronde van dit UTM-hok" })
            RadioGroup(context).apply {
                orientation = RadioGroup.HORIZONTAL
                val buttons = (1..3).map { round ->
                    RadioButton(context).apply {
                        id = ViewGroup.generateViewId()
                        text = "Ronde $round"
                        tag = round
                    }.also(::addView)
                }
                check(buttons.first { it.tag == observation.roundNumber.coerceIn(1, 3) }.id)
            }
                .also(content::addView)
        } else {
            content.addView(TextView(context).apply {
                text = "Ronde ${observation.roundNumber}"
            })
            null
        }
        val time = field(
            "Tijdstip (uu:mm)",
            observation.observationTime,
            InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME
        )
        val species = field("Soort", observation.species)
        val direction = field("Richting en afstand", observation.directionAndDistance)
        val notes = field("Opmerkingen", observation.notes, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        val temperature = field("Temperatuur (°C)", observation.temperatureC)
        val precipitation = field("Neerslag", observation.precipitation)
        val cloudCover = field("Bewolking", observation.cloudCover)
        val moonPhase = field("Maan", observation.moonPhase)
        val wind = field("Wind", observation.wind)
        content.addView(TextView(context).apply { text = "Weersomstandigheden (YR.no; controleer en pas aan)" })
        val weatherStatus = TextView(context).apply {
            text = ""
            content.addView(this)
        }
        val pickLocationButton = onPickLocation?.let {
            Button(context).apply {
                text = "Waarnemingslocatie op kaart kiezen"
            }.also(content::addView)
        }
        val hasCoordinates = CheckBox(context).apply {
            text = "Kaartlocatie aanwezig"
            isChecked = observation.hasCoordinates
        }
        content.addView(hasCoordinates)
        val coordinateInputType = InputType.TYPE_CLASS_NUMBER or
            InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
        val latitude = field(
            "Breedtegraad",
            observation.latitude.takeIf { observation.hasCoordinates }?.toString().orEmpty(),
            coordinateInputType
        )
        val longitude = field(
            "Lengtegraad",
            observation.longitude.takeIf { observation.hasCoordinates }?.toString().orEmpty(),
            coordinateInputType
        )
        val typeGroup = RadioGroup(context).apply { orientation = RadioGroup.HORIZONTAL }
        val typeButtons = mapOf(
            "Roepend" to RadioButton(context).apply { id = ViewGroup.generateViewId(); text = "Roepend" },
            "Zicht" to RadioButton(context).apply { id = ViewGroup.generateViewId(); text = "Zicht" },
            "Beide" to RadioButton(context).apply { id = ViewGroup.generateViewId(); text = "Beide" }
        )
        typeButtons.values.forEach(typeGroup::addView)
        typeGroup.check(typeButtons[observation.observationType]?.id ?: typeButtons.getValue("Roepend").id)
        content.addView(TextView(context).apply { text = "Type waarneming" })
        content.addView(typeGroup)
        val simultaneous = CheckBox(context).apply {
            text = "Simultaan"
            isChecked = observation.simultaneous
        }
        content.addView(simultaneous)
        val saveStatus = TextView(context)
        content.addView(saveStatus)
        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setView(ScrollView(context).apply { addView(content) })
            .setNegativeButton("Annuleren", null)
            .setPositiveButton("Opslaan", null)
            .create()
        var saveProgress: AlertDialog? = null
        var weatherProgress: AlertDialog? = null
        dialog.setOnDismissListener {
            saveProgress?.dismiss()
            weatherProgress?.dismiss()
        }
        fun applyFieldsToObservation(): Boolean {
            val enteredTime = time.text.toString().trim()
            if (!Regex("(?:[01]\\d|2[0-3]):[0-5]\\d").matches(enteredTime)) {
                time.error = "Gebruik uu:mm"
                return false
            }
            val enteredLatitude = if (hasCoordinates.isChecked) {
                parseCoordinate(latitude.text.toString())
            } else {
                null
            }
            val enteredLongitude = if (hasCoordinates.isChecked) {
                parseCoordinate(longitude.text.toString())
            } else {
                null
            }
            val cell = if (enteredLatitude != null && enteredLongitude != null &&
                enteredLatitude.isFinite() && enteredLongitude.isFinite() &&
                enteredLatitude in -90.0..90.0 && enteredLongitude in -180.0..180.0
            ) {
                UtmUtil.cellFor(enteredLatitude, enteredLongitude)
            } else {
                null
            }
            if (hasCoordinates.isChecked && cell == null) {
                latitude.error = "Voer geldige breedte- en lengtegraad in"
                longitude.error = " "
                return false
            }
            val locationChanged = observation.hasCoordinates != hasCoordinates.isChecked ||
                (hasCoordinates.isChecked &&
                    (observation.latitude != enteredLatitude ||
                        observation.longitude != enteredLongitude))
            observation.observationCode = code.text.toString().trim()
            observation.roundNumber = roundGroup?.let { group ->
                (0 until group.childCount)
                    .map { group.getChildAt(it) as RadioButton }
                    .firstOrNull { it.id == group.checkedRadioButtonId }
                    ?.tag as? Int
            } ?: observation.roundNumber
            observation.observationTime = enteredTime
            observation.observationType = typeButtons.entries
                .firstOrNull { it.value.id == typeGroup.checkedRadioButtonId }?.key
                ?: observation.observationType
            observation.simultaneous = simultaneous.isChecked
            observation.species = species.text.toString().trim()
            observation.directionAndDistance = direction.text.toString().trim()
            observation.notes = notes.text.toString().trim()
            observation.temperatureC = temperature.text.toString().trim()
            observation.precipitation = precipitation.text.toString().trim()
            observation.cloudCover = cloudCover.text.toString().trim()
            observation.moonPhase = moonPhase.text.toString().trim()
            observation.wind = wind.text.toString().trim()
            observation.hasCoordinates = hasCoordinates.isChecked
            if (hasCoordinates.isChecked) {
                observation.latitude = enteredLatitude!!
                observation.longitude = enteredLongitude!!
                observation.utmCode = cell!!.hok
                observation.utmQuadrant = cell.kwadrant
                observation.mgrs = cell.mgrs
                observation.utmEasting = cell.easting
                observation.utmNorthing = cell.northing
            } else {
                observation.latitude = 0.0
                observation.longitude = 0.0
                observation.utmCode = ""
                observation.utmQuadrant = ""
                observation.mgrs = ""
                observation.utmEasting = 0.0
                observation.utmNorthing = 0.0
            }
            if (locationChanged) observation.coordinateSource = "EDITED"
            observation.observedAtMillis = updateTime(observation.observedAtMillis, enteredTime)
            return true
        }
        pickLocationButton?.setOnClickListener {
            if (!applyFieldsToObservation()) return@setOnClickListener
            dialog.dismiss()
            onPickLocation?.invoke()
        }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (!applyFieldsToObservation()) return@setOnClickListener
                val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                saveButton.isEnabled = false
                saveStatus.text = "Waarneming opslaan…"
                saveProgress = ProgressDialogHelper.show(context, "Waarneming opslaan…")
                onSave(observation) { result ->
                    if (!dialog.isShowing) {
                        saveProgress?.dismiss()
                        return@onSave
                    }
                    saveProgress?.dismiss()
                    saveProgress = null
                    result.fold(
                        onSuccess = { dialog.dismiss() },
                        onFailure = { error ->
                            if (error !is IllegalArgumentException) {
                                android.util.Log.e("ObservationEditorDialog", "Waarneming opslaan mislukt", error)
                            }
                            saveButton.isEnabled = true
                            saveStatus.text = error.message
                                ?.takeIf(String::isNotBlank)
                                ?: "Opslaan mislukt. Controleer de gegevens en probeer opnieuw."
                            Toast.makeText(context, saveStatus.text, Toast.LENGTH_LONG).show()
                        }
                    )
                }
            }
        }
        dialog.show()
        if (fetchWeatherAutomatically && observation.hasObserverCoordinates) {
            weatherStatus.text = "Weer ophalen bij YR.no…"
            weatherProgress = ProgressDialogHelper.show(context, "Weer ophalen bij YR.no…")
            WeatherService.fetch(observation.observerLatitude, observation.observerLongitude) { result ->
                weatherProgress?.dismiss()
                weatherProgress = null
                if (!dialog.isShowing) return@fetch
                result.fold(
                    onSuccess = { weather ->
                        if (temperature.text.isNullOrBlank()) temperature.setText(weather.temperatureC)
                        if (precipitation.text.isNullOrBlank()) precipitation.setText(weather.precipitation)
                        if (cloudCover.text.isNullOrBlank()) cloudCover.setText(weather.cloudCover)
                        if (moonPhase.text.isNullOrBlank()) moonPhase.setText(weather.moonPhase)
                        if (wind.text.isNullOrBlank()) wind.setText(weather.wind)
                        weatherStatus.text = "Weer ingevuld via YR.no; controleer de waarden."
                    },
                    onFailure = { error ->
                        android.util.Log.e("ObservationEditorDialog", "YR.no weersgegevens ophalen mislukt", error)
                        weatherStatus.text = "Weer niet opgehaald; vul dit handmatig in."
                    }
                )
            }
        }
    }

    private fun updateTime(timestamp: Long, time: String): Long {
        val (hour, minute) = time.split(":").map(String::toInt)
        return Calendar.getInstance().apply {
            timeInMillis = timestamp.takeIf { it > 0 } ?: System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun parseCoordinate(value: String): Double? =
        value.trim().replace(',', '.').toDoubleOrNull()
}
