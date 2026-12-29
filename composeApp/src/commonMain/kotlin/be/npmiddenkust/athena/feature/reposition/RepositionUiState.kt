package be.npmiddenkust.athena.feature.reposition

import androidx.compose.runtime.Immutable
import be.npmiddenkust.athena.GeoCoordinate
import be.npmiddenkust.athena.data.ComputedSimultaneousEdge
import be.npmiddenkust.athena.designsystem.NightVisionMode
import be.npmiddenkust.athena.map.AthenaMapLayer
import be.npmiddenkust.athena.map.AthenaMapScene
import be.npmiddenkust.athena.map.MapCameraSpec
import be.npmiddenkust.athena.map.MapSubGridLineStyle
import be.npmiddenkust.athena.map.UtmGridRenderData

/**
 * Actieve dialoog bovenop het kaart-editorscherm.
 */
enum class RepositionDialogState {
    NONE,
    CONFIRM_SAVE,
    CONFIRM_DISCARD,
}

/**
 * Eenmalige gebeurtenissen vanuit [RepositionViewModel] naar de platform-host.
 */
sealed interface RepositionUiEvent {
    data object CloseCancelled : RepositionUiEvent
    data class SavedAndClose(val message: String) : RepositionUiEvent
    data class ShowErrorAndClose(val message: String) : RepositionUiEvent
    data class ShowMessage(val message: String) : RepositionUiEvent
}

/**
 * Onveranderlijke UI-toestand voor [RepositionMapScreen].
 */
@Immutable
data class RepositionUiState(
    val mode: RepositionMode = RepositionMode.OWLS,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isDataLoaded: Boolean = false,
    val baseMapLayer: RepositionBaseMapLayer = RepositionBaseMapLayer.SATELLITE,
    val isRedLightEnabled: Boolean = false,
    val owls: List<EditableOwl> = emptyList(),
    val selectedOwlId: String? = null,
    val originalStationPos: GeoCoordinate? = null,
    val currentStationPos: GeoCoordinate? = null,
    val liveSimultaneousEdges: List<ComputedSimultaneousEdge> = emptyList(),
    val utmGrid: UtmGridRenderData? = null,
    val subGridLineStyle: MapSubGridLineStyle = MapSubGridLineStyle.DASH_DOT,
    val camera: MapCameraSpec = MapCameraSpec(
        center = DEFAULT_REPOSITION_CENTER,
        zoom = 15.5,
        requestId = 1L,
    ),
    val dialogState: RepositionDialogState = RepositionDialogState.NONE,
    val confirmSummary: RepositionSummary? = null,
    val applyToAllStationRecords: Boolean = true,
) {
    val nightVisionMode: NightVisionMode
        get() = if (isRedLightEnabled) NightVisionMode.RED_LIGHT else NightVisionMode.DARK

    val effectiveMapLayer: AthenaMapLayer
        get() = when {
            baseMapLayer == RepositionBaseMapLayer.SATELLITE -> AthenaMapLayer.SATELLITE
            isRedLightEnabled -> AthenaMapLayer.RED_LIGHT
            baseMapLayer == RepositionBaseMapLayer.DARK -> AthenaMapLayer.DARK
            else -> AthenaMapLayer.TOPO
        }

    val isTopoChipSelected: Boolean
        get() = baseMapLayer == RepositionBaseMapLayer.TOPO && !isRedLightEnabled

    val isDarkChipSelected: Boolean
        get() = baseMapLayer == RepositionBaseMapLayer.DARK && !isRedLightEnabled

    val isSatelliteChipSelected: Boolean
        get() = baseMapLayer == RepositionBaseMapLayer.SATELLITE

    val headerTitle: String
        get() = if (mode == RepositionMode.OWLS) {
            RepositionStrings.TITLE_OWLS
        } else {
            RepositionStrings.TITLE_STATION
        }

    val headerHint: String
        get() = if (mode == RepositionMode.OWLS) {
            RepositionStrings.HINT_OWLS
        } else {
            RepositionStrings.HINT_STATION
        }

    val isStationModified: Boolean
        get() = isPositionModified(originalStationPos, currentStationPos)

    val stationShiftMeters: Int
        get() = shiftMeters(originalStationPos, currentStationPos)

    val modifiedOwls: List<EditableOwl>
        get() = owls.filter { it.isModified && it.currentPos != null }

    val hasPendingChanges: Boolean
        get() = if (mode == RepositionMode.OWLS) {
            modifiedOwls.isNotEmpty()
        } else {
            isStationModified && currentStationPos != null
        }

    val changeCount: Int
        get() = if (mode == RepositionMode.OWLS) {
            modifiedOwls.size
        } else if (isStationModified && currentStationPos != null) {
            1
        } else {
            0
        }

    val changeBadgeText: String?
        get() = changeCount.takeIf { it > 0 }?.let(RepositionStrings::badgeChanges)

    val selectedOwl: EditableOwl?
        get() = owls.firstOrNull { it.id == selectedOwlId } ?: owls.firstOrNull()

    val activeStationPoint: GeoCoordinate?
        get() = if (mode == RepositionMode.STATION) {
            currentStationPos
        } else {
            selectedOwl?.observerPos ?: currentStationPos
        }

    val activeItemTitle: String
        get() = if (mode == RepositionMode.OWLS) {
            selectedOwl?.let(RepositionStrings::activeOwlTitle).orEmpty()
        } else {
            RepositionStrings.ACTIVE_STATION_TITLE
        }

    val activeItemDetails: String
        get() = if (mode == RepositionMode.OWLS) {
            val active = selectedOwl
            val pos = active?.currentPos
            if (active != null && pos != null) {
                val coordsPart = formatCoordsAndUtm(pos)
                val stationRef = active.observerPos ?: currentStationPos
                val bearingPart = stationRef?.let { st ->
                    "\n" + RepositionStrings.bearingInline(computeBearingAndDistanceText(st, pos))
                }.orEmpty()
                coordsPart + bearingPart
            } else {
                RepositionStrings.ACTIVE_OWL_NO_LOCATION
            }
        } else {
            val pos = currentStationPos
            if (pos != null) {
                val coordsPart = formatCoordsAndUtm(pos)
                val linkedPart = if (owls.isNotEmpty()) {
                    "\n" + RepositionStrings.stationLinkedOwls(owls.size)
                } else {
                    ""
                }
                coordsPart + linkedPart
            } else {
                RepositionStrings.ACTIVE_STATION_NO_LOCATION
            }
        }

    val activeItemDelta: String?
        get() = if (mode == RepositionMode.OWLS) {
            val active = selectedOwl
            if (active != null && active.isModified) {
                val base = if (active.originalPos != null) {
                    RepositionStrings.deltaMoved(active.shiftMeters)
                } else {
                    RepositionStrings.DELTA_NEW_PLACEMENT
                }
                val simSuffix = if (liveSimultaneousEdges.isNotEmpty() && active.isSimultaneous) {
                    RepositionStrings.simultaneousEdgesLive(liveSimultaneousEdges.size)
                } else {
                    ""
                }
                base + simSuffix
            } else {
                null
            }
        } else if (isStationModified && currentStationPos != null) {
            if (originalStationPos != null) {
                RepositionStrings.deltaMoved(stationShiftMeters)
            } else {
                RepositionStrings.DELTA_NEW_PLACEMENT
            }
        } else {
            null
        }

    val canResetSelected: Boolean
        get() = activeItemDelta != null

    val confirmButtonText: String
        get() = if (mode == RepositionMode.OWLS) {
            when (changeCount) {
                0 -> RepositionStrings.PROVISIONAL_CONFIRM_DEFAULT
                1 -> RepositionStrings.PROVISIONAL_CONFIRM_ONE
                else -> RepositionStrings.provisionalConfirmMany(changeCount)
            }
        } else if (hasPendingChanges) {
            RepositionStrings.PROVISIONAL_CONFIRM_STATION
        } else {
            RepositionStrings.PROVISIONAL_CONFIRM_DEFAULT
        }

    fun buildMapScene(): AthenaMapScene = RepositionSceneBuilder.buildScene(this)
}
