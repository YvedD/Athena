package be.npmiddenkust.athena

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point as ScreenPoint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.location.Location
import android.os.Bundle
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.data.ComputedSimultaneousEdge
import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.FieldSurveyVisitStore
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.data.SimultaneousLinkBuilder
import be.npmiddenkust.athena.data.SimultaneousNode
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.databinding.ActivityLocationRepositionMapBinding
import be.npmiddenkust.athena.databinding.DialogGlassConfirmBinding
import be.npmiddenkust.athena.databinding.DialogRepositionConfirmBinding
import com.google.android.material.chip.Chip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mil.nga.grid.features.Point
import mil.nga.mgrs.utm.UTM
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Overlay
import java.util.Locale
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Interactieve kaart-editor voor het achteraf nauwkeurig verplaatsen van:
 * - één of meerdere roepende exemplaren ([MODE_REPOSITION_OWLS]), met live herberekening
 *   van peilingspijlen én groene dashed pijlen (◄- - - -►) tussen dichtstbijzijnde exemplaren;
 * - de afspeelplaats / standplaats ([MODE_REPOSITION_STATION]), met live afstandscirkels,
 *   peilingspijlen en herberekening van richting/afstand/UTM.
 *
 * Wijzigingen worden uitsluitend opgeslagen na een verplichte **dubbele bevestiging** (stap 1 op
 * de kaart-actiebalk + stap 2 in de zwevende Glassmorph-bevestigingsdialoog).
 */
class LocationRepositionMapActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "LocationRepositionMap"

        const val EXTRA_MODE = "be.npmiddenkust.athena.EXTRA_REPOSITION_MODE"
        const val EXTRA_OBSERVATION_ID = "be.npmiddenkust.athena.EXTRA_OBSERVATION_ID"
        const val EXTRA_STATION_VISIT_ID = "be.npmiddenkust.athena.EXTRA_STATION_VISIT_ID"

        const val MODE_REPOSITION_OWLS = "MODE_REPOSITION_OWLS"
        const val MODE_REPOSITION_STATION = "MODE_REPOSITION_STATION"

        private const val STATION_PROXIMITY_METERS = 65.0
        private const val MOVE_THRESHOLD_METERS = 0.5
        private const val OWL_HIT_RADIUS_DP = 28f
        private val DEFAULT_CENTER = GeoPoint(51.23, 2.98)

        fun createRepositionOwlsIntent(context: Context, observationId: String): Intent =
            Intent(context, LocationRepositionMapActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_REPOSITION_OWLS)
                .putExtra(EXTRA_OBSERVATION_ID, observationId)

        fun createRepositionStationForObservationIntent(
            context: Context,
            observationId: String
        ): Intent =
            Intent(context, LocationRepositionMapActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_REPOSITION_STATION)
                .putExtra(EXTRA_OBSERVATION_ID, observationId)

        fun createRepositionStationForVisitIntent(
            context: Context,
            stationVisitId: String
        ): Intent =
            Intent(context, LocationRepositionMapActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_REPOSITION_STATION)
                .putExtra(EXTRA_STATION_VISIT_ID, stationVisitId)
    }

    private enum class BaseMapLayer {
        TOPO,
        DARK,
        SATELLITE
    }

    private data class EditableOwl(
        val entity: ObservationEntity,
        val originalPos: GeoPoint?,
        val observerPos: GeoPoint?,
        var currentPos: GeoPoint?
    ) {
        val displayCode: String
            get() = entity.observationCode.trim().ifBlank { "?" }

        val displaySpecies: String
            get() = entity.species.trim().ifBlank { "Steenuil" }

        val isModified: Boolean
            get() {
                val orig = originalPos
                val curr = currentPos
                return when {
                    orig == null && curr == null -> false
                    orig == null || curr == null -> true
                    else -> ObservationGeometryHelper.distanceMeters(
                        orig.latitude,
                        orig.longitude,
                        curr.latitude,
                        curr.longitude
                    ) >= MOVE_THRESHOLD_METERS
                }
            }

        val shiftMeters: Int
            get() {
                val orig = originalPos ?: return 0
                val curr = currentPos ?: return 0
                return ObservationGeometryHelper.distanceMeters(
                    orig.latitude,
                    orig.longitude,
                    curr.latitude,
                    curr.longitude
                ).roundToInt()
            }
    }

    private data class LoadedEditorData(
        val primaryObservation: ObservationEntity?,
        val primaryStationVisit: StationVisitEntity?,
        val linkedFieldVisit: FieldSurveyVisitEntity?,
        val matchedStationVisits: List<StationVisitEntity>,
        val owls: List<EditableOwl>,
        val initialStationPos: GeoPoint?
    )

    private data class UtmCellQuad(
        val southWest: GeoPoint,
        val southEast: GeoPoint,
        val northEast: GeoPoint,
        val northWest: GeoPoint,
        val isCenterCell: Boolean
    )

    private data class GeoLineSegment(
        val start: GeoPoint,
        val end: GeoPoint,
        val isCenterCell: Boolean
    )

    private data class GridCellLabel(
        val code: String,
        val center: GeoPoint,
        val southWest: GeoPoint,
        val southEast: GeoPoint,
        val isCenterCell: Boolean
    )

    private data class QuadrantLabel(
        val number: String,
        val position: GeoPoint,
        val isCenterCell: Boolean
    )

    private data class UtmGridRenderData(
        val cells: List<UtmCellQuad>,
        val subGridSegments: List<GeoLineSegment>,
        val cellLabels: List<GridCellLabel>,
        val quadrantLabels: List<QuadrantLabel>
    )

    private lateinit var binding: ActivityLocationRepositionMapBinding
    private var editorMode: String = MODE_REPOSITION_OWLS
    private var observationId: String = ""
    private var stationVisitId: String = ""

    private var baseMapLayer: BaseMapLayer = BaseMapLayer.SATELLITE
    private var isRedLightEnabled: Boolean = false
    private var isSyncingLayerChips: Boolean = false
    private var isSyncingOwlChips: Boolean = false
    private var isSaving: Boolean = false
    private var isDataLoaded: Boolean = false

    private var primaryObservation: ObservationEntity? = null
    private var primaryStationVisit: StationVisitEntity? = null
    private var linkedFieldVisit: FieldSurveyVisitEntity? = null
    private var matchedStationVisits: List<StationVisitEntity> = emptyList()
    private val editableOwls = mutableListOf<EditableOwl>()
    private val owlChipsById = LinkedHashMap<String, Chip>()
    private var selectedOwlId: String? = null

    private var originalStationPos: GeoPoint? = null
    private var currentStationPos: GeoPoint? = null

    private var cachedSubGridDashEffect: DashPathEffect? = null
    private var gridJob: Job? = null
    private var lastGridKey: String? = null
    private var liveSimultaneousEdges: List<ComputedSimultaneousEdge> = emptyList()

    private val utmGridOverlay = EditorUtmGridOverlay()
    private val repositionOverlay = RepositionElementsOverlay()
    private var mapEventsOverlay: MapEventsOverlay? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContext = applicationContext
        OfflineMapCacheManager.applyConfigurationDefaults(appContext)
        lifecycleScope.launch(Dispatchers.IO) {
            OfflineMapCacheManager.configure(appContext)
        }

        editorMode = intent.getStringExtra(EXTRA_MODE)?.takeIf {
            it == MODE_REPOSITION_OWLS || it == MODE_REPOSITION_STATION
        } ?: MODE_REPOSITION_OWLS
        observationId = intent.getStringExtra(EXTRA_OBSERVATION_ID).orEmpty().trim()
        stationVisitId = intent.getStringExtra(EXTRA_STATION_VISIT_ID).orEmpty().trim()

        if (observationId.isEmpty() && stationVisitId.isEmpty()) {
            Toast.makeText(this, getString(R.string.reposition_record_not_found), Toast.LENGTH_LONG)
                .show()
            finish()
            return
        }

        binding = ActivityLocationRepositionMapBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.repositionOverlayContainer) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        cachedSubGridDashEffect =
            resolveSubGridLineEffect(getString(R.string.map_subgrid_500m_line_style))

        // Initialiseer kaartmodus op basis van NightVisionHelper
        val resolvedTheme = NightVisionHelper.resolveActiveMode(this)
        when (resolvedTheme) {
            NightVisionHelper.MapThemeMode.RED_LIGHT -> {
                isRedLightEnabled = true
                baseMapLayer = BaseMapLayer.DARK
            }
            NightVisionHelper.MapThemeMode.DARK -> {
                isRedLightEnabled = false
                baseMapLayer = BaseMapLayer.DARK
            }
            NightVisionHelper.MapThemeMode.DAY -> {
                isRedLightEnabled = false
                baseMapLayer = BaseMapLayer.SATELLITE
            }
        }

        setupHeaderForMode()
        setupMapView()
        setupUiListeners()
        setupBackNavigation()
        syncLayerChips()
        applyMapVisualTheme()
        loadEditorData()
    }

    override fun onResume() {
        super.onResume()
        binding.repositionMapView.onResume()
        NightVisionHelper.applyWindowNightDimming(window, isRedLightEnabled)
    }

    override fun onPause() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        binding.repositionMapView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        gridJob?.cancel()
        gridJob = null
        NightVisionHelper.applyWindowNightDimming(window, false)
        super.onDestroy()
    }

    private fun setupHeaderForMode() {
        if (editorMode == MODE_REPOSITION_OWLS) {
            binding.tvRepositionTitle.setText(R.string.reposition_title_owls)
            binding.tvRepositionHint.setText(R.string.reposition_hint_owls)
        } else {
            binding.tvRepositionTitle.setText(R.string.reposition_title_station)
            binding.tvRepositionHint.setText(R.string.reposition_hint_station)
        }
    }

    private fun setupMapView() {
        val map = binding.repositionMapView
        map.setMultiTouchControls(true)
        map.minZoomLevel = 10.0
        map.maxZoomLevel = 19.5
        map.controller.setZoom(15.5)
        map.controller.setCenter(DEFAULT_CENTER)

        val tapOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                if (p == null || !isDataLoaded || isSaving) return false
                handleMapTap(p)
                return true
            }

            override fun longPressHelper(p: GeoPoint?): Boolean = false
        })
        mapEventsOverlay = tapOverlay

        map.overlays.clear()
        map.overlays.add(utmGridOverlay)
        map.overlays.add(repositionOverlay)
        map.overlays.add(tapOverlay)

        map.addMapListener(
            DelayedMapListener(
                object : MapListener {
                    override fun onScroll(event: ScrollEvent?): Boolean {
                        scheduleUtmGridUpdate()
                        return false
                    }

                    override fun onZoom(event: ZoomEvent?): Boolean {
                        scheduleUtmGridUpdate()
                        return false
                    }
                },
                120L
            )
        )
    }

    private fun setupUiListeners() {
        binding.btnRepositionBack.setOnClickListener { handleExitRequested() }
        binding.btnCancelReposition.setOnClickListener { handleExitRequested() }

        binding.chipLayerTopo.setOnClickListener {
            if (isSyncingLayerChips) return@setOnClickListener
            baseMapLayer = BaseMapLayer.TOPO
            isRedLightEnabled = false
            NightVisionHelper.setUserSelectedMode(this, NightVisionHelper.MapThemeMode.DAY)
            syncLayerChips()
            applyMapVisualTheme()
        }

        binding.chipLayerDark.setOnClickListener {
            if (isSyncingLayerChips) return@setOnClickListener
            baseMapLayer = BaseMapLayer.DARK
            isRedLightEnabled = false
            NightVisionHelper.setUserSelectedMode(this, NightVisionHelper.MapThemeMode.DARK)
            syncLayerChips()
            applyMapVisualTheme()
        }

        binding.chipLayerSatellite.setOnClickListener {
            if (isSyncingLayerChips) return@setOnClickListener
            baseMapLayer = BaseMapLayer.SATELLITE
            syncLayerChips()
            applyMapVisualTheme()
        }

        binding.chipLayerRedLight.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingLayerChips) return@setOnCheckedChangeListener
            isRedLightEnabled = isChecked
            if (isChecked) {
                NightVisionHelper.setUserSelectedMode(this, NightVisionHelper.MapThemeMode.RED_LIGHT)
            } else {
                val fallback = NightVisionHelper.resolveModeAfterDisablingRedLight(this)
                NightVisionHelper.setUserSelectedMode(this, fallback)
                if (baseMapLayer != BaseMapLayer.SATELLITE) {
                    baseMapLayer = if (fallback == NightVisionHelper.MapThemeMode.DARK) {
                        BaseMapLayer.DARK
                    } else {
                        BaseMapLayer.TOPO
                    }
                }
            }
            syncLayerChips()
            applyMapVisualTheme()
        }

        binding.chipRecenterMap.setOnClickListener {
            fitCameraToWorkingArea(animate = true)
        }

        binding.btnResetSelectedItem.setOnClickListener {
            resetSelectedItem()
        }

        binding.btnResetAll.setOnClickListener {
            resetAllChanges()
        }

        binding.btnProvisionalConfirm.setOnClickListener {
            if (!hasPendingChanges() || isSaving) return@setOnClickListener
            showFinalConfirmationDialog()
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleExitRequested()
            }
        })
    }

    private fun handleExitRequested() {
        if (isSaving) return
        if (!hasPendingChanges()) {
            finish()
            return
        }
        showGlassDiscardDialog()
    }

    private fun syncLayerChips() {
        isSyncingLayerChips = true
        try {
            binding.chipLayerTopo.isChecked = baseMapLayer == BaseMapLayer.TOPO && !isRedLightEnabled
            binding.chipLayerDark.isChecked = baseMapLayer == BaseMapLayer.DARK && !isRedLightEnabled
            binding.chipLayerSatellite.isChecked = baseMapLayer == BaseMapLayer.SATELLITE
            binding.chipLayerRedLight.isChecked = isRedLightEnabled
        } finally {
            isSyncingLayerChips = false
        }
    }

    private fun applyMapVisualTheme() {
        val map = binding.repositionMapView
        val isSatellite = baseMapLayer == BaseMapLayer.SATELLITE
        val nightMode = when {
            isRedLightEnabled -> NightVisionHelper.MapThemeMode.RED_LIGHT
            baseMapLayer == BaseMapLayer.DARK -> NightVisionHelper.MapThemeMode.DARK
            else -> NightVisionHelper.MapThemeMode.DAY
        }

        NightVisionHelper.applyToMapView(
            mapView = map,
            mode = nightMode,
            isSatellite = isSatellite
        )
        NightVisionHelper.applyWindowNightDimming(window, isRedLightEnabled)

        val lightBg = !isRedLightEnabled && baseMapLayer == BaseMapLayer.TOPO
        utmGridOverlay.updateStyle(
            context = this,
            lightBg = lightBg,
            dashEffect = cachedSubGridDashEffect,
            isRedLight = isRedLightEnabled
        )
        repositionOverlay.updateStyle(
            context = this,
            isRedLight = isRedLightEnabled
        )
        map.invalidate()
    }

    private fun loadEditorData() {
        binding.repositionLoadingCard.isVisible = true
        val appContext = applicationContext
        lifecycleScope.launch {
            try {
                val loaded = SurveyDatabaseProvider.withDb(appContext) { db ->
                    val dao = db.surveyDao()
                    if (editorMode == MODE_REPOSITION_OWLS) {
                        val primary = dao.findObservation(observationId) ?: return@withDb null
                        val visitId = primary.visitId?.takeIf(String::isNotBlank)
                        val fieldVisit = visitId?.let { dao.findFieldSurveyVisitById(it) }
                        val sameVisitObs = visitId?.let { dao.getObservationsForVisit(it) }.orEmpty()
                        val sameGroupObs = primary.simultaneousGroupId
                            .takeIf(String::isNotBlank)
                            ?.let { dao.getObservationsInSimultaneousGroup(it) }
                            .orEmpty()
                        val refMillis = primary.observedAtMillis.takeIf { it > 0L }
                            ?: primary.createdAtMillis.takeIf { it > 0L }
                            ?: System.currentTimeMillis()
                        val surveyDate = SurveyNightClock.surveyNightDate(refMillis)
                        val sameStationNightObs = FieldSurveyVisitStore.recentNightObservations(
                            appContext,
                            surveyDate,
                            excludeObservationId = primary.id
                        ).filter { candidate ->
                            matchesSameStation(primary, candidate)
                        }

                        val allRelated = (listOf(primary) + sameVisitObs + sameGroupObs + sameStationNightObs)
                            .distinctBy { it.id }
                            .sortedWith(
                                compareBy<ObservationEntity>(
                                    { it.observationCode.trim().ifBlank { "ZZZ" } },
                                    { it.createdAtMillis }
                                )
                            )

                        val visitStations = visitId?.let { dao.getStationVisitsForVisit(it) }.orEmpty()
                        val fallbackStation = resolveStationPointFromObservation(primary)
                            ?: allRelated.firstNotNullOfOrNull(::resolveStationPointFromObservation)
                            ?: resolveStationPointFromFieldVisit(fieldVisit)
                            ?: visitStations.firstNotNullOfOrNull(::resolveStationPointFromStationVisit)

                        val owlItems = allRelated.map { obs ->
                            val targetPoint = resolveTargetPoint(obs)
                            EditableOwl(
                                entity = obs,
                                originalPos = targetPoint?.let { GeoPoint(it.latitude, it.longitude) },
                                observerPos = resolveStationPointFromObservation(obs) ?: fallbackStation,
                                currentPos = targetPoint?.let { GeoPoint(it.latitude, it.longitude) }
                            )
                        }
                        LoadedEditorData(
                            primaryObservation = primary,
                            primaryStationVisit = null,
                            linkedFieldVisit = fieldVisit,
                            matchedStationVisits = visitStations,
                            owls = owlItems,
                            initialStationPos = fallbackStation
                        )
                    } else {
                        // MODE_REPOSITION_STATION
                        if (observationId.isNotEmpty()) {
                            val primary = dao.findObservation(observationId) ?: return@withDb null
                            val visitId = primary.visitId?.takeIf(String::isNotBlank)
                            val fieldVisit = visitId?.let { dao.findFieldSurveyVisitById(it) }
                            val allVisitObs = visitId?.let { dao.getObservationsForVisit(it) }
                                .orEmpty()
                                .ifEmpty { listOf(primary) }
                            val allVisitStations = visitId?.let { dao.getStationVisitsForVisit(it) }.orEmpty()

                            val anchorPos = resolveStationPointFromObservation(primary)
                                ?: resolveStationPointFromFieldVisit(fieldVisit)
                                ?: allVisitStations.firstNotNullOfOrNull(::resolveStationPointFromStationVisit)

                            val matchedStations = when {
                                allVisitStations.size <= 1 -> allVisitStations
                                anchorPos != null -> allVisitStations.filter { sv ->
                                    val pt = resolveStationPointFromStationVisit(sv)
                                    pt != null && ObservationGeometryHelper.distanceMeters(
                                        anchorPos.latitude,
                                        anchorPos.longitude,
                                        pt.latitude,
                                        pt.longitude
                                    ) <= STATION_PROXIMITY_METERS
                                }
                                else -> emptyList()
                            }

                            val stationObs = (listOf(primary) + allVisitObs)
                                .distinctBy { it.id }
                                .filter { obs ->
                                    obs.id == primary.id ||
                                        allVisitStations.size <= 1 ||
                                        !obs.hasObserverCoordinates ||
                                        (anchorPos != null && isWithinStationProximity(obs, anchorPos))
                                }
                                .sortedWith(
                                    compareBy<ObservationEntity>(
                                        { it.observationCode.trim().ifBlank { "ZZZ" } },
                                        { it.createdAtMillis }
                                    )
                                )

                            val owlItems = stationObs.map { obs ->
                                val target = resolveTargetPoint(obs)
                                EditableOwl(
                                    entity = obs,
                                    originalPos = target?.let { GeoPoint(it.latitude, it.longitude) },
                                    observerPos = anchorPos,
                                    currentPos = target?.let { GeoPoint(it.latitude, it.longitude) }
                                )
                            }

                            LoadedEditorData(
                                primaryObservation = primary,
                                primaryStationVisit = null,
                                linkedFieldVisit = fieldVisit,
                                matchedStationVisits = matchedStations,
                                owls = owlItems,
                                initialStationPos = anchorPos
                            )
                        } else {
                            val primaryStation = dao.findStationVisit(stationVisitId)
                                ?: return@withDb null
                            val visitId = primaryStation.visitId?.takeIf(String::isNotBlank)
                            val fieldVisit = visitId?.let { dao.findFieldSurveyVisitById(it) }
                            val allVisitObs = visitId?.let { dao.getObservationsForVisit(it) }.orEmpty()
                            val allVisitStations = visitId?.let { dao.getStationVisitsForVisit(it) }
                                .orEmpty()
                                .ifEmpty { listOf(primaryStation) }

                            val anchorPos = resolveStationPointFromStationVisit(primaryStation)
                                ?: resolveStationPointFromFieldVisit(fieldVisit)

                            val stationObs = allVisitObs
                                .filter { obs ->
                                    allVisitStations.size <= 1 ||
                                        !obs.hasObserverCoordinates ||
                                        (anchorPos != null && isWithinStationProximity(obs, anchorPos))
                                }
                                .sortedWith(
                                    compareBy<ObservationEntity>(
                                        { it.observationCode.trim().ifBlank { "ZZZ" } },
                                        { it.createdAtMillis }
                                    )
                                )

                            val owlItems = stationObs.map { obs ->
                                val target = resolveTargetPoint(obs)
                                EditableOwl(
                                    entity = obs,
                                    originalPos = target?.let { GeoPoint(it.latitude, it.longitude) },
                                    observerPos = anchorPos,
                                    currentPos = target?.let { GeoPoint(it.latitude, it.longitude) }
                                )
                            }

                            LoadedEditorData(
                                primaryObservation = null,
                                primaryStationVisit = primaryStation,
                                linkedFieldVisit = fieldVisit,
                                matchedStationVisits = listOf(primaryStation),
                                owls = owlItems,
                                initialStationPos = anchorPos
                            )
                        }
                    }
                }

                if (isFinishing || isDestroyed) return@launch
                binding.repositionLoadingCard.isVisible = false

                if (loaded == null) {
                    Toast.makeText(
                        this@LocationRepositionMapActivity,
                        getString(R.string.reposition_record_not_found),
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                    return@launch
                }

                primaryObservation = loaded.primaryObservation
                primaryStationVisit = loaded.primaryStationVisit
                linkedFieldVisit = loaded.linkedFieldVisit
                matchedStationVisits = loaded.matchedStationVisits
                editableOwls.clear()
                editableOwls.addAll(loaded.owls)
                originalStationPos = loaded.initialStationPos?.let { GeoPoint(it.latitude, it.longitude) }
                currentStationPos = loaded.initialStationPos?.let { GeoPoint(it.latitude, it.longitude) }
                selectedOwlId = loaded.primaryObservation?.id ?: editableOwls.firstOrNull()?.entity?.id
                isDataLoaded = true

                if (editorMode == MODE_REPOSITION_OWLS) {
                    buildOwlSelectorChips()
                } else {
                    binding.scrollOwlChips.isVisible = false
                }

                refreshLiveStateAndOverlay()
                binding.repositionMapView.post {
                    if (!isFinishing && !isDestroyed) {
                        fitCameraToWorkingArea(animate = false)
                        scheduleUtmGridUpdate(force = true)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Laden van kaartgegevens mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    binding.repositionLoadingCard.isVisible = false
                    Toast.makeText(
                        this@LocationRepositionMapActivity,
                        getString(R.string.reposition_record_not_found),
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                }
            }
        }
    }

    private fun buildOwlSelectorChips() {
        binding.scrollOwlChips.isVisible = editableOwls.isNotEmpty()
        binding.chipGroupOwls.removeAllViews()
        owlChipsById.clear()

        val density = resources.displayMetrics.density
        val minHeightPx = (44f * density).roundToInt()

        isSyncingOwlChips = true
        try {
            editableOwls.forEach { owl ->
                val chip = Chip(this).apply {
                    id = View.generateViewId()
                    isCheckable = true
                    isClickable = true
                    isCheckedIconVisible = true
                    chipMinHeight = minHeightPx.toFloat()
                    minHeight = minHeightPx
                    shapeAppearanceModel = shapeAppearanceModel.withCornerSize(999f * density)
                    chipStrokeWidth = 1.5f * density
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setTypeface(typeface, Typeface.BOLD)
                    chipBackgroundColor =
                        ContextCompat.getColorStateList(context, R.color.vt5_chip_bg)
                    chipStrokeColor =
                        ContextCompat.getColorStateList(context, R.color.vt5_chip_stroke)
                    setTextColor(
                        ContextCompat.getColorStateList(context, R.color.vt5_chip_text)
                    )
                    checkedIconTint = ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.vt5_glass_cyan_bright)
                    )
                    text = formatOwlChipLabel(owl)
                    setOnClickListener {
                        if (isSyncingOwlChips) return@setOnClickListener
                        selectOwl(owl.entity.id, panToOwl = true)
                    }
                }
                owlChipsById[owl.entity.id] = chip
                binding.chipGroupOwls.addView(chip)
            }

            selectedOwlId?.let { activeId ->
                owlChipsById[activeId]?.isChecked = true
            }
        } finally {
            isSyncingOwlChips = false
        }
    }

    private fun formatOwlChipLabel(owl: EditableOwl): String = if (owl.isModified) {
        getString(R.string.reposition_chip_owl_moved_format, owl.displayCode)
    } else {
        getString(R.string.reposition_chip_owl_format, owl.displayCode, owl.displaySpecies)
    }

    private fun updateOwlChipsAppearance() {
        val orangeColor = ContextCompat.getColor(this, R.color.vt5_orange)
        val cyanColor = ContextCompat.getColor(this, R.color.vt5_glass_cyan_bright)
        val defaultStroke = ContextCompat.getColorStateList(this, R.color.vt5_chip_stroke)

        isSyncingOwlChips = true
        try {
            editableOwls.forEach { owl ->
                val chip = owlChipsById[owl.entity.id] ?: return@forEach
                chip.text = formatOwlChipLabel(owl)
                chip.isChecked = owl.entity.id == selectedOwlId
                if (owl.isModified) {
                    chip.chipStrokeColor = ColorStateList.valueOf(orangeColor)
                    chip.checkedIconTint = ColorStateList.valueOf(orangeColor)
                } else {
                    chip.chipStrokeColor = defaultStroke
                    chip.checkedIconTint = ColorStateList.valueOf(cyanColor)
                }
            }
        } finally {
            isSyncingOwlChips = false
        }
    }

    private fun selectOwl(owlId: String, panToOwl: Boolean) {
        if (selectedOwlId == owlId && !panToOwl) return
        selectedOwlId = owlId
        updateOwlChipsAppearance()
        refreshLiveStateAndOverlay()

        if (panToOwl) {
            val owl = editableOwls.firstOrNull { it.entity.id == owlId }
            val target = owl?.currentPos ?: owl?.observerPos ?: currentStationPos
            if (target != null) {
                binding.repositionMapView.controller.animateTo(target)
            }
        }
    }

    private fun handleMapTap(tappedPoint: GeoPoint) {
        if (editorMode == MODE_REPOSITION_OWLS) {
            // 1. Controleer of gebruiker op een andere (niet-actieve) uilenmarker tikt -> wissel selectie
            val tappedOtherOwl = findTappedUnselectedOwl(tappedPoint)
            if (tappedOtherOwl != null) {
                selectOwl(tappedOtherOwl.entity.id, panToOwl = false)
                return
            }

            // 2. Anders: verplaats het actief geselecteerde exemplaar naar de getikte positie
            val activeOwl = editableOwls.firstOrNull { it.entity.id == selectedOwlId }
                ?: editableOwls.firstOrNull()
                ?: return
            selectedOwlId = activeOwl.entity.id
            activeOwl.currentPos = GeoPoint(tappedPoint.latitude, tappedPoint.longitude)
            updateOwlChipsAppearance()
            refreshLiveStateAndOverlay()
        } else {
            // MODE_REPOSITION_STATION: verplaats de voorlopige afspeelplaats
            currentStationPos = GeoPoint(tappedPoint.latitude, tappedPoint.longitude)
            refreshLiveStateAndOverlay()
        }
    }

    private fun findTappedUnselectedOwl(tappedPoint: GeoPoint): EditableOwl? {
        val projection = binding.repositionMapView.projection ?: return null
        val tapPx = projection.toPixels(tappedPoint, ScreenPoint())
        val maxDistPx = OWL_HIT_RADIUS_DP * resources.displayMetrics.density
        val markerPx = ScreenPoint()

        var bestMatch: EditableOwl? = null
        var bestDistPx = Double.MAX_VALUE
        for (owl in editableOwls) {
            if (owl.entity.id == selectedOwlId) continue
            val pos = owl.currentPos ?: continue
            projection.toPixels(pos, markerPx)
            val dist = hypot(
                (markerPx.x - tapPx.x).toDouble(),
                (markerPx.y - tapPx.y).toDouble()
            )
            if (dist <= maxDistPx && dist < bestDistPx) {
                bestDistPx = dist
                bestMatch = owl
            }
        }
        return bestMatch
    }

    private fun resetSelectedItem() {
        if (editorMode == MODE_REPOSITION_OWLS) {
            val active = editableOwls.firstOrNull { it.entity.id == selectedOwlId } ?: return
            active.currentPos = active.originalPos?.let { GeoPoint(it.latitude, it.longitude) }
            updateOwlChipsAppearance()
        } else {
            currentStationPos = originalStationPos?.let { GeoPoint(it.latitude, it.longitude) }
        }
        refreshLiveStateAndOverlay()
    }

    private fun resetAllChanges() {
        if (editorMode == MODE_REPOSITION_OWLS) {
            editableOwls.forEach { owl ->
                owl.currentPos = owl.originalPos?.let { GeoPoint(it.latitude, it.longitude) }
            }
            updateOwlChipsAppearance()
        } else {
            currentStationPos = originalStationPos?.let { GeoPoint(it.latitude, it.longitude) }
        }
        refreshLiveStateAndOverlay()
    }

    private fun isStationModified(): Boolean {
        val orig = originalStationPos
        val curr = currentStationPos
        return when {
            orig == null && curr == null -> false
            orig == null || curr == null -> true
            else -> ObservationGeometryHelper.distanceMeters(
                orig.latitude,
                orig.longitude,
                curr.latitude,
                curr.longitude
            ) >= MOVE_THRESHOLD_METERS
        }
    }

    private fun stationShiftMeters(): Int {
        val orig = originalStationPos ?: return 0
        val curr = currentStationPos ?: return 0
        return ObservationGeometryHelper.distanceMeters(
            orig.latitude,
            orig.longitude,
            curr.latitude,
            curr.longitude
        ).roundToInt()
    }

    private fun modifiedOwls(): List<EditableOwl> =
        editableOwls.filter { it.isModified && it.currentPos != null }

    private fun hasPendingChanges(): Boolean = if (editorMode == MODE_REPOSITION_OWLS) {
        modifiedOwls().isNotEmpty()
    } else {
        isStationModified() && currentStationPos != null
    }

    private fun computeLiveSimultaneousEdges(): List<ComputedSimultaneousEdge> {
        val grouped = LinkedHashMap<String, MutableList<SimultaneousNode>>()
        editableOwls.forEach { owl ->
            val pos = owl.currentPos ?: return@forEach
            val groupKey = when {
                owl.entity.simultaneousGroupId.isNotBlank() -> owl.entity.simultaneousGroupId.trim()
                owl.entity.simultaneous -> "__legacy_simultaneous__"
                else -> ""
            }
            if (groupKey.isNotBlank()) {
                grouped.getOrPut(groupKey) { mutableListOf() }
                    .add(SimultaneousNode(owl.entity.id, pos.latitude, pos.longitude))
            }
        }
        val edges = ArrayList<ComputedSimultaneousEdge>()
        grouped.values.forEach { nodes ->
            if (nodes.size >= 2) {
                edges.addAll(SimultaneousLinkBuilder.computeNearestEdges(nodes))
            }
        }
        return edges
    }

    private fun refreshLiveStateAndOverlay() {
        liveSimultaneousEdges = computeLiveSimultaneousEdges()

        val activeStationPoint = if (editorMode == MODE_REPOSITION_STATION) {
            currentStationPos
        } else {
            val activeOwl = editableOwls.firstOrNull { it.entity.id == selectedOwlId }
            activeOwl?.observerPos ?: currentStationPos
        }

        repositionOverlay.updateState(
            mode = editorMode,
            activeStationPos = activeStationPoint,
            originalStationPos = if (editorMode == MODE_REPOSITION_STATION) originalStationPos else null,
            stationModified = editorMode == MODE_REPOSITION_STATION && isStationModified(),
            stationShiftMeters = if (editorMode == MODE_REPOSITION_STATION) stationShiftMeters() else 0,
            owls = editableOwls.toList(),
            selectedOwlId = selectedOwlId,
            simultaneousEdges = liveSimultaneousEdges
        )
        binding.repositionMapView.invalidate()

        refreshBottomTelemetryAndActions()
    }

    private fun refreshBottomTelemetryAndActions() {
        if (editorMode == MODE_REPOSITION_OWLS) {
            val active = editableOwls.firstOrNull { it.entity.id == selectedOwlId }
                ?: editableOwls.firstOrNull()
            if (active != null) {
                binding.tvActiveItemTitle.text = getString(
                    R.string.reposition_active_owl_title_format,
                    active.displayCode,
                    active.displaySpecies
                )
                val pos = active.currentPos
                if (pos != null) {
                    val cell = UtmUtil.cellFor(pos.latitude, pos.longitude)
                    val stationRef = active.observerPos ?: currentStationPos
                    val coordsPart = if (cell != null) {
                        getString(
                            R.string.reposition_coords_utm_format,
                            cell.hok,
                            cell.kwadrant.ifBlank { "-" },
                            pos.latitude,
                            pos.longitude
                        )
                    } else {
                        getString(R.string.reposition_coords_only_format, pos.latitude, pos.longitude)
                    }
                    val bearingPart = stationRef?.let { st ->
                        val formatted = computeBearingAndDistanceText(st, pos)
                        "\n" + getString(R.string.reposition_bearing_distance_inline_format, formatted)
                    }.orEmpty()
                    binding.tvActiveItemDetails.text = coordsPart + bearingPart
                } else {
                    binding.tvActiveItemDetails.setText(R.string.reposition_active_owl_no_location)
                }

                if (active.isModified) {
                    val baseDelta = if (active.originalPos != null) {
                        getString(R.string.reposition_delta_moved_format, active.shiftMeters)
                    } else {
                        getString(R.string.reposition_delta_new_placement)
                    }
                    val simSuffix = if (liveSimultaneousEdges.isNotEmpty() &&
                        (active.entity.simultaneous || active.entity.simultaneousGroupId.isNotBlank())
                    ) {
                        getString(
                            R.string.reposition_simultaneous_edges_live_format,
                            liveSimultaneousEdges.size
                        )
                    } else {
                        ""
                    }
                    binding.tvActiveItemDelta.text = baseDelta + simSuffix
                    binding.tvActiveItemDelta.isVisible = true
                    binding.btnResetSelectedItem.isVisible = true
                } else {
                    binding.tvActiveItemDelta.isVisible = false
                    binding.btnResetSelectedItem.isVisible = false
                }
            }

            val changeCount = modifiedOwls().size
            val hasChanges = changeCount > 0
            binding.tvRepositionChangeBadge.isVisible = hasChanges
            if (hasChanges) {
                binding.tvRepositionChangeBadge.text =
                    getString(R.string.reposition_badge_changes_format, changeCount)
            }
            binding.btnProvisionalConfirm.isEnabled = hasChanges
            binding.btnProvisionalConfirm.alpha = if (hasChanges) 1f else 0.45f
            binding.btnProvisionalConfirm.text = when (changeCount) {
                0 -> getString(R.string.reposition_provisional_confirm_default)
                1 -> getString(R.string.reposition_provisional_confirm_one)
                else -> getString(R.string.reposition_provisional_confirm_many_format, changeCount)
            }
            binding.btnResetAll.isEnabled = hasChanges
            binding.btnResetAll.alpha = if (hasChanges) 1f else 0.45f
        } else {
            // MODE_REPOSITION_STATION
            binding.tvActiveItemTitle.setText(R.string.reposition_active_station_title)
            val pos = currentStationPos
            if (pos != null) {
                val cell = UtmUtil.cellFor(pos.latitude, pos.longitude)
                val coordsPart = if (cell != null) {
                    getString(
                        R.string.reposition_coords_utm_format,
                        cell.hok,
                        cell.kwadrant.ifBlank { "-" },
                        pos.latitude,
                        pos.longitude
                    )
                } else {
                    getString(R.string.reposition_coords_only_format, pos.latitude, pos.longitude)
                }
                val owlsCountPart = if (editableOwls.isNotEmpty()) {
                    "\n" + getString(
                        R.string.reposition_station_linked_owls_format,
                        editableOwls.size
                    )
                } else {
                    ""
                }
                binding.tvActiveItemDetails.text = coordsPart + owlsCountPart
            } else {
                binding.tvActiveItemDetails.setText(R.string.reposition_active_station_no_location)
            }

            val moved = isStationModified() && currentStationPos != null
            if (moved) {
                binding.tvActiveItemDelta.text = if (originalStationPos != null) {
                    getString(R.string.reposition_delta_moved_format, stationShiftMeters())
                } else {
                    getString(R.string.reposition_delta_new_placement)
                }
                binding.tvActiveItemDelta.isVisible = true
                binding.btnResetSelectedItem.isVisible = true
            } else {
                binding.tvActiveItemDelta.isVisible = false
                binding.btnResetSelectedItem.isVisible = false
            }

            binding.tvRepositionChangeBadge.isVisible = moved
            if (moved) {
                binding.tvRepositionChangeBadge.text =
                    getString(R.string.reposition_badge_changes_format, 1)
            }
            binding.btnProvisionalConfirm.isEnabled = moved
            binding.btnProvisionalConfirm.alpha = if (moved) 1f else 0.45f
            binding.btnProvisionalConfirm.text = if (moved) {
                getString(R.string.reposition_provisional_confirm_station)
            } else {
                getString(R.string.reposition_provisional_confirm_default)
            }
            binding.btnResetAll.isEnabled = moved
            binding.btnResetAll.alpha = if (moved) 1f else 0.45f
        }
    }

    /**
     * Stap 2 van de dubbele bevestiging: zwevende Glassmorph-dialoog met overzicht van alle oude vs.
     * nieuwe posities, verschuiving in meters, en (voor afspeelplaats) scope-keuze via RadioGroup.
     */
    private fun showFinalConfirmationDialog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val dialogBinding = DialogRepositionConfirmBinding.inflate(LayoutInflater.from(this))

        val container = dialogBinding.containerRepositionSummaryItems
        container.removeAllViews()

        if (editorMode == MODE_REPOSITION_OWLS) {
            val movedList = modifiedOwls()
            if (movedList.isEmpty()) return

            movedList.forEachIndexed { index, owl ->
                val newPos = owl.currentPos ?: return@forEachIndexed
                val stationRef = owl.observerPos ?: currentStationPos
                val newBearing = stationRef?.let { computeBearingAndDistanceText(it, newPos) }

                container.addView(
                    buildSummaryItemCard(
                        title = getString(
                            R.string.reposition_active_owl_title_format,
                            owl.displayCode,
                            owl.displaySpecies
                        ),
                        badge = if (owl.originalPos != null) {
                            getString(R.string.reposition_confirm_shift_badge_format, owl.shiftMeters)
                        } else {
                            getString(R.string.reposition_confirm_new_badge)
                        },
                        oldPos = owl.originalPos,
                        newPos = newPos,
                        extraLine = newBearing?.let {
                            getString(R.string.reposition_confirm_bearing_line_format, it)
                        },
                        topMarginDp = if (index == 0) 0 else 8
                    )
                )
            }

            val touchesSimultaneous = movedList.any {
                it.entity.simultaneous || it.entity.simultaneousGroupId.isNotBlank()
            }
            dialogBinding.tvRepositionSimultaneousNote.isVisible = touchesSimultaneous
            if (touchesSimultaneous) {
                dialogBinding.tvRepositionSimultaneousNote.setText(
                    R.string.reposition_confirm_simultaneous_note
                )
            }
            dialogBinding.containerStationScope.isVisible = false
        } else {
            val newStation = currentStationPos ?: return
            val locatedOwlCount = editableOwls.count { it.currentPos != null }
            val extraRecalcLine = if (locatedOwlCount > 0) {
                getString(R.string.reposition_confirm_station_recalc_note_format, locatedOwlCount)
            } else {
                null
            }

            container.addView(
                buildSummaryItemCard(
                    title = getString(R.string.reposition_active_station_title),
                    badge = if (originalStationPos != null) {
                        getString(
                            R.string.reposition_confirm_shift_badge_format,
                            stationShiftMeters()
                        )
                    } else {
                        getString(R.string.reposition_confirm_new_badge)
                    },
                    oldPos = originalStationPos,
                    newPos = newStation,
                    extraLine = extraRecalcLine,
                    topMarginDp = 0
                )
            )
            dialogBinding.tvRepositionSimultaneousNote.isVisible = false

            val openedFromObservation = primaryObservation != null
            val hasMultipleOrLinkedRecords = if (openedFromObservation) {
                editableOwls.size > 1 || matchedStationVisits.isNotEmpty() || linkedFieldVisit != null
            } else {
                editableOwls.isNotEmpty()
            }

            dialogBinding.containerStationScope.isVisible = hasMultipleOrLinkedRecords
            if (hasMultipleOrLinkedRecords) {
                if (openedFromObservation) {
                    dialogBinding.rbStationScopeAll.text = getString(
                        R.string.reposition_station_scope_all_obs_format,
                        editableOwls.size.coerceAtLeast(1)
                    )
                    dialogBinding.rbStationScopeSingle.setText(
                        R.string.reposition_station_scope_single_obs
                    )
                } else {
                    dialogBinding.rbStationScopeAll.text = getString(
                        R.string.reposition_station_scope_all_visit_format,
                        editableOwls.size
                    )
                    dialogBinding.rbStationScopeSingle.setText(
                        R.string.reposition_station_scope_single_visit
                    )
                }
                dialogBinding.rbStationScopeAll.isChecked = true
            }
        }

        dialogBinding.btnRepositionConfirmBack.setOnClickListener {
            dialog.dismiss()
        }

        dialogBinding.btnRepositionConfirmApply.setOnClickListener {
            val applyToAllStationRecords = if (dialogBinding.containerStationScope.isVisible) {
                dialogBinding.rbStationScopeAll.isChecked
            } else {
                true
            }
            dialog.dismiss()
            commitChangesToDatabase(applyToAllStationRecords)
        }

        dialog.setContentView(dialogBinding.root)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val metrics = resources.displayMetrics
            val width = minOf(
                (metrics.widthPixels * 0.92f).toInt(),
                (480 * metrics.density).toInt()
            )
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
    }

    private fun buildSummaryItemCard(
        title: String,
        badge: String,
        oldPos: GeoPoint?,
        newPos: GeoPoint,
        extraLine: String?,
        topMarginDp: Int
    ): View {
        val density = resources.displayMetrics.density
        val padH = (12 * density).roundToInt()
        val padV = (10 * density).roundToInt()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_vt5_glass_subpanel)
            setPadding(padH, padV, padH, padV)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (topMarginDp * density).roundToInt()
            }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val titleView = TextView(this).apply {
            text = title
            setTextColor(ContextCompat.getColor(context, R.color.vt5_glass_title_text))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val badgeView = TextView(this).apply {
            text = badge
            setBackgroundResource(R.drawable.bg_vt5_glass_badge_improved)
            setTextColor(ContextCompat.getColor(context, R.color.vt5_glass_cyan_bright))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(
                (8 * density).roundToInt(),
                (3 * density).roundToInt(),
                (8 * density).roundToInt(),
                (3 * density).roundToInt()
            )
        }

        headerRow.addView(titleView)
        headerRow.addView(badgeView)
        card.addView(headerRow)

        val oldText = if (oldPos != null) {
            val oldUtm = formatUtmLabel(oldPos)
            getString(
                R.string.reposition_confirm_old_line_format,
                oldUtm,
                oldPos.latitude,
                oldPos.longitude
            )
        } else {
            getString(R.string.reposition_confirm_old_none)
        }

        val newUtm = formatUtmLabel(newPos)
        val newText = getString(
            R.string.reposition_confirm_new_line_format,
            newUtm,
            newPos.latitude,
            newPos.longitude
        )

        val oldView = TextView(this).apply {
            text = oldText
            setTextColor(ContextCompat.getColor(context, R.color.vt5_glass_subtitle_text))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (5 * density).roundToInt()
            }
        }
        val newView = TextView(this).apply {
            text = newText
            setTextColor(ContextCompat.getColor(context, R.color.vt5_glass_cyan_bright))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (2 * density).roundToInt()
            }
        }
        card.addView(oldView)
        card.addView(newView)

        if (!extraLine.isNullOrBlank()) {
            val extraView = TextView(this).apply {
                text = extraLine
                setTextColor(ContextCompat.getColor(context, R.color.vt5_green))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (4 * density).roundToInt()
                }
            }
            card.addView(extraView)
        }

        return card
    }

    private fun commitChangesToDatabase(applyToAllStationRecords: Boolean) {
        if (isSaving) return
        isSaving = true
        val progress = ProgressDialogHelper.show(this, getString(R.string.reposition_saving_progress))
        val appContext = applicationContext

        lifecycleScope.launch {
            try {
                SurveyDatabaseProvider.withDb(appContext) { db ->
                    val dao = db.surveyDao()
                    if (editorMode == MODE_REPOSITION_OWLS) {
                        val moved = modifiedOwls()
                        val updatedObservations = ArrayList<ObservationEntity>(moved.size)
                        moved.forEach { owl ->
                            val newPos = owl.currentPos ?: return@forEach
                            val fresh = dao.findObservation(owl.entity.id)
                                ?: error("Waarneming bestaat niet meer (${owl.entity.id})")
                            ObservationGeometryHelper.applyTargetLocation(
                                observation = fresh,
                                latitude = newPos.latitude,
                                longitude = newPos.longitude,
                                coordinateSource = ObservationGeometryHelper.SOURCE_MANUAL_MAP
                            )
                            updatedObservations.add(fresh)
                        }
                        FieldSurveyVisitStore.updateObservationsBatch(
                            context = appContext,
                            observations = updatedObservations
                        )
                    } else {
                        val newStation = currentStationPos
                            ?: error("Nieuwe afspeelplaats ontbreekt")
                        val newCell = UtmUtil.cellFor(newStation.latitude, newStation.longitude)

                        if (applyToAllStationRecords) {
                            val updatedObservations = editableOwls.mapNotNull { owl ->
                                val fresh = dao.findObservation(owl.entity.id) ?: return@mapNotNull null
                                ObservationGeometryHelper.applyObserverLocation(
                                    observation = fresh,
                                    observerLatitude = newStation.latitude,
                                    observerLongitude = newStation.longitude
                                )
                                fresh
                            }

                            val updatedStationVisits = matchedStationVisits.mapNotNull { sv ->
                                val fresh = dao.findStationVisit(sv.id) ?: return@mapNotNull null
                                fresh.latitude = newStation.latitude
                                fresh.longitude = newStation.longitude
                                if (newCell != null) {
                                    fresh.utmCode = newCell.hok
                                    fresh.quadrant = newCell.kwadrant
                                }
                                fresh
                            }

                            val updatedFieldVisit = linkedFieldVisit?.id
                                ?.takeIf(String::isNotBlank)
                                ?.let { dao.findFieldSurveyVisitById(it) }
                                ?.apply {
                                    stationLatitude = newStation.latitude
                                    stationLongitude = newStation.longitude
                                    val candidateUtm = newCell?.hok.orEmpty()
                                    if (candidateUtm.isNotBlank() && candidateUtm != utmCode) {
                                        val existingInTargetUtm =
                                            dao.getFieldSurveyVisitsForUtm(surveyYear, candidateUtm)
                                        val conflict = existingInTargetUtm.any { other ->
                                            other.id != id && other.roundNumber == roundNumber
                                        }
                                        if (!conflict) {
                                            utmCode = candidateUtm
                                        }
                                    }
                                }

                            FieldSurveyVisitStore.updateObservationsBatch(
                                context = appContext,
                                observations = updatedObservations,
                                updatedFieldVisit = updatedFieldVisit,
                                updatedStationVisits = updatedStationVisits
                            )
                        } else {
                            val primaryObsId = primaryObservation?.id
                            val primarySvId = primaryStationVisit?.id
                            if (!primaryObsId.isNullOrBlank()) {
                                val fresh = dao.findObservation(primaryObsId)
                                    ?: error("Waarneming bestaat niet meer ($primaryObsId)")
                                ObservationGeometryHelper.applyObserverLocation(
                                    observation = fresh,
                                    observerLatitude = newStation.latitude,
                                    observerLongitude = newStation.longitude
                                )
                                FieldSurveyVisitStore.updateObservationsBatch(
                                    context = appContext,
                                    observations = listOf(fresh)
                                )
                            } else if (!primarySvId.isNullOrBlank()) {
                                val fresh = dao.findStationVisit(primarySvId)
                                    ?: error("Standplaatsbezoek bestaat niet meer ($primarySvId)")
                                fresh.latitude = newStation.latitude
                                fresh.longitude = newStation.longitude
                                if (newCell != null) {
                                    fresh.utmCode = newCell.hok
                                    fresh.quadrant = newCell.kwadrant
                                }
                                FieldSurveyVisitStore.updateObservationsBatch(
                                    context = appContext,
                                    observations = emptyList(),
                                    updatedFieldVisit = null,
                                    updatedStationVisits = listOf(fresh)
                                )
                            }
                        }
                    }
                }

                ProjectDataJsonStore.syncAsync(appContext)
                ObservationDataEvents.notifyChanged()

                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@LocationRepositionMapActivity,
                        getString(R.string.reposition_saved_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                    setResult(RESULT_OK)
                    finish()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Definitief opslaan van verplaatsingen mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this@LocationRepositionMapActivity,
                        e.message?.takeIf(String::isNotBlank)
                            ?: getString(R.string.reposition_save_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isSaving = false
                progress.dismiss()
            }
        }
    }

    private fun showGlassDiscardDialog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val dialogBinding = DialogGlassConfirmBinding.inflate(LayoutInflater.from(this))
        dialogBinding.tvConfirmTitle.setText(R.string.reposition_discard_title)
        dialogBinding.tvConfirmMessage.setText(R.string.reposition_discard_message)
        dialogBinding.btnConfirmNegative.setOnClickListener { dialog.dismiss() }
        dialogBinding.btnConfirmPositive.isVisible = false
        dialogBinding.btnConfirmDestructive.isVisible = true
        dialogBinding.btnConfirmDestructive.setText(R.string.reposition_discard_confirm)
        dialogBinding.btnConfirmDestructive.setOnClickListener {
            dialog.dismiss()
            finish()
        }

        dialog.setContentView(dialogBinding.root)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val metrics = resources.displayMetrics
            val width = minOf(
                (metrics.widthPixels * 0.90f).toInt(),
                (440 * metrics.density).toInt()
            )
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
    }

    private fun fitCameraToWorkingArea(animate: Boolean) {
        val map = binding.repositionMapView
        val points = ArrayList<GeoPoint>()
        currentStationPos?.let(points::add)
        originalStationPos?.let(points::add)
        editableOwls.forEach { owl ->
            owl.currentPos?.let(points::add)
            owl.originalPos?.let(points::add)
            owl.observerPos?.let(points::add)
        }

        if (points.isEmpty()) {
            map.controller.setZoom(14.5)
            map.controller.setCenter(DEFAULT_CENTER)
            return
        }

        if (points.size == 1) {
            val target = points.first()
            if (animate) {
                map.controller.animateTo(target, 16.5, 400L)
            } else {
                map.controller.setZoom(16.5)
                map.controller.setCenter(target)
            }
            return
        }

        var minLat = Double.MAX_VALUE
        var maxLat = -Double.MAX_VALUE
        var minLon = Double.MAX_VALUE
        var maxLon = -Double.MAX_VALUE
        points.forEach { pt ->
            if (pt.latitude < minLat) minLat = pt.latitude
            if (pt.latitude > maxLat) maxLat = pt.latitude
            if (pt.longitude < minLon) minLon = pt.longitude
            if (pt.longitude > maxLon) maxLon = pt.longitude
        }

        val latSpan = (maxLat - minLat).coerceAtLeast(0.0025)
        val lonSpan = (maxLon - minLon).coerceAtLeast(0.0035)
        // Extra verticale marge zodat punten netjes tussen kop- en onderpaneel blijven
        val box = BoundingBox(
            (maxLat + latSpan * 0.65).coerceAtMost(85.0),
            (maxLon + lonSpan * 0.35).coerceAtMost(180.0),
            (minLat - latSpan * 0.85).coerceAtLeast(-85.0),
            (minLon - lonSpan * 0.35).coerceAtLeast(-180.0)
        )
        if (map.width > 0 && map.height > 0) {
            map.zoomToBoundingBox(box, animate, (32 * resources.displayMetrics.density).roundToInt())
            if (map.zoomLevelDouble > 17.5) {
                map.controller.setZoom(17.5)
            }
        } else {
            val center = GeoPoint((minLat + maxLat) / 2.0, (minLon + maxLon) / 2.0)
            map.controller.setZoom(15.5)
            map.controller.setCenter(center)
        }
    }

    private fun scheduleUtmGridUpdate(force: Boolean = false) {
        val map = binding.repositionMapView
        val center = map.mapCenter as? GeoPoint ?: return
        val box = map.boundingBox ?: return
        val zoom = map.zoomLevelDouble
        val key = String.format(
            Locale.US,
            "%.3f:%.3f:%.3f:%.3f:%.1f",
            box.latSouth,
            box.latNorth,
            box.lonWest,
            box.lonEast,
            zoom
        )
        if (!force && key == lastGridKey) return
        lastGridKey = key

        val samples = listOf(
            center,
            GeoPoint(box.latNorth, box.lonWest),
            GeoPoint(box.latNorth, box.lonEast),
            GeoPoint(box.latSouth, box.lonWest),
            GeoPoint(box.latSouth, box.lonEast)
        )
        val minLat = box.latSouth
        val maxLat = box.latNorth
        val minLon = box.lonWest
        val maxLon = box.lonEast

        gridJob?.cancel()
        gridJob = lifecycleScope.launch {
            val data = withContext(Dispatchers.Default) {
                computeUtmGridRenderData(
                    center = center,
                    screenSamples = samples,
                    minLat = minLat,
                    maxLat = maxLat,
                    minLon = minLon,
                    maxLon = maxLon,
                    zoomLevel = zoom
                )
            }
            if (!isFinishing && !isDestroyed && data != null) {
                utmGridOverlay.setRenderData(data)
                binding.repositionMapView.invalidate()
            }
        }
    }

    private suspend fun computeUtmGridRenderData(
        center: GeoPoint,
        screenSamples: List<GeoPoint>,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        zoomLevel: Double
    ): UtmGridRenderData? {
        val centerUtm = try {
            UTM.from(Point.point(center.longitude, center.latitude))
        } catch (_: Exception) {
            return null
        }

        val cells = ArrayList<UtmCellQuad>()
        val subGridSegments = ArrayList<GeoLineSegment>()
        val cellLabels = ArrayList<GridCellLabel>()
        val quadrantLabels = ArrayList<QuadrantLabel>()

        val zoneSamples = screenSamples.mapNotNull { pt ->
            try {
                UTM.from(Point.point(pt.longitude, pt.latitude))
            } catch (_: Exception) {
                null
            }
        }.toMutableList().apply { add(centerUtm) }
        val zoneGroups = zoneSamples.groupBy { it.zone to it.hemisphere }

        val centerEastingFloor = floor(centerUtm.easting / 1000.0) * 1000.0
        val centerNorthingFloor = floor(centerUtm.northing / 1000.0) * 1000.0
        val includeSubGrid = zoomLevel >= 13.0

        zoneGroups.forEach { (zoneKey, samples) ->
            currentCoroutineContext().ensureActive()
            val (zone, hemisphere) = zoneKey
            val firstEasting = floor(samples.minOf { it.easting } / 1000.0) * 1000.0 - 1000.0
            val lastEasting = floor(samples.maxOf { it.easting } / 1000.0) * 1000.0 + 1000.0
            val firstNorthing = floor(samples.minOf { it.northing } / 1000.0) * 1000.0 - 1000.0
            val lastNorthing = floor(samples.maxOf { it.northing } / 1000.0) * 1000.0 + 1000.0
            val colCount = ((lastEasting - firstEasting) / 1000.0).toInt() + 1
            val rowCount = ((lastNorthing - firstNorthing) / 1000.0).toInt() + 1
            if (colCount.toLong() * rowCount > 600L) return@forEach

            var e = firstEasting
            while (e <= lastEasting) {
                currentCoroutineContext().ensureActive()
                var n = firstNorthing
                while (n <= lastNorthing) {
                    try {
                        val sw = UTM(zone, hemisphere, e, n).toPoint()
                        val se = UTM(zone, hemisphere, e + 1000.0, n).toPoint()
                        val ne = UTM(zone, hemisphere, e + 1000.0, n + 1000.0).toPoint()
                        val nw = UTM(zone, hemisphere, e, n + 1000.0).toPoint()
                        val cellCenterUtm = UTM(zone, hemisphere, e + 500.0, n + 500.0)
                        val cellCenter = cellCenterUtm.toPoint()
                        val cellMgrs = cellCenterUtm.toMGRS()
                        val cellCode = UtmUtil.hokFor(cellMgrs)
                        val isCenter = centerUtm.zone == zone &&
                            centerEastingFloor == e &&
                            centerNorthingFloor == n

                        val southWest = GeoPoint(sw.latitude, sw.longitude)
                        val southEast = GeoPoint(se.latitude, se.longitude)
                        val northEast = GeoPoint(ne.latitude, ne.longitude)
                        val northWest = GeoPoint(nw.latitude, nw.longitude)
                        cells.add(UtmCellQuad(southWest, southEast, northEast, northWest, isCenter))

                        val centerGeo = GeoPoint(cellCenter.latitude, cellCenter.longitude)
                        if (centerGeo.latitude in minLat..maxLat &&
                            centerGeo.longitude in minLon..maxLon
                        ) {
                            cellLabels.add(
                                GridCellLabel(cellCode, centerGeo, southWest, southEast, isCenter)
                            )
                        }

                        if (includeSubGrid) {
                            val midSouth = UTM(zone, hemisphere, e + 500.0, n).toPoint()
                            val midNorth = UTM(zone, hemisphere, e + 500.0, n + 1000.0).toPoint()
                            val midWest = UTM(zone, hemisphere, e, n + 500.0).toPoint()
                            val midEast = UTM(zone, hemisphere, e + 1000.0, n + 500.0).toPoint()
                            subGridSegments.add(
                                GeoLineSegment(
                                    GeoPoint(midSouth.latitude, midSouth.longitude),
                                    GeoPoint(midNorth.latitude, midNorth.longitude),
                                    isCenter
                                )
                            )
                            subGridSegments.add(
                                GeoLineSegment(
                                    GeoPoint(midWest.latitude, midWest.longitude),
                                    GeoPoint(midEast.latitude, midEast.longitude),
                                    isCenter
                                )
                            )

                            val q1 = UTM(zone, hemisphere, e + 250.0, n + 750.0).toPoint()
                            val q2 = UTM(zone, hemisphere, e + 750.0, n + 750.0).toPoint()
                            val q3 = UTM(zone, hemisphere, e + 250.0, n + 250.0).toPoint()
                            val q4 = UTM(zone, hemisphere, e + 750.0, n + 250.0).toPoint()
                            quadrantLabels.add(
                                QuadrantLabel("1", GeoPoint(q1.latitude, q1.longitude), isCenter)
                            )
                            quadrantLabels.add(
                                QuadrantLabel("2", GeoPoint(q2.latitude, q2.longitude), isCenter)
                            )
                            quadrantLabels.add(
                                QuadrantLabel("3", GeoPoint(q3.latitude, q3.longitude), isCenter)
                            )
                            quadrantLabels.add(
                                QuadrantLabel("4", GeoPoint(q4.latitude, q4.longitude), isCenter)
                            )
                        }
                    } catch (_: Exception) {
                        // Sla eventuele randcellen over
                    }
                    n += 1000.0
                }
                e += 1000.0
            }
        }

        return UtmGridRenderData(cells, subGridSegments, cellLabels, quadrantLabels)
    }

    private fun resolveSubGridLineEffect(style: String): DashPathEffect? {
        return when (style.trim().lowercase(Locale.ROOT)) {
            "solid" -> null
            "dashed" -> DashPathEffect(floatArrayOf(12f, 10f), 0f)
            "long_dashed" -> DashPathEffect(floatArrayOf(24f, 12f), 0f)
            "dotted" -> DashPathEffect(floatArrayOf(4f, 8f), 0f)
            "dash_dot" -> DashPathEffect(floatArrayOf(16f, 8f, 4f, 8f), 0f)
            "dash_dot_dot" -> DashPathEffect(floatArrayOf(16f, 6f, 4f, 6f, 4f, 6f), 0f)
            else -> DashPathEffect(floatArrayOf(16f, 8f, 4f, 8f), 0f)
        }
    }

    private fun matchesSameStation(primary: ObservationEntity, candidate: ObservationEntity): Boolean {
        val pStation = resolveStationPointFromObservation(primary)
        val cStation = resolveStationPointFromObservation(candidate)
        if (pStation != null && cStation != null) {
            return ObservationGeometryHelper.distanceMeters(
                pStation.latitude,
                pStation.longitude,
                cStation.latitude,
                cStation.longitude
            ) <= STATION_PROXIMITY_METERS
        }
        if (primary.stationCode.isNotBlank() &&
            primary.stationCode.equals(candidate.stationCode, ignoreCase = true)
        ) {
            return true
        }
        return false
    }

    private fun isWithinStationProximity(obs: ObservationEntity, anchor: GeoPoint): Boolean {
        val pt = resolveStationPointFromObservation(obs) ?: return false
        return ObservationGeometryHelper.distanceMeters(
            anchor.latitude,
            anchor.longitude,
            pt.latitude,
            pt.longitude
        ) <= STATION_PROXIMITY_METERS
    }

    private fun resolveTargetPoint(obs: ObservationEntity): GeoPoint? {
        if (!obs.hasCoordinates) return null
        if (!ObservationGeometryHelper.isValidCoordinate(obs.latitude, obs.longitude)) return null
        if (obs.latitude == 0.0 && obs.longitude == 0.0) return null
        return GeoPoint(obs.latitude, obs.longitude)
    }

    private fun resolveStationPointFromObservation(obs: ObservationEntity): GeoPoint? {
        if (!obs.hasObserverCoordinates) return null
        if (!ObservationGeometryHelper.isValidCoordinate(obs.observerLatitude, obs.observerLongitude)) {
            return null
        }
        if (obs.observerLatitude == 0.0 && obs.observerLongitude == 0.0) return null
        return GeoPoint(obs.observerLatitude, obs.observerLongitude)
    }

    private fun resolveStationPointFromFieldVisit(visit: FieldSurveyVisitEntity?): GeoPoint? {
        if (visit == null) return null
        if (!ObservationGeometryHelper.isValidCoordinate(visit.stationLatitude, visit.stationLongitude)) {
            return null
        }
        if (visit.stationLatitude == 0.0 && visit.stationLongitude == 0.0) return null
        return GeoPoint(visit.stationLatitude, visit.stationLongitude)
    }

    private fun resolveStationPointFromStationVisit(sv: StationVisitEntity?): GeoPoint? {
        if (sv == null) return null
        if (!ObservationGeometryHelper.isValidCoordinate(sv.latitude, sv.longitude)) return null
        if (sv.latitude == 0.0 && sv.longitude == 0.0) return null
        return GeoPoint(sv.latitude, sv.longitude)
    }

    private fun formatUtmLabel(point: GeoPoint): String {
        val cell = UtmUtil.cellFor(point.latitude, point.longitude)
        return if (cell != null) {
            "${cell.hok} kw. ${cell.kwadrant.ifBlank { "-" }}"
        } else {
            "-"
        }
    }

    private fun computeBearingAndDistanceText(from: GeoPoint, to: GeoPoint): String {
        val results = FloatArray(2)
        Location.distanceBetween(from.latitude, from.longitude, to.latitude, to.longitude, results)
        val distance = results[0].toDouble().takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val rawBearing = results[1].toDouble()
        val heading = if (rawBearing.isFinite()) {
            ((rawBearing % 360.0) + 360.0) % 360.0
        } else {
            0.0
        }
        return ObservationGeometryHelper.formatDirectionAndDistance(heading, distance)
    }

    /**
     * Lichtgewicht Canvas-overlay voor het 1×1 km UTM-grid, 500 m subgrid, hokcodes en kwadrantnummers.
     */
    private class EditorUtmGridOverlay : Overlay() {
        private var renderData: UtmGridRenderData? = null
        private val p0 = ScreenPoint()
        private val p1 = ScreenPoint()
        private val p2 = ScreenPoint()
        private val p3 = ScreenPoint()

        private val otherCellsPath = Path()
        private val centerCellPath = Path()
        private val otherSubGridPath = Path()
        private val centerSubGridPath = Path()

        private val centerCellStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
        }
        private val otherCellStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        private val centerCellFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val subCenterStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        private val subOtherStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        private val codeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val codeHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val quadTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val quadHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        private var codeCenterColor: Int = Color.WHITE
        private var codeOtherColor: Int = Color.WHITE
        private var quadCenterColor: Int = Color.WHITE
        private var quadOtherColor: Int = Color.WHITE
        private var cachedDensity: Float = -1f

        fun setRenderData(data: UtmGridRenderData) {
            renderData = data
        }

        fun updateStyle(
            context: Context,
            lightBg: Boolean,
            dashEffect: DashPathEffect?,
            isRedLight: Boolean
        ) {
            if (isRedLight) {
                centerCellStrokePaint.color =
                    ContextCompat.getColor(context, R.color.map_grid_red_light_center)
                otherCellStrokePaint.color =
                    ContextCompat.getColor(context, R.color.map_grid_red_light_other)
                centerCellFillPaint.color =
                    ContextCompat.getColor(context, R.color.map_grid_red_light_fill)
                subCenterStrokePaint.color =
                    ContextCompat.getColor(context, R.color.map_subgrid_500m_red_light_center)
                subOtherStrokePaint.color =
                    ContextCompat.getColor(context, R.color.map_subgrid_500m_red_light_other)
                codeCenterColor =
                    ContextCompat.getColor(context, R.color.map_utm_code_red_light_center)
                codeOtherColor =
                    ContextCompat.getColor(context, R.color.map_utm_code_red_light_other)
                codeHaloPaint.color =
                    ContextCompat.getColor(context, R.color.map_utm_code_red_light_halo)
                quadCenterColor =
                    ContextCompat.getColor(context, R.color.map_quadrant_label_red_light_center)
                quadOtherColor =
                    ContextCompat.getColor(context, R.color.map_quadrant_label_red_light_other)
                quadHaloPaint.color =
                    ContextCompat.getColor(context, R.color.map_quadrant_label_red_light_halo)
            } else {
                centerCellStrokePaint.color = ContextCompat.getColor(
                    context,
                    if (lightBg) R.color.map_utm_code_light_center else R.color.map_quadrant_label_dark_center
                )
                otherCellStrokePaint.color = ContextCompat.getColor(
                    context,
                    if (lightBg) R.color.map_utm_code_light_other else R.color.map_quadrant_label_dark_other
                )
                centerCellFillPaint.color = Color.TRANSPARENT
                subCenterStrokePaint.color =
                    ContextCompat.getColor(context, R.color.map_subgrid_500m_center_stroke)
                subOtherStrokePaint.color =
                    ContextCompat.getColor(context, R.color.map_subgrid_500m_other_stroke)
                codeCenterColor = ContextCompat.getColor(
                    context,
                    if (lightBg) R.color.map_utm_code_light_center else R.color.map_utm_code_dark_center
                )
                codeOtherColor = ContextCompat.getColor(
                    context,
                    if (lightBg) R.color.map_utm_code_light_other else R.color.map_utm_code_dark_other
                )
                codeHaloPaint.color = ContextCompat.getColor(
                    context,
                    if (lightBg) R.color.map_utm_code_light_halo else R.color.map_utm_code_dark_halo
                )
                quadCenterColor = ContextCompat.getColor(
                    context,
                    if (lightBg) R.color.map_quadrant_label_light_center else R.color.map_quadrant_label_dark_center
                )
                quadOtherColor = ContextCompat.getColor(
                    context,
                    if (lightBg) R.color.map_quadrant_label_light_other else R.color.map_quadrant_label_dark_other
                )
                quadHaloPaint.color = ContextCompat.getColor(
                    context,
                    if (lightBg) R.color.map_quadrant_label_light_halo else R.color.map_quadrant_label_dark_halo
                )
            }
            subCenterStrokePaint.pathEffect = dashEffect
            subOtherStrokePaint.pathEffect = dashEffect
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val data = renderData ?: return
            val density = mapView.context.resources.displayMetrics.density
            if (density != cachedDensity) {
                cachedDensity = density
                val codeSize = mapView.context.resources.getDimension(R.dimen.map_utm_code_text_size)
                codeTextPaint.textSize = codeSize
                codeHaloPaint.textSize = codeSize
                codeHaloPaint.strokeWidth = 3.5f * density
                quadTextPaint.textSize = 13f * density
                quadHaloPaint.textSize = 13f * density
                quadHaloPaint.strokeWidth = 3f * density
            }

            val projection = mapView.projection
            otherCellsPath.reset()
            centerCellPath.reset()
            var hasOther = false
            var hasCenter = false

            for (i in 0 until data.cells.size) {
                val cell = data.cells[i]
                projection.toPixels(cell.southWest, p0)
                projection.toPixels(cell.southEast, p1)
                projection.toPixels(cell.northEast, p2)
                projection.toPixels(cell.northWest, p3)
                val target = if (cell.isCenterCell) {
                    hasCenter = true
                    centerCellPath
                } else {
                    hasOther = true
                    otherCellsPath
                }
                target.moveTo(p0.x.toFloat(), p0.y.toFloat())
                target.lineTo(p1.x.toFloat(), p1.y.toFloat())
                target.lineTo(p2.x.toFloat(), p2.y.toFloat())
                target.lineTo(p3.x.toFloat(), p3.y.toFloat())
                target.close()
            }
            if (hasOther) canvas.drawPath(otherCellsPath, otherCellStrokePaint)
            if (hasCenter) {
                if (centerCellFillPaint.color != Color.TRANSPARENT) {
                    canvas.drawPath(centerCellPath, centerCellFillPaint)
                }
                canvas.drawPath(centerCellPath, centerCellStrokePaint)
            }

            if (mapView.zoomLevelDouble >= 13.0) {
                otherSubGridPath.reset()
                centerSubGridPath.reset()
                var hasOtherSub = false
                var hasCenterSub = false
                for (i in 0 until data.subGridSegments.size) {
                    val seg = data.subGridSegments[i]
                    projection.toPixels(seg.start, p0)
                    projection.toPixels(seg.end, p1)
                    val target = if (seg.isCenterCell) {
                        hasCenterSub = true
                        centerSubGridPath
                    } else {
                        hasOtherSub = true
                        otherSubGridPath
                    }
                    target.moveTo(p0.x.toFloat(), p0.y.toFloat())
                    target.lineTo(p1.x.toFloat(), p1.y.toFloat())
                }
                if (hasOtherSub) canvas.drawPath(otherSubGridPath, subOtherStrokePaint)
                if (hasCenterSub) canvas.drawPath(centerSubGridPath, subCenterStrokePaint)
            }

            // 1×1 km UTM hokcodes
            for (i in 0 until data.cellLabels.size) {
                val label = data.cellLabels[i]
                projection.toPixels(label.southWest, p0)
                projection.toPixels(label.southEast, p1)
                val cellWidthPx = hypot(
                    (p1.x - p0.x).toDouble(),
                    (p1.y - p0.y).toDouble()
                )
                if (cellWidthPx < 70.0 * density) continue
                projection.toPixels(label.center, p2)
                codeTextPaint.color = if (label.isCenterCell) codeCenterColor else codeOtherColor
                canvas.drawText(label.code, p2.x.toFloat(), p2.y.toFloat(), codeHaloPaint)
                canvas.drawText(label.code, p2.x.toFloat(), p2.y.toFloat(), codeTextPaint)
            }

            // 500 m kwadrantnummers (1, 2, 3, 4)
            if (mapView.zoomLevelDouble >= 13.5) {
                for (i in 0 until data.quadrantLabels.size) {
                    val q = data.quadrantLabels[i]
                    projection.toPixels(q.position, p0)
                    quadTextPaint.color = if (q.isCenterCell) quadCenterColor else quadOtherColor
                    canvas.drawText(q.number, p0.x.toFloat(), p0.y.toFloat(), quadHaloPaint)
                    canvas.drawText(q.number, p0.x.toFloat(), p0.y.toFloat(), quadTextPaint)
                }
            }
        }
    }

    /**
     * Lichtgewicht Canvas-overlay voor afstandscirkels (100/250/500 m), ghost-markers met
     * verschuivingslijn & meter-badge, peilingspijlen, groene dashed pijlen (◄- - - -►),
     * afspeelplaats-marker en roepende exemplaar-markers.
     */
    private class RepositionElementsOverlay : Overlay() {
        private var mode: String = MODE_REPOSITION_OWLS
        private var activeStationPos: GeoPoint? = null
        private var originalStationPos: GeoPoint? = null
        private var stationModified: Boolean = false
        private var stationShiftMeters: Int = 0
        private var owls: List<EditableOwl> = emptyList()
        private var selectedOwlId: String? = null
        private var simultaneousEdges: List<ComputedSimultaneousEdge> = emptyList()

        private var isRedLight: Boolean = false
        private var cachedDensity: Float = -1f

        private val pStart = ScreenPoint()
        private val pEnd = ScreenPoint()
        private val pEdge = ScreenPoint()
        private val arrowPath = Path()
        private val checkPath = Path()

        private val distancesMeters = listOf(100.0, 250.0, 500.0)
        private val distanceLabels = listOf("100 m", "250 m", "500 m")

        // Afstandscirkels
        private val ringFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val ringStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val ringLabelHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val ringLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        // Ghost-marker + stippellijn verschuiving
        private val ghostLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val ghostFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val ghostStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // Peilingspijlen (standplaats -> exemplaar)
        private val bearingLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val bearingArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        // Groene dashed pijlen (◄- - - -►)
        private val simCasingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val simDashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val simArrowOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }
        private val simArrowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        // Standplaats & uilenmarkers
        private val stationFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val stationStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val stationCheckPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val selectionHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val selectionRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val owlFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val owlStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // Pill badges (labels & meter-badges)
        private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        private var colorCyanBright: Int = Color.CYAN
        private var colorGreen: Int = Color.GREEN
        private var colorOrange: Int = Color.YELLOW
        private var colorWhite: Int = Color.WHITE
        private var colorRedAccent: Int = Color.RED
        private var colorOwlDefault: Int = Color.RED

        fun updateState(
            mode: String,
            activeStationPos: GeoPoint?,
            originalStationPos: GeoPoint?,
            stationModified: Boolean,
            stationShiftMeters: Int,
            owls: List<EditableOwl>,
            selectedOwlId: String?,
            simultaneousEdges: List<ComputedSimultaneousEdge>
        ) {
            this.mode = mode
            this.activeStationPos = activeStationPos
            this.originalStationPos = originalStationPos
            this.stationModified = stationModified
            this.stationShiftMeters = stationShiftMeters
            this.owls = owls
            this.selectedOwlId = selectedOwlId
            this.simultaneousEdges = simultaneousEdges
        }

        fun updateStyle(context: Context, isRedLight: Boolean) {
            this.isRedLight = isRedLight
            colorCyanBright = ContextCompat.getColor(context, R.color.vt5_glass_cyan_bright)
            colorGreen = ContextCompat.getColor(context, R.color.vt5_green)
            colorOrange = ContextCompat.getColor(context, R.color.vt5_orange)
            colorWhite = ContextCompat.getColor(context, R.color.vt5_white)
            colorRedAccent = ContextCompat.getColor(context, R.color.night_vision_red_accent)
            colorOwlDefault = ContextCompat.getColor(context, R.color.vt5_red)

            if (isRedLight) {
                ringStrokePaint.color = ContextCompat.getColor(context, R.color.map_grid_red_light_center)
                ringFillPaint.color = ContextCompat.getColor(context, R.color.map_grid_red_light_fill)
                ringLabelPaint.color = ContextCompat.getColor(context, R.color.night_vision_red_chip_checked_text)
                ringLabelHaloPaint.color = ContextCompat.getColor(context, R.color.map_utm_code_red_light_halo)
                bearingLinePaint.color = ContextCompat.getColor(context, R.color.map_navigation_current_red_light)
                bearingArrowPaint.color = ContextCompat.getColor(context, R.color.map_navigation_current_red_light)
                simDashedPaint.color = ContextCompat.getColor(context, R.color.map_simultaneous_line_red_light)
                simArrowFillPaint.color = ContextCompat.getColor(context, R.color.map_simultaneous_line_red_light)
                simCasingPaint.color = ContextCompat.getColor(context, R.color.map_utm_code_red_light_halo)
                simArrowOutlinePaint.color = ContextCompat.getColor(context, R.color.map_utm_code_red_light_halo)
                stationFillPaint.color = ContextCompat.getColor(context, R.color.map_navigation_current_red_light)
                stationStrokePaint.color = ContextCompat.getColor(context, R.color.night_vision_red_chip_checked_text)
                stationCheckPaint.color = ContextCompat.getColor(context, R.color.night_vision_red_chip_checked_text)
                ghostLinePaint.color = ContextCompat.getColor(context, R.color.night_vision_red_chip_checked_text)
                ghostFillPaint.color = ContextCompat.getColor(context, R.color.map_grid_red_light_fill)
                ghostStrokePaint.color = ContextCompat.getColor(context, R.color.night_vision_red_chip_checked_text)
                badgeBgPaint.color = ContextCompat.getColor(context, R.color.map_utm_code_red_light_halo)
                badgeTextPaint.color = ContextCompat.getColor(context, R.color.night_vision_red_chip_checked_text)
            } else {
                ringStrokePaint.color = ContextCompat.getColor(context, R.color.map_distance_ring_stroke)
                ringFillPaint.color = ContextCompat.getColor(context, R.color.map_distance_ring_fill)
                ringLabelPaint.color = colorWhite
                ringLabelHaloPaint.color = ContextCompat.getColor(context, R.color.vt5_glass_overlay_bg_strong)
                bearingLinePaint.color = colorOrange
                bearingArrowPaint.color = colorOrange
                simDashedPaint.color = ContextCompat.getColor(context, R.color.map_simultaneous_line)
                simArrowFillPaint.color = ContextCompat.getColor(context, R.color.map_simultaneous_line)
                simCasingPaint.color = ContextCompat.getColor(context, R.color.vt5_glass_overlay_bg_strong)
                simArrowOutlinePaint.color = ContextCompat.getColor(context, R.color.vt5_glass_overlay_bg_strong)
                stationFillPaint.color =
                    ContextCompat.getColor(context, R.color.map_station_visited_observation)
                stationStrokePaint.color = colorWhite
                stationCheckPaint.color = colorWhite
                ghostLinePaint.color = colorCyanBright
                ghostFillPaint.color = ContextCompat.getColor(context, R.color.vt5_glass_subcard_bg)
                ghostStrokePaint.color = colorCyanBright
                badgeBgPaint.color = ContextCompat.getColor(context, R.color.vt5_glass_card_bg)
                badgeTextPaint.color = colorWhite
            }
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val density = mapView.context.resources.displayMetrics.density
            if (density != cachedDensity) {
                cachedDensity = density
                ringStrokePaint.strokeWidth = 2f * density
                ringStrokePaint.pathEffect = DashPathEffect(floatArrayOf(10f * density, 7f * density), 0f)
                ringLabelPaint.textSize = 11.5f * density
                ringLabelHaloPaint.textSize = 11.5f * density
                ringLabelHaloPaint.strokeWidth = 3.5f * density

                ghostLinePaint.strokeWidth = 2.6f * density
                ghostLinePaint.pathEffect = DashPathEffect(floatArrayOf(8f * density, 7f * density), 0f)
                ghostStrokePaint.strokeWidth = 2f * density

                bearingLinePaint.strokeWidth = 3.2f * density
                val simDash = DashPathEffect(floatArrayOf(12f * density, 9f * density), 0f)
                simCasingPaint.strokeWidth = 6.5f * density
                simCasingPaint.pathEffect = simDash
                simDashedPaint.strokeWidth = 4f * density
                simDashedPaint.pathEffect = simDash
                simArrowOutlinePaint.strokeWidth = 2f * density

                stationStrokePaint.strokeWidth = 2.2f * density
                stationCheckPaint.strokeWidth = 2.4f * density
                selectionRingPaint.strokeWidth = 2.5f * density
                owlStrokePaint.strokeWidth = 2.2f * density
                badgeBorderPaint.strokeWidth = 1.6f * density
                badgeTextPaint.textSize = 11.5f * density
            }

            val projection = mapView.projection

            // 1. Afstandscirkels (100 m, 250 m, 500 m) rond de actieve afspeelplaats
            activeStationPos?.let { center ->
                drawDistanceRings(canvas, projection, center, density)
            }

            // 2. Peilingspijlen (afspeelplaats -> elk roepend exemplaar)
            for (i in 0 until owls.size) {
                val owl = owls[i]
                val target = owl.currentPos ?: continue
                val origin = if (mode == MODE_REPOSITION_STATION) {
                    activeStationPos
                } else {
                    owl.observerPos ?: activeStationPos
                } ?: continue
                drawBearingArrow(canvas, projection, origin, target, density)
            }

            // 3. Groene dashed pijlen (◄- - - -►) tussen dichtstbijzijnde simultane exemplaren
            for (i in 0 until simultaneousEdges.size) {
                val edge = simultaneousEdges[i]
                drawSimultaneousArrow(
                    canvas,
                    projection,
                    GeoPoint(edge.fromLatitude, edge.fromLongitude),
                    GeoPoint(edge.toLatitude, edge.toLongitude),
                    density
                )
            }

            // 4. Ghost-markers + stippellijnen + meter-badges voor verschuivingen
            if (mode == MODE_REPOSITION_STATION && stationModified) {
                val orig = originalStationPos
                val curr = activeStationPos
                if (orig != null && curr != null) {
                    drawGhostShift(canvas, projection, orig, curr, "${stationShiftMeters} m", density)
                }
            } else if (mode == MODE_REPOSITION_OWLS) {
                for (i in 0 until owls.size) {
                    val owl = owls[i]
                    if (!owl.isModified) continue
                    val orig = owl.originalPos ?: continue
                    val curr = owl.currentPos ?: continue
                    drawGhostShift(canvas, projection, orig, curr, "${owl.shiftMeters} m", density)
                }
            }

            // 5. Afspeelplaats-marker (groene ✓-cirkel)
            activeStationPos?.let { station ->
                drawStationMarker(canvas, projection, station, density)
            }

            // 6. Roepende exemplaren-markers + labels
            for (i in 0 until owls.size) {
                val owl = owls[i]
                val pos = owl.currentPos ?: continue
                drawOwlMarker(canvas, projection, owl, pos, density)
            }
        }

        private fun drawDistanceRings(
            canvas: Canvas,
            projection: org.osmdroid.views.Projection,
            center: GeoPoint,
            density: Float
        ) {
            projection.toPixels(center, pStart)
            val cx = pStart.x.toFloat()
            val cy = pStart.y.toFloat()

            for (index in distancesMeters.indices) {
                val radiusMeters = distancesMeters[index]
                val eastPoint = center.destinationPoint(radiusMeters, 90.0)
                projection.toPixels(eastPoint, pEdge)
                val radiusPx = hypot(
                    (pEdge.x - pStart.x).toDouble(),
                    (pEdge.y - pStart.y).toDouble()
                ).toFloat()
                if (radiusPx < 4f) continue
                if (index == 0) {
                    canvas.drawCircle(cx, cy, radiusPx, ringFillPaint)
                }
                canvas.drawCircle(cx, cy, radiusPx, ringStrokePaint)
                val labelY = cy - radiusPx - 4f * density
                canvas.drawText(distanceLabels[index], cx, labelY, ringLabelHaloPaint)
                canvas.drawText(distanceLabels[index], cx, labelY, ringLabelPaint)
            }
        }

        private fun drawBearingArrow(
            canvas: Canvas,
            projection: org.osmdroid.views.Projection,
            from: GeoPoint,
            to: GeoPoint,
            density: Float
        ) {
            projection.toPixels(from, pStart)
            projection.toPixels(to, pEnd)
            val sx = pStart.x.toFloat()
            val sy = pStart.y.toFloat()
            val ex = pEnd.x.toFloat()
            val ey = pEnd.y.toFloat()
            val dx = ex - sx
            val dy = ey - sy
            val length = hypot(dx.toDouble(), dy.toDouble()).toFloat()
            if (length < 4f) return

            val unitX = dx / length
            val unitY = dy / length
            val retract = 11f * density
            val tipX = if (length > retract + 14f * density) ex - unitX * retract else ex
            val tipY = if (length > retract + 14f * density) ey - unitY * retract else ey

            canvas.drawLine(sx, sy, tipX, tipY, bearingLinePaint)

            val headLength = 13f * density
            val halfWidth = 6.5f * density
            val baseX = tipX - unitX * headLength
            val baseY = tipY - unitY * headLength
            val sideX = -unitY * halfWidth
            val sideY = unitX * halfWidth
            arrowPath.reset()
            arrowPath.moveTo(tipX, tipY)
            arrowPath.lineTo(baseX + sideX, baseY + sideY)
            arrowPath.lineTo(baseX - sideX, baseY - sideY)
            arrowPath.close()
            canvas.drawPath(arrowPath, bearingArrowPaint)
        }

        private fun drawSimultaneousArrow(
            canvas: Canvas,
            projection: org.osmdroid.views.Projection,
            from: GeoPoint,
            to: GeoPoint,
            density: Float
        ) {
            projection.toPixels(from, pStart)
            projection.toPixels(to, pEnd)
            val sx = pStart.x.toFloat()
            val sy = pStart.y.toFloat()
            val ex = pEnd.x.toFloat()
            val ey = pEnd.y.toFloat()
            val dx = ex - sx
            val dy = ey - sy
            val length = hypot(dx.toDouble(), dy.toDouble()).toFloat()
            if (length < 2f) return

            val simRetract = 12f * density
            val simHeadLength = 11f * density
            val simHalfWidth = 5.5f * density

            if (length > simRetract * 2f + 4f * density) {
                val unitX = dx / length
                val unitY = dy / length
                val tipAX = sx + unitX * simRetract
                val tipAY = sy + unitY * simRetract
                val tipBX = ex - unitX * simRetract
                val tipBY = ey - unitY * simRetract

                val lineInset = if (length > (simRetract + simHeadLength) * 2f) {
                    simHeadLength * 0.7f
                } else {
                    0f
                }
                val lineStartX = tipAX + unitX * lineInset
                val lineStartY = tipAY + unitY * lineInset
                val lineEndX = tipBX - unitX * lineInset
                val lineEndY = tipBY - unitY * lineInset

                canvas.drawLine(lineStartX, lineStartY, lineEndX, lineEndY, simCasingPaint)
                canvas.drawLine(lineStartX, lineStartY, lineEndX, lineEndY, simDashedPaint)

                drawSimHead(canvas, tipAX, tipAY, -unitX, -unitY, simHeadLength, simHalfWidth)
                drawSimHead(canvas, tipBX, tipBY, unitX, unitY, simHeadLength, simHalfWidth)
            } else {
                canvas.drawLine(sx, sy, ex, ey, simCasingPaint)
                canvas.drawLine(sx, sy, ex, ey, simDashedPaint)
            }
        }

        private fun drawSimHead(
            canvas: Canvas,
            tipX: Float,
            tipY: Float,
            dirX: Float,
            dirY: Float,
            headLength: Float,
            halfWidth: Float
        ) {
            val baseX = tipX - dirX * headLength
            val baseY = tipY - dirY * headLength
            val sideX = -dirY * halfWidth
            val sideY = dirX * halfWidth
            arrowPath.reset()
            arrowPath.moveTo(tipX, tipY)
            arrowPath.lineTo(baseX + sideX, baseY + sideY)
            arrowPath.lineTo(baseX - sideX, baseY - sideY)
            arrowPath.close()
            canvas.drawPath(arrowPath, simArrowOutlinePaint)
            canvas.drawPath(arrowPath, simArrowFillPaint)
        }

        private fun drawGhostShift(
            canvas: Canvas,
            projection: org.osmdroid.views.Projection,
            original: GeoPoint,
            current: GeoPoint,
            label: String,
            density: Float
        ) {
            projection.toPixels(original, pStart)
            projection.toPixels(current, pEnd)
            val ox = pStart.x.toFloat()
            val oy = pStart.y.toFloat()
            val cx = pEnd.x.toFloat()
            val cy = pEnd.y.toFloat()

            canvas.drawLine(ox, oy, cx, cy, ghostLinePaint)

            // Ghost-cirkel op de oude positie
            val ghostRadius = 7.5f * density
            canvas.drawCircle(ox, oy, ghostRadius, ghostFillPaint)
            canvas.drawCircle(ox, oy, ghostRadius, ghostStrokePaint)

            // Verschuiving in meters halverwege de stippellijn
            val distPx = hypot((cx - ox).toDouble(), (cy - oy).toDouble())
            if (distPx >= 26.0 * density) {
                val midX = (ox + cx) / 2f
                val midY = (oy + cy) / 2f - 10f * density
                drawBadgePill(
                    canvas = canvas,
                    centerX = midX,
                    centerY = midY,
                    text = label,
                    borderColor = if (isRedLight) colorRedAccent else colorCyanBright,
                    density = density
                )
            }
        }

        private fun drawStationMarker(
            canvas: Canvas,
            projection: org.osmdroid.views.Projection,
            station: GeoPoint,
            density: Float
        ) {
            projection.toPixels(station, pStart)
            val cx = pStart.x.toFloat()
            val cy = pStart.y.toFloat()

            if (mode == MODE_REPOSITION_STATION) {
                val accent = if (isRedLight) colorRedAccent else colorCyanBright
                selectionHaloPaint.color = Color.argb(64, Color.red(accent), Color.green(accent), Color.blue(accent))
                selectionRingPaint.color = accent
                canvas.drawCircle(cx, cy, 19f * density, selectionHaloPaint)
                canvas.drawCircle(cx, cy, 19f * density, selectionRingPaint)
            }

            val radius = 10.5f * density
            canvas.drawCircle(cx, cy, radius, stationFillPaint)
            canvas.drawCircle(cx, cy, radius, stationStrokePaint)

            // Groene ✓-vinkje
            checkPath.reset()
            checkPath.moveTo(cx - 4.2f * density, cy + 0.3f * density)
            checkPath.lineTo(cx - 1.0f * density, cy + 3.6f * density)
            checkPath.lineTo(cx + 4.8f * density, cy - 3.4f * density)
            canvas.drawPath(checkPath, stationCheckPaint)

            drawBadgePill(
                canvas = canvas,
                centerX = cx,
                centerY = cy + 23f * density,
                text = if (stationModified) "Afspeelplaats •" else "Afspeelplaats",
                borderColor = if (isRedLight) colorRedAccent else colorGreen,
                density = density
            )
        }

        private fun drawOwlMarker(
            canvas: Canvas,
            projection: org.osmdroid.views.Projection,
            owl: EditableOwl,
            pos: GeoPoint,
            density: Float
        ) {
            projection.toPixels(pos, pStart)
            val cx = pStart.x.toFloat()
            val cy = pStart.y.toFloat()

            val isSelected = mode == MODE_REPOSITION_OWLS && owl.entity.id == selectedOwlId
            val isMoved = owl.isModified

            if (isSelected) {
                val accent = if (isRedLight) colorRedAccent else colorCyanBright
                selectionHaloPaint.color =
                    Color.argb(72, Color.red(accent), Color.green(accent), Color.blue(accent))
                selectionRingPaint.color = accent
                canvas.drawCircle(cx, cy, 18f * density, selectionHaloPaint)
                canvas.drawCircle(cx, cy, 18f * density, selectionRingPaint)
            }

            owlFillPaint.color = when {
                isRedLight -> colorRedAccent
                isMoved -> colorGreen
                isSelected -> colorCyanBright
                else -> colorOwlDefault
            }
            owlStrokePaint.color = colorWhite

            val dotRadius = if (isSelected) 9.5f * density else 8f * density
            canvas.drawCircle(cx, cy, dotRadius, owlFillPaint)
            canvas.drawCircle(cx, cy, dotRadius, owlStrokePaint)

            val label = if (isMoved) "${owl.displayCode} •" else owl.displayCode
            val borderColor = when {
                isRedLight -> colorRedAccent
                isMoved -> colorGreen
                isSelected -> colorCyanBright
                owl.entity.simultaneous || owl.entity.simultaneousGroupId.isNotBlank() -> colorGreen
                else -> colorOrange
            }
            drawBadgePill(
                canvas = canvas,
                centerX = cx + 17f * density,
                centerY = cy - 16f * density,
                text = label,
                borderColor = borderColor,
                density = density
            )
        }

        private fun drawBadgePill(
            canvas: Canvas,
            centerX: Float,
            centerY: Float,
            text: String,
            borderColor: Int,
            density: Float
        ) {
            val padH = 6.5f * density
            val height = 19f * density
            val radius = height / 2f
            val textWidth = badgeTextPaint.measureText(text)
            val halfW = maxOf(radius, textWidth / 2f + padH)
            val halfH = height / 2f

            badgeBorderPaint.color = borderColor
            canvas.drawRoundRect(
                centerX - halfW,
                centerY - halfH,
                centerX + halfW,
                centerY + halfH,
                radius,
                radius,
                badgeBgPaint
            )
            canvas.drawRoundRect(
                centerX - halfW,
                centerY - halfH,
                centerX + halfW,
                centerY + halfH,
                radius,
                radius,
                badgeBorderPaint
            )
            val textYOffset = (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
            canvas.drawText(text, centerX, centerY - textYOffset, badgeTextPaint)
        }
    }
}
