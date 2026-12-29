package be.npmiddenkust.athena.feature.observations.editor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import be.npmiddenkust.athena.UtmUtil
import be.npmiddenkust.athena.data.FieldSurveyVisitRepository
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.data.WeatherService
import be.npmiddenkust.athena.feature.observations.manager.ObservationBehaviorCodes
import be.npmiddenkust.athena.feature.observations.manager.ObservationManagerHelpers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

data class EditorLinkablePartner(
    val id: String,
    val label: String,
)

@OptIn(ExperimentalTime::class)
@Stable
class ManualObservationEditorState(
    val observation: ObservationEntity,
    val title: String,
    val stationUtmCode: String,
    val currentSurveyDate: String,
    val existingRoundDatesByRound: Map<Int, List<String>>,
    recentVisitObservations: List<ObservationEntity>,
    val hasPickLocationAction: Boolean,
    val hasMultiSimultaneousAction: Boolean,
    val isProtocolObservation: Boolean = false,
    val hasExplicitTargetPin: Boolean = observation.hasCoordinates,
    private val scope: CoroutineScope,
) {
    val protocolMetaText: String? = observation.triggerPhase.takeIf(String::isNotBlank)?.let { phase ->
        val label = ObservationBehaviorCodes.formatTriggerPhaseLabel(phase)
        if (observation.responseLatencySeconds >= 0) {
            "Protocol: $label (${observation.responseLatencySeconds}s)"
        } else {
            "Protocol: $label"
        }
    }

    val linkablePartners: List<EditorLinkablePartner> = recentVisitObservations
        .filter { it.id != observation.id }
        .distinctBy { it.id }
        .map { other ->
            EditorLinkablePartner(
                id = other.id,
                label = "Simultaan met ${other.observationCode.ifBlank { "?" }}",
            )
        }

    private val initialBehaviorCode: String = when {
        ObservationBehaviorCodes.behaviorOptions.any { it.code == observation.behaviorType } -> observation.behaviorType
        observation.observationType.equals("Zicht", ignoreCase = true) -> ObservationBehaviorCodes.SIGHT
        else -> ObservationBehaviorCodes.TERRITORIAL_CALL
    }

    var observationCode by mutableStateOf(observation.observationCode)
    var selectedRound by mutableIntStateOf(observation.roundNumber.takeIf { it in 1..3 } ?: 0)
    var roundError by mutableStateOf<String?>(null)
    var timeText by mutableStateOf(observation.observationTime)

    private val initialSpeciesMatch = ObservationBehaviorCodes.presetSpecies.firstOrNull {
        it.equals(observation.species.trim(), ignoreCase = true)
    }
    var selectedSpeciesChip by mutableStateOf(
        when {
            observation.species.isBlank() -> ObservationBehaviorCodes.presetSpecies.first()
            initialSpeciesMatch != null -> initialSpeciesMatch
            else -> ObservationBehaviorCodes.SPECIES_OTHER_KEY
        },
    )
    var customSpecies by mutableStateOf(
        if (initialSpeciesMatch == null && observation.species.isNotBlank()) observation.species.trim() else "",
    )

    var behaviorCode by mutableStateOf(initialBehaviorCode)

    var selectedPartnerIds by mutableStateOf(
        if (observation.simultaneousGroupId.isNotBlank()) {
            recentVisitObservations
                .filter { it.id != observation.id && it.simultaneousGroupId == observation.simultaneousGroupId }
                .map { it.id }
                .toSet()
        } else {
            emptySet()
        },
    )

    var individualCount by mutableIntStateOf(
        if (hasMultiSimultaneousAction &&
            observation.simultaneous &&
            selectedPartnerIds.isEmpty() &&
            observation.individualCount < 2
        ) {
            2
        } else {
            observation.individualCount.coerceIn(1, ObservationBehaviorCodes.MAX_INDIVIDUAL_COUNT)
        },
    )
    private var userTouchedCount: Boolean = false
    var multiSimultaneousSplitEnabled by mutableStateOf(true)
    var pinAllExemplarsFromFirst by mutableStateOf(!hasExplicitTargetPin || !observation.hasCoordinates)

    var isSimultaneous by mutableStateOf(
        observation.simultaneous || individualCount > 1 || selectedPartnerIds.isNotEmpty(),
    )

    var directionAndDistance by mutableStateOf(observation.directionAndDistance)
    var notes by mutableStateOf(observation.notes)

    // Weer
    var temperatureC by mutableStateOf(observation.temperatureC)
    var precipitation by mutableStateOf(observation.precipitation)
    var cloudCover by mutableStateOf(observation.cloudCover)
    var moonPhase by mutableStateOf(observation.moonPhase)
    var wind by mutableStateOf(observation.wind)
    var fetchedWindBeaufort: Int? = observation.windBeaufort.takeIf { it >= 0 }
    var fetchedWindSpeedMs: Double? = observation.windSpeedMs.takeIf { it >= 0.0 }
    var weatherStatus by mutableStateOf<String?>(null)
    var isWeatherStatusError by mutableStateOf(false)
    var isFetchingWeather by mutableStateOf(false)
    var weatherWarning by mutableStateOf<String?>(
        if (observation.windBeaufort > 2) {
            "Let op telomstandigheden: Wind ${observation.windBeaufort} Bft (max. 2 Bft aanbevolen)"
        } else {
            null
        },
    )

    // Locatie
    var hasCoordinates by mutableStateOf(observation.hasCoordinates)
    var latText by mutableStateOf(observation.latitude.takeIf { observation.hasCoordinates }?.toString().orEmpty())
    var lonText by mutableStateOf(observation.longitude.takeIf { observation.hasCoordinates }?.toString().orEmpty())

    // Status
    var saveStatus by mutableStateOf<String?>(null)
    var isSaving by mutableStateOf(false)

    private var activeWeatherJob: Job? = null

    val roundProtocolWarning: String?
        get() {
            if (selectedRound !in 1..3) return null
            val otherDates = FieldSurveyVisitRepository.formatOtherNightDates(
                roundNumber = selectedRound,
                utmCode = stationUtmCode,
                currentSurveyDate = currentSurveyDate,
                existingRoundDates = existingRoundDatesByRound,
            ) ?: return null
            return "Let op: in UTM-hok $stationUtmCode is Ronde $selectedRound al geregistreerd op een andere avond ($otherDates). Controleer of de juiste telronde is gekozen."
        }

    val minCountForSimultaneousStepper: Int
        get() = if (hasMultiSimultaneousAction && selectedPartnerIds.isEmpty()) 2 else 1

    val isMultiSimultaneousAvailable: Boolean
        get() = hasMultiSimultaneousAction && isSimultaneous && individualCount >= 2

    val shouldPinFromFirstExemplar: Boolean
        get() = !hasCoordinates || pinAllExemplarsFromFirst

    val positiveButtonLabel: String
        get() = when {
            isMultiSimultaneousAvailable && multiSimultaneousSplitEnabled -> {
                if (shouldPinFromFirstExemplar) {
                    "Bevestigen & prik 1/$individualCount op Veldkaart"
                } else {
                    "Bevestigen & prik 2/$individualCount op Veldkaart"
                }
            }
            isProtocolObservation -> "Bevestigen & terug naar protocol"
            else -> "Bevestigen & opslaan"
        }

    fun selectRound(round: Int) {
        selectedRound = round
        roundError = null
    }

    fun selectBehavior(code: String) {
        behaviorCode = code
        if (code == ObservationBehaviorCodes.DUET_PAIR && !userTouchedCount && individualCount == 1) {
            setCount(2, fromUser = false)
        }
    }

    fun toggleSimultaneous(checked: Boolean) {
        isSimultaneous = checked
        if (checked) {
            if (hasMultiSimultaneousAction) {
                if (individualCount < 2 && selectedPartnerIds.isEmpty()) {
                    individualCount = 2
                }
                multiSimultaneousSplitEnabled = true
            }
        } else {
            selectedPartnerIds = emptySet()
            if (hasMultiSimultaneousAction) {
                individualCount = 1
            }
        }
    }

    fun setCount(newCount: Int, fromUser: Boolean) {
        individualCount = newCount.coerceIn(1, ObservationBehaviorCodes.MAX_INDIVIDUAL_COUNT)
        if (fromUser) userTouchedCount = true
        if (individualCount > 1) {
            isSimultaneous = true
            multiSimultaneousSplitEnabled = true
        }
    }

    fun togglePartner(partnerId: String) {
        val next = if (partnerId in selectedPartnerIds) selectedPartnerIds - partnerId else selectedPartnerIds + partnerId
        selectedPartnerIds = next
        if (next.isNotEmpty()) {
            isSimultaneous = true
        } else if (isSimultaneous && hasMultiSimultaneousAction && individualCount < 2) {
            individualCount = 2
        }
    }

    /**
     * Start niet-blokkerend YR.no-weer ophalen (automatisch bij openen of handmatig via knop).
     * Bij ontbrekende GPS-/kaartlocatie wordt een duidelijke foutmelding getoond (commit e5e0645).
     */
    fun fetchWeather(overwriteExisting: Boolean) {
        val coords = resolveWeatherCoordinates()
        if (coords == null) {
            isWeatherStatusError = true
            weatherStatus = "Geen GPS- of kaartlocatie beschikbaar om het actuele weer op te halen."
            return
        }
        activeWeatherJob?.cancel()
        isFetchingWeather = true
        isWeatherStatusError = false
        weatherStatus = "Actueel weer ophalen via YR.no…"
        activeWeatherJob = scope.launch {
            try {
                val weather = WeatherService.fetchSuspend(coords.first, coords.second)
                if (overwriteExisting || temperatureC.isBlank()) temperatureC = weather.temperatureC
                if (overwriteExisting || precipitation.isBlank()) precipitation = weather.precipitation
                if (overwriteExisting || cloudCover.isBlank()) cloudCover = weather.cloudCover
                if (overwriteExisting || moonPhase.isBlank()) moonPhase = weather.moonPhase
                if (overwriteExisting || wind.isBlank()) wind = weather.wind
                weather.windBeaufort?.let { fetchedWindBeaufort = it }
                weather.windSpeedMs?.let { fetchedWindSpeedMs = it }
                isWeatherStatusError = false
                weatherStatus = "Weer ingevuld via YR.no; controleer de waarden."
                if (!weather.isSuitableForOwlSurvey && !weather.unsuitableReason.isNullOrBlank()) {
                    weatherWarning = "Let op telomstandigheden: ${weather.unsuitableReason}"
                } else if (overwriteExisting) {
                    weatherWarning = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                isWeatherStatusError = true
                weatherStatus = "Weer niet opgehaald; vul dit handmatig in."
            } finally {
                isFetchingWeather = false
            }
        }
    }

    /**
     * Wacht tot maximaal 4 seconden op een lopende automatische weer-fetch voordat wordt opgeslagen
     * (commit e5e0645).
     */
    suspend fun awaitInFlightWeatherBeforeSave() {
        val job = activeWeatherJob
        if (job != null && job.isActive) {
            withTimeoutOrNull(4_000L) {
                job.join()
            }
        }
    }

    fun applyFieldsToObservation(requireRound: Boolean): Boolean {
        saveStatus = null
        if (requireRound && selectedRound !in 1..3) {
            roundError = "Kies eerst verplicht een telronde (Ronde 1, 2 of 3) voordat je bewaart."
            saveStatus = roundError
            return false
        }
        val enteredTime = timeText.trim()
        if (!enteredTime.matches(Regex("\\d{1,2}:\\d{2}"))) {
            saveStatus = "Voer een geldig tijdstip in (uu:mm)."
            return false
        }
        val timeParts = enteredTime.split(":")
        val hour = timeParts[0].toIntOrNull()
        val minute = timeParts[1].toIntOrNull()
        if (hour == null || minute == null || hour !in 0..23 || minute !in 0..59) {
            saveStatus = "Voer een geldig tijdstip in (00:00–23:59)."
            return false
        }
        val resolvedSpecies = if (selectedSpeciesChip == ObservationBehaviorCodes.SPECIES_OTHER_KEY) {
            customSpecies.trim()
        } else {
            selectedSpeciesChip
        }
        if (resolvedSpecies.isBlank()) {
            saveStatus = "Vul een soortnaam in."
            return false
        }

        var enteredLat: Double? = null
        var enteredLon: Double? = null
        var cell: UtmUtil.Cell? = null
        if (hasCoordinates) {
            enteredLat = ObservationManagerHelpers.parseCoordinate(latText)
            enteredLon = ObservationManagerHelpers.parseCoordinate(lonText)
            if (enteredLat == null || enteredLon == null || !ObservationGeometryHelper.isValidCoordinate(enteredLat, enteredLon)) {
                saveStatus = "Voer geldige breedte- en lengtegraad in"
                return false
            }
            cell = UtmUtil.cellFor(enteredLat, enteredLon)
            if (cell == null) {
                saveStatus = "Voer geldige breedte- en lengtegraad in"
                return false
            }
        }

        val locationChanged = observation.hasCoordinates != hasCoordinates ||
            (hasCoordinates && (observation.latitude != enteredLat || observation.longitude != enteredLon))
        val selectedBehaviorOption = ObservationBehaviorCodes.behaviorOptions.firstOrNull { it.code == behaviorCode }
            ?: ObservationBehaviorCodes.behaviorOptions.first()

        observation.observationCode = observationCode.trim()
        observation.roundNumber = selectedRound
        observation.observationTime = enteredTime
        observation.species = resolvedSpecies
        observation.behaviorType = selectedBehaviorOption.code
        if (observation.observationType != "Beide" || selectedBehaviorOption.code != initialBehaviorCode) {
            observation.observationType = selectedBehaviorOption.observationType
        }
        observation.individualCount = individualCount
        val linkedIds = selectedPartnerIds.toList()
        observation.simultaneous = isSimultaneous || linkedIds.isNotEmpty()
        if (linkablePartners.isNotEmpty() && linkedIds.isEmpty()) {
            observation.simultaneousGroupId = ""
        }
        observation.directionAndDistance = directionAndDistance.trim()
        observation.notes = notes.trim()
        observation.temperatureC = temperatureC.trim()
        observation.precipitation = precipitation.trim()
        observation.cloudCover = cloudCover.trim()
        observation.moonPhase = moonPhase.trim()
        observation.wind = wind.trim()
        fetchedWindBeaufort?.let { observation.windBeaufort = it }
        fetchedWindSpeedMs?.let { observation.windSpeedMs = it }
        observation.hasCoordinates = hasCoordinates
        if (hasCoordinates) {
            observation.latitude = enteredLat!!
            observation.longitude = enteredLon!!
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
        if (locationChanged) {
            observation.coordinateSource = "EDITED"
        }
        observation.observedAtMillis = updateEpochTime(observation.observedAtMillis, hour, minute)
        return true
    }

    private fun resolveWeatherCoordinates(): Pair<Double, Double>? {
        if (observation.hasObserverCoordinates &&
            ObservationGeometryHelper.isValidCoordinate(observation.observerLatitude, observation.observerLongitude)
        ) {
            return observation.observerLatitude to observation.observerLongitude
        }
        if (hasCoordinates) {
            val lat = ObservationManagerHelpers.parseCoordinate(latText)
            val lon = ObservationManagerHelpers.parseCoordinate(lonText)
            if (lat != null && lon != null && ObservationGeometryHelper.isValidCoordinate(lat, lon)) {
                return lat to lon
            }
        }
        if (observation.hasCoordinates &&
            ObservationGeometryHelper.isValidCoordinate(observation.latitude, observation.longitude)
        ) {
            return observation.latitude to observation.longitude
        }
        return null
    }

    private fun updateEpochTime(timestamp: Long, hour: Int, minute: Int): Long {
        val zone = TimeZone.currentSystemDefault()
        val baseMillis = timestamp.takeIf { it > 0L } ?: Clock.System.now().toEpochMilliseconds()
        val date = Instant.fromEpochMilliseconds(baseMillis).toLocalDateTime(zone).date
        return LocalDateTime(date, LocalTime(hour, minute, 0, 0))
            .toInstant(zone)
            .toEpochMilliseconds()
    }
}
