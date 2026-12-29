package be.npmiddenkust.athena.feature.observations.manager

import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.FieldSurveyVisitRepository
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyNightClock
import kotlin.math.abs

internal sealed interface ValidationResult<out T> {
    data class Valid<T>(val value: T) : ValidationResult<T>
    data class Invalid(
        val updatedState: ObservationManagerUiState,
        val toastMessage: String? = null,
    ) : ValidationResult<Nothing>
}

internal data class ValidatedObservationSave(
    val edited: ObservationEntity,
    val linkedIds: List<String>,
)

internal object ObservationManagerValidator {

    fun validateCommonWindAndRound(
        state: ObservationManagerUiState,
    ): ValidationResult<Pair<Int, Double>> {
        val windBeaufort = state.windBeaufortText.trim().let { raw ->
            if (raw.isEmpty()) -1
            else raw.toIntOrNull()?.takeIf { it in 0..12 } ?: return ValidationResult.Invalid(
                state.copy(windBeaufortError = "Windkracht moet tussen 0 en 12 Beaufort liggen."),
            )
        }
        val windSpeedMs = state.windSpeedText.trim().let { raw ->
            if (raw.isEmpty()) -1.0
            else raw.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
                ?: return ValidationResult.Invalid(
                    state.copy(windSpeedError = "Windsnelheid (m/s) moet een geldig getal ≥ 0 zijn."),
                )
        }
        if (state.selectedRound !in 1..3) {
            val msg = "Kies eerst verplicht een telronde (Ronde 1, 2 of 3) voordat je bewaart."
            return ValidationResult.Invalid(
                updatedState = state.copy(roundStatusOk = false, roundStatusHint = msg),
                toastMessage = msg,
            )
        }
        return ValidationResult.Valid(windBeaufort to windSpeedMs)
    }

    fun validateObservation(
        state: ObservationManagerUiState,
        original: ObservationEntity,
        windBeaufort: Int,
        windSpeedMs: Double,
    ): ValidationResult<ValidatedObservationSave> {
        val species = resolveSelectedSpecies(state)
        if (species.isBlank()) {
            return ValidationResult.Invalid(state.copy(customSpeciesError = "Vul een soortnaam in."))
        }
        val latency = state.responseLatencyText.trim().let { raw ->
            if (raw.isEmpty()) -1
            else raw.toIntOrNull()?.takeIf { it >= 0 } ?: return ValidationResult.Invalid(
                state.copy(responseLatencyError = "Voer een geldig aantal seconden in (0 of hoger)."),
            )
        }
        var targetLat = 0.0
        var targetLon = 0.0
        if (state.hasTargetLocation) {
            val lat = ObservationManagerHelpers.parseCoordinate(state.owlLatText)
            val lon = ObservationManagerHelpers.parseCoordinate(state.owlLonText)
            if (lat == null || lon == null || !ObservationGeometryHelper.isValidCoordinate(lat, lon)) {
                return ValidationResult.Invalid(
                    state.copy(isManualOwlCoordsExpanded = true, owlCoordError = "Voer geldige breedte- en lengtegraad in"),
                )
            }
            targetLat = lat
            targetLon = lon
        }
        val rawStLat = state.stationLatText.trim()
        val rawStLon = state.stationLonText.trim()
        var hasStationCoords = false
        var stationLat = 0.0
        var stationLon = 0.0
        if (rawStLat.isNotEmpty() || rawStLon.isNotEmpty()) {
            val lat = ObservationManagerHelpers.parseCoordinate(rawStLat)
            val lon = ObservationManagerHelpers.parseCoordinate(rawStLon)
            if (lat == null || lon == null || !ObservationGeometryHelper.isValidCoordinate(lat, lon)) {
                return ValidationResult.Invalid(
                    state.copy(
                        isManualStationCoordsExpanded = true,
                        stationCoordError = "Voer zowel geldige breedte- als lengtegraad voor de standplaats in.",
                    ),
                )
            }
            hasStationCoords = true
            stationLat = lat
            stationLon = lon
        }

        val behaviorOption = ObservationBehaviorCodes.behaviorOptions.firstOrNull { it.code == state.behaviorCode }
            ?: ObservationBehaviorCodes.behaviorOptions.first()
        val observedMillis = ObservationManagerHelpers.toEpochMillis(state.year, state.month, state.day, state.hour, state.minute)
        val edited = ObservationManagerHelpers.cloneObservation(original).apply {
            observationCode = state.observationCode.trim().ifBlank { original.observationCode }
            observedAtMillis = observedMillis
            observationTime = ObservationManagerHelpers.formatTime(state.hour, state.minute)
            roundNumber = state.selectedRound
            this.species = species
            individualCount = state.individualCount
            behaviorType = behaviorOption.code
            observationType = behaviorOption.observationType
            triggerPhase = state.triggerPhaseCode
            responseLatencySeconds = latency
            simultaneous = state.isSimultaneousChecked
            temperatureC = state.temperatureC.trim()
            precipitation = state.precipitation.trim()
            cloudCover = state.cloudCover.trim()
            moonPhase = state.moonPhase.trim()
            wind = state.wind.trim()
            this.windBeaufort = windBeaufort
            this.windSpeedMs = windSpeedMs
            notes = state.notes.trim()
        }

        val stationChanged = hasStationCoords && (
            !original.hasObserverCoordinates ||
                abs(original.observerLatitude - stationLat) > ObservationManagerHelpers.COORD_EPSILON ||
                abs(original.observerLongitude - stationLon) > ObservationManagerHelpers.COORD_EPSILON
            )
        if (hasStationCoords) {
            if (stationChanged) ObservationGeometryHelper.applyObserverLocation(edited, stationLat, stationLon)
        } else {
            edited.hasObserverCoordinates = false
            edited.observerLatitude = 0.0
            edited.observerLongitude = 0.0
        }

        if (state.hasTargetLocation) {
            val targetCoordsChanged = !original.hasCoordinates ||
                abs(original.latitude - targetLat) > ObservationManagerHelpers.COORD_EPSILON ||
                abs(original.longitude - targetLon) > ObservationManagerHelpers.COORD_EPSILON
            if (targetCoordsChanged || stationChanged) {
                val source = if (targetCoordsChanged) ObservationGeometryHelper.SOURCE_MANUAL_MAP
                else original.coordinateSource.ifBlank { ObservationGeometryHelper.SOURCE_MANUAL_MAP }
                ObservationGeometryHelper.applyTargetLocation(edited, targetLat, targetLon, source)
            }
        } else if (original.hasCoordinates) {
            ObservationGeometryHelper.clearTargetLocation(edited)
        }

        val linkedIds = if (edited.simultaneous) {
            state.simultaneousPartners.filter { it.isSelected }.map { it.id }
        } else {
            emptyList()
        }
        return ValidationResult.Valid(ValidatedObservationSave(edited, linkedIds))
    }

    fun validateStationVisit(
        state: ObservationManagerUiState,
        original: StationVisitEntity,
        windBeaufort: Int,
        windSpeedMs: Double,
    ): ValidationResult<StationVisitEntity> {
        val playbackSeconds = state.playbackDurationText.trim().let { raw ->
            if (raw.isEmpty()) 0
            else raw.toIntOrNull()?.takeIf { it >= 0 } ?: return ValidationResult.Invalid(
                state.copy(playbackDurationError = "Voer een geldige afspeelduur in seconden in (0 of hoger)."),
            )
        }
        val rawStLat = state.stationLatText.trim()
        val rawStLon = state.stationLonText.trim()
        var hasStationCoords = false
        var stationLat = original.latitude
        var stationLon = original.longitude
        if (rawStLat.isNotEmpty() || rawStLon.isNotEmpty()) {
            val lat = ObservationManagerHelpers.parseCoordinate(rawStLat)
            val lon = ObservationManagerHelpers.parseCoordinate(rawStLon)
            if (lat == null || lon == null || !ObservationGeometryHelper.isValidCoordinate(lat, lon)) {
                return ValidationResult.Invalid(
                    state.copy(
                        isManualStationCoordsExpanded = true,
                        stationCoordError = "Voer zowel geldige breedte- als lengtegraad voor de standplaats in.",
                    ),
                )
            }
            hasStationCoords = true
            stationLat = lat
            stationLon = lon
        }

        val startedMillis = ObservationManagerHelpers.toEpochMillis(state.year, state.month, state.day, state.hour, state.minute)
        val edited = ObservationManagerHelpers.cloneStationVisit(original).apply {
            outcome = state.stationOutcomeCode.ifBlank { original.outcome.ifBlank { StationVisitEntity.OUTCOME_NO_RESPONSE } }
            playbackDurationSeconds = playbackSeconds
            startedAtMillis = startedMillis
            if (original.endedAtMillis > 0L && original.startedAtMillis > 0L) {
                endedAtMillis = maxOf(startedMillis, original.endedAtMillis + (startedMillis - original.startedAtMillis))
            }
            surveyDate = SurveyNightClock.surveyNightDate(startedMillis)
            surveyYear = SurveyNightClock.surveyNightYear(startedMillis)
            roundNumber = state.selectedRound.coerceIn(1, 3)
            if (hasStationCoords) {
                latitude = stationLat
                longitude = stationLon
                UtmUtil.cellFor(stationLat, stationLon)?.let { cell ->
                    utmCode = cell.hok
                    quadrant = cell.kwadrant
                }
            }
            temperatureC = state.temperatureC.trim()
            precipitation = state.precipitation.trim()
            cloudCover = state.cloudCover.trim()
            moonPhase = state.moonPhase.trim()
            wind = state.wind.trim()
            this.windBeaufort = windBeaufort
            this.windSpeedMs = windSpeedMs
            notes = state.notes.trim()
        }
        return ValidationResult.Valid(edited)
    }

    fun recomputeDerived(
        state: ObservationManagerUiState,
        loadedObservation: ObservationEntity?,
        loadedStationVisit: StationVisitEntity?,
        existingRoundDatesByRound: Map<Int, List<String>>,
    ): ObservationManagerUiState {
        val epochMillis = ObservationManagerHelpers.toEpochMillis(state.year, state.month, state.day, state.hour, state.minute)
        val surveyDate = SurveyNightClock.surveyNightDate(epochMillis)
        val utm = activeUtmCode(state, loadedObservation, loadedStationVisit)
        val otherDates = FieldSurveyVisitRepository.formatOtherNightDates(
            roundNumber = state.selectedRound,
            utmCode = utm,
            currentSurveyDate = surveyDate,
            existingRoundDates = existingRoundDatesByRound,
        )
        val roundWarning = if (state.selectedRound in 1..3 && otherDates != null) {
            "Let op: in UTM-hok $utm is Ronde ${state.selectedRound} al geregistreerd op een andere avond ($otherDates). Controleer of de juiste telronde is gekozen."
        } else null

        val subtitle = when (state.mode) {
            ObservationRecordMode.OBSERVATION -> {
                val code = state.observationCode.trim().ifBlank { loadedObservation?.observationCode.orEmpty().ifBlank { "?" } }
                val species = resolveSelectedSpecies(state).ifBlank { "Steenuil" }
                "Ex. $code · $species"
            }
            ObservationRecordMode.STATION_VISIT -> {
                val utmLabel = utm.ifBlank { loadedStationVisit?.utmCode.orEmpty().ifBlank { "Onbekend hok" } }
                "Standplaats · UTM $utmLabel"
            }
        }
        val badge = buildList {
            if (state.selectedRound in 1..3) add("Ronde ${state.selectedRound}")
            if (state.mode == ObservationRecordMode.OBSERVATION && state.isSimultaneousChecked) add("Simultaan")
        }.joinToString(" · ")

        return state.copy(
            headerSubtitle = subtitle,
            headerBadgeText = badge,
            formattedDateButton = "Datum: ${ObservationManagerHelpers.formatDate(state.year, state.month, state.day)}",
            formattedTimeButton = "Tijd: ${ObservationManagerHelpers.formatTime(state.hour, state.minute)}",
            roundStatusOk = state.selectedRound in 1..3,
            roundStatusHint = if (state.selectedRound in 1..3) "Ronde ${state.selectedRound} geselecteerd" else "Kies eerst een telronde (Ronde 1, 2 of 3)",
            roundProtocolWarning = roundWarning,
            owlLocationSummary = ObservationManagerHelpers.buildOwlLocationSummary(
                state.hasTargetLocation, state.owlLatText, state.owlLonText,
                state.stationLatText, state.stationLonText, loadedObservation,
            ),
            stationLocationSummary = ObservationManagerHelpers.buildStationLocationSummary(
                state.mode, state.stationLatText, state.stationLonText, loadedObservation, loadedStationVisit,
            ),
        )
    }

    fun activeUtmCode(
        state: ObservationManagerUiState,
        loadedObservation: ObservationEntity?,
        loadedStationVisit: StationVisitEntity?,
    ): String {
        val lat = ObservationManagerHelpers.parseCoordinate(state.stationLatText)
        val lon = ObservationManagerHelpers.parseCoordinate(state.stationLonText)
        val cell = if (lat != null && lon != null && ObservationGeometryHelper.isValidCoordinate(lat, lon)) {
            UtmUtil.cellFor(lat, lon)
        } else null
        return when (state.mode) {
            ObservationRecordMode.OBSERVATION -> cell?.hok ?: loadedObservation?.stationUtmCode?.takeIf(String::isNotBlank) ?: loadedObservation?.utmCode.orEmpty()
            ObservationRecordMode.STATION_VISIT -> cell?.hok ?: loadedStationVisit?.utmCode.orEmpty()
        }
    }

    private fun resolveSelectedSpecies(state: ObservationManagerUiState): String =
        if (state.selectedSpeciesChip == ObservationBehaviorCodes.SPECIES_OTHER_KEY) state.customSpecies.trim()
        else state.selectedSpeciesChip
}
