package be.npmiddenkust.athena.feature.coordinator

import androidx.compose.runtime.Immutable
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.GeoMath
import be.npmiddenkust.athena.ProtocolConstants
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.feature.observations.manager.ObservationBehaviorCodes
import be.npmiddenkust.athena.map.AthenaMapScene
import be.npmiddenkust.athena.map.MapCameraSpec
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@Immutable
data class CoordinatorOverviewUiState(
    val isLoading: Boolean = true,
    val isCompletelyEmpty: Boolean = false,
    val summaryText: String = "Totaalkaart laden…",
    val activeLayerStyle: CoordinatorMapLayerStyle = CoordinatorMapLayerStyle.TOPO,
    val isFilterPanelExpanded: Boolean = false,
    val activeFilterCount: Int = 0,
    val yearOptions: List<YearOption> = listOf(YearOption(null, "Alle jaren")),
    val selectedYear: Int? = null,
    val observerOptions: List<ObserverOption> = listOf(ObserverOption(null, "Alle waarnemers")),
    val selectedObserverKey: String? = null,
    val selectedRound: Int? = null,
    val hasLocalOwnData: Boolean = false,
    val includeOwnSurveys: Boolean = true,
    val showStations: Boolean = true,
    val showArrows: Boolean = true,
    val popupSelection: PopupSelection? = null,
    val simultaneousPartnersByObsId: Map<String, List<SimultaneousPartnerInfo>> = emptyMap(),
    val mapScene: AthenaMapScene = AthenaMapScene(allowRotation = false),
    val camera: MapCameraSpec = MapCameraSpec(
        center = GeoCoordinate(
            CoordinatorOverviewPalette.DEFAULT_CENTER_LAT,
            CoordinatorOverviewPalette.DEFAULT_CENTER_LON,
        ),
        zoom = CoordinatorOverviewPalette.DEFAULT_ZOOM,
        requestId = 0L,
    ),
) {
    val selectedYearOption: YearOption
        get() = yearOptions.firstOrNull { it.year == selectedYear } ?: yearOptions.first()

    val selectedObserverOption: ObserverOption
        get() = observerOptions.firstOrNull { it.observerKey == selectedObserverKey } ?: observerOptions.first()

    val filterButtonLabel: String
        get() = if (activeFilterCount > 0) "Filters ($activeFilterCount)" else "Filters"
}

sealed interface CoordinatorOverviewUiEvent {
    data class ShowMessage(val message: String) : CoordinatorOverviewUiEvent
}

/**
 * Pure multiplatform tekst- en labelformatters voor de Coördinator-Totaalkaart en popup.
 */
internal object CoordinatorOverviewFormatters {

    fun formatSummary(state: RenderedOverviewState): String =
        "${state.countedBlockCount} hokken geteld • " +
            "${state.filteredObservationCount} waarnemingen (${state.totalIndividuals} ex.) • " +
            "${state.activeObserverCount} waarnemers"

    @OptIn(ExperimentalTime::class)
    fun formatDateDisplay(surveyDate: String, timestampMillis: Long): String {
        val trimmed = surveyDate.trim()
        if (trimmed.isNotEmpty()) {
            runCatching { LocalDate.parse(trimmed) }.getOrNull()?.let { date ->
                return formatDdMmYyyy(date.day, date.month.number, date.year)
            }
            return trimmed
        }
        if (timestampMillis > 0L) {
            return runCatching {
                val d = Instant.fromEpochMilliseconds(timestampMillis)
                    .toLocalDateTime(TimeZone.currentSystemDefault()).date
                formatDdMmYyyy(d.day, d.month.number, d.year)
            }.getOrDefault("")
        }
        return ""
    }

    fun resolveBehaviorDisplayLabel(behaviorType: String, observationType: String): String =
        when (behaviorType.uppercase()) {
            ObservationBehaviorCodes.TERRITORIAL_CALL -> "Territoriale roep"
            ObservationBehaviorCodes.DUET_PAIR -> "Duet / koppel"
            ObservationBehaviorCodes.ALARM_CONTACT -> "Alarm / contactroep"
            ObservationBehaviorCodes.SIGHT -> "Zichtwaarneming"
            else -> behaviorType.ifBlank { observationType }
        }

    fun resolveProtocolSummary(triggerPhase: String, latencySeconds: Int): String {
        val phaseLabel = when (triggerPhase.uppercase()) {
            ProtocolConstants.TRIGGER_PLAYBACK -> "Tijdens afspelen"
            ProtocolConstants.TRIGGER_SPONTANEOUS -> "Spontaan (vóór geluid)"
            ProtocolConstants.TRIGGER_SESSION_1 -> "Sessie 1"
            ProtocolConstants.TRIGGER_INTERVAL_1 -> "Pauze 1"
            ProtocolConstants.TRIGGER_SESSION_2 -> "Sessie 2"
            ProtocolConstants.TRIGGER_INTERVAL_2 -> "Pauze 2"
            ProtocolConstants.TRIGGER_SESSION_3 -> "Sessie 3"
            ProtocolConstants.TRIGGER_POST_LISTEN -> "Naluisteren (5 min)"
            else -> triggerPhase
        }
        return when {
            phaseLabel.isNotBlank() && latencySeconds >= 0 -> "$phaseLabel • na $latencySeconds s"
            phaseLabel.isNotBlank() -> phaseLabel
            latencySeconds >= 0 -> "$latencySeconds s"
            else -> ""
        }
    }

    fun resolveBearingSummary(obs: OverviewObservation): String {
        if (obs.directionAndDistance.isNotBlank()) return obs.directionAndDistance
        if (obs.hasDistance && obs.distanceMeters.isFinite() && obs.distanceMeters > 0.0) {
            return ObservationGeometryHelper.formatDirectionAndDistance(obs.headingDegrees, obs.distanceMeters)
        }
        if (obs.hasObserverCoordinates && obs.hasCoordinates) {
            val (dist, bearing) = GeoMath.distanceAndBearing(
                obs.observerLatitude,
                obs.observerLongitude,
                obs.latitude,
                obs.longitude,
            )
            if (dist >= 1.0) {
                return ObservationGeometryHelper.formatDirectionAndDistance(bearing, dist)
            }
        }
        return ""
    }

    fun buildWeatherSummary(obs: OverviewObservation): String {
        val parts = ArrayList<String>(5)
        if (obs.temperatureC.isNotBlank()) {
            val t = obs.temperatureC
            parts += if (t.contains("°")) t else "$t °C"
        }
        if (obs.windBeaufort >= 0) {
            val bft = "${obs.windBeaufort} Bft"
            parts += if (obs.wind.isNotBlank() && !obs.wind.contains("Bft", ignoreCase = true)) {
                "$bft (${obs.wind})"
            } else {
                bft
            }
        } else if (obs.wind.isNotBlank()) {
            parts += obs.wind
        }
        if (obs.cloudCover.isNotBlank()) parts += obs.cloudCover
        if (obs.precipitation.isNotBlank()) parts += obs.precipitation
        if (obs.moonPhase.isNotBlank()) parts += obs.moonPhase
        return parts.joinToString(" • ")
    }

    fun formatCoordPair(lat: Double, lon: Double): String =
        "${formatFixed5(lat)}, ${formatFixed5(lon)}"

    private fun formatFixed5(value: Double): String {
        if (!value.isFinite()) return "0.00000"
        val scaled = (value * 100_000.0).roundToLong()
        val neg = scaled < 0L
        val absScaled = abs(scaled)
        val whole = absScaled / 100_000L
        val frac = (absScaled % 100_000L).toString().padStart(5, '0')
        return if (neg) "-$whole.$frac" else "$whole.$frac"
    }

    private fun formatDdMmYyyy(day: Int, month: Int, year: Int): String =
        "${day.toString().padStart(2, '0')}/${month.toString().padStart(2, '0')}/${year.toString().padStart(4, '0')}"
}
