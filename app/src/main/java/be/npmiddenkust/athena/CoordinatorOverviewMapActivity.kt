package be.npmiddenkust.athena

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.data.CoordinatorObservationEntity
import be.npmiddenkust.athena.data.CoordinatorSimultaneousLinkEntity
import be.npmiddenkust.athena.data.CoordinatorStationVisitEntity
import be.npmiddenkust.athena.data.CoordinatorSubmissionEntity
import be.npmiddenkust.athena.data.FieldSurveyVisitEntity
import be.npmiddenkust.athena.data.ObservationDataEvents
import be.npmiddenkust.athena.data.ObservationEntity
import be.npmiddenkust.athena.data.ObservationGeometryHelper
import be.npmiddenkust.athena.data.SimultaneousLinkBuilder
import be.npmiddenkust.athena.data.SimultaneousLinkEntity
import be.npmiddenkust.athena.data.SimultaneousNode
import be.npmiddenkust.athena.data.StationAnchorResolver
import be.npmiddenkust.athena.data.StationVisitEntity
import be.npmiddenkust.athena.data.SurveyDatabaseProvider
import be.npmiddenkust.athena.data.SurveyNightClock
import be.npmiddenkust.athena.data.SurveyRoundEntity
import be.npmiddenkust.athena.databinding.ActivityCoordinatorOverviewMapBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.TilesOverlay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class CoordinatorOverviewMapActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "CoordinatorOverviewMap"
        private const val OWN_OBSERVER_KEY = "__LOCAL_OWN_SURVEYS__"
        private const val HIT_RADIUS_DP = 36f
        private const val STATION_DEDUP_METERS = StationAnchorResolver.ANCHOR_RADIUS_METERS
        private const val DEFAULT_CENTER_LAT = 51.238
        private const val DEFAULT_CENTER_LON = 2.976
        private const val DEFAULT_ZOOM = 11.0
        private const val SINGLE_POINT_ZOOM = 15.5
        private const val POPUP_MAX_SCROLL_DP = 250f
        private const val POPUP_ANIM_DURATION_IN_MS = 200L
        private const val POPUP_ANIM_DURATION_OUT_MS = 150L

        private val DATE_DISPLAY_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT)
        private val TIME_DISPLAY_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

        /**
         * Kleurenpalet met hoog contrast per waarnemer (vermijdt #43A047 standplaats-groen
         * en #38BDF8 selectie-cyaan zodat elke laag op de kaart direct onderscheidbaar blijft).
         */
        private val OBSERVER_COLOR_PALETTE = intArrayOf(
            Color.parseColor("#F59E0B"), // Amber/goud (standaard voor eigen tellingen)
            Color.parseColor("#F43F5E"), // Koraalrood
            Color.parseColor("#A855F7"), // Violet
            Color.parseColor("#FB923C"), // Oranje
            Color.parseColor("#EC4899"), // Magenta
            Color.parseColor("#14B8A6"), // Zeegroen/teal
            Color.parseColor("#6366F1"), // Indigo
            Color.parseColor("#EAB308"), // Okergeel
            Color.parseColor("#0EA5E9"), // Hemelblauw
            Color.parseColor("#E11D48")  // Karmozijn
        )
    }

    private enum class MapLayerStyle {
        TOPO,
        DARK,
        SATELLITE
    }

    private data class YearOption(
        val year: Int?,
        val label: String
    )

    private data class ObserverOption(
        val observerKey: String?,
        val label: String
    )

    private data class OverviewObserverInfo(
        val observerKey: String,
        val displayName: String,
        val email: String,
        val isLocalOwn: Boolean,
        val colorInt: Int,
        val countedUtmCodes: List<String>
    )

    private data class OverviewObservation(
        val uniqueId: String,
        val observerKey: String,
        val observerName: String,
        val observerEmail: String,
        val isLocalOwn: Boolean,
        val colorInt: Int,
        val surveyYear: Int,
        val surveyDate: String,
        val roundNumber: Int,
        val observationCode: String,
        val observationTime: String,
        val observedAtMillis: Long,
        val species: String,
        val individualCount: Int,
        val behaviorType: String,
        val observationType: String,
        val simultaneous: Boolean,
        val simultaneousGroupId: String,
        val triggerPhase: String,
        val responseLatencySeconds: Int,
        val hasCoordinates: Boolean,
        val latitude: Double,
        val longitude: Double,
        val hasObserverCoordinates: Boolean,
        val observerLatitude: Double,
        val observerLongitude: Double,
        val utmCode: String,
        val utmQuadrant: String,
        val stationUtmCode: String,
        val headingDegrees: Double,
        val distanceMeters: Double,
        val hasDistance: Boolean,
        val directionAndDistance: String,
        val temperatureC: String,
        val precipitation: String,
        val cloudCover: String,
        val wind: String,
        val windBeaufort: Int,
        val windSpeedMs: Double,
        val moonPhase: String,
        val notes: String
    )

    private data class OverviewStationVisit(
        val uniqueId: String,
        val observerKey: String,
        val observerName: String,
        val isLocalOwn: Boolean,
        val surveyYear: Int,
        val roundNumber: Int,
        val utmCode: String,
        val quadrant: String,
        val surveyDate: String,
        val latitude: Double,
        val longitude: Double,
        val outcome: String
    )

    private data class OverviewSimultaneousLink(
        val observerKey: String,
        val simultaneousGroupId: String,
        val fromObsUniqueId: String,
        val toObsUniqueId: String,
        val fromLat: Double,
        val fromLon: Double,
        val toLat: Double,
        val toLon: Double,
        val distanceMeters: Double
    )

    private data class OverviewDataset(
        val observers: Map<String, OverviewObserverInfo>,
        val observations: List<OverviewObservation>,
        val stationVisits: List<OverviewStationVisit>,
        val simultaneousLinks: List<OverviewSimultaneousLink>,
        val availableYears: List<Int>,
        val hasLocalOwnData: Boolean
    )

    private data class RenderedQuadrantOverlay(
        val quadrant: Int,
        val roundNumber: Int,
        val corners: List<GeoPoint>
    )

    private data class RenderedUtmBlock(
        val utmCode: String,
        val corners: List<GeoPoint>,
        val center: GeoPoint,
        val hasObservations: Boolean,
        val observationCount: Int,
        val totalIndividuals: Int,
        val stationVisitCount: Int,
        val nullVisitCount: Int,
        val rounds: List<Int>,
        val years: List<Int>,
        val observerNames: List<String>,
        val speciesList: List<String>,
        val completedQuadrants: List<RenderedQuadrantOverlay> = emptyList()
    )

    private data class BearingArrow(
        val from: GeoPoint,
        val to: GeoPoint
    )

    private data class SimultaneousArrow(
        val from: GeoPoint,
        val to: GeoPoint,
        val distanceMeters: Double
    )

    private data class SimultaneousPartnerInfo(
        val partnerCode: String,
        val partnerSpecies: String,
        val distanceMeters: Double
    )

    private data class RenderedMarker(
        val observation: OverviewObservation,
        val position: GeoPoint
    )

    private data class RenderedOverviewState(
        val blocks: List<RenderedUtmBlock>,
        val stations: List<GeoPoint>,
        val bearingArrows: List<BearingArrow>,
        val simultaneousArrows: List<SimultaneousArrow>,
        val markers: List<RenderedMarker>,
        val simultaneousPartnersByObsId: Map<String, List<SimultaneousPartnerInfo>>,
        val boundingBox: BoundingBox?,
        val countedBlockCount: Int,
        val filteredObservationCount: Int,
        val totalIndividuals: Int,
        val activeObserverCount: Int
    )

    private sealed class PopupSelection {
        data class Observations(
            val candidates: List<OverviewObservation>,
            val index: Int
        ) : PopupSelection()

        data class UtmBlock(
            val block: RenderedUtmBlock
        ) : PopupSelection()
    }

    private lateinit var binding: ActivityCoordinatorOverviewMapBinding

    private val utmGeometryCache = ConcurrentHashMap<String, AssignedBlockGeometry>()
    private val countedBlocksOverlay = CountedUtmBlocksOverlay()
    private val connectionsAndStationsOverlay = OverviewConnectionsAndStationsOverlay()
    private val markersOverlay = OverviewMarkersOverlay(
        onMarkersTapped = { candidates -> handleMarkersTapped(candidates) },
        onUtmBlockTapped = { block -> handleUtmBlockTapped(block) },
        onEmptyTapped = { dismissPopup() }
    )

    private var dataset: OverviewDataset? = null
    private var renderedState: RenderedOverviewState? = null
    private var lastLoadedDataVersion: Long = -1L
    private var hasAutoFittedOnce: Boolean = false

    private var activeLayerStyle: MapLayerStyle = MapLayerStyle.TOPO
    private var selectedYear: Int? = null
    private var selectedObserverKey: String? = null
    private var selectedRound: Int? = null
    private var includeOwnSurveys: Boolean = true
    private var showStations: Boolean = true
    private var showArrows: Boolean = true
    private var isFilterPanelExpanded: Boolean = false
    private var isBindingFilters: Boolean = false

    private var yearOptions: List<YearOption> = emptyList()
    private var observerOptions: List<ObserverOption> = emptyList()

    private var currentPopupSelection: PopupSelection? = null

    private var loadDataJob: Job? = null
    private var renderComputeJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContext = applicationContext
        OfflineMapCacheManager.applyConfigurationDefaults(appContext)
        lifecycleScope.launch(Dispatchers.IO) {
            OfflineMapCacheManager.configure(appContext)
        }

        binding = ActivityCoordinatorOverviewMapBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applySystemBarInsets()
        setupMapView()
        setupTopBarAndFilters()
        setupPopupActions()
        loadOverviewDataset(autoFitWhenDone = true)
    }

    override fun onResume() {
        super.onResume()
        binding.coordinatorMapView.onResume()
        val currentVersion = ObservationDataEvents.dataVersion.value
        if (lastLoadedDataVersion != -1L && currentVersion != lastLoadedDataVersion) {
            loadOverviewDataset(autoFitWhenDone = false)
        }
    }

    override fun onPause() {
        binding.coordinatorMapView.onPause()
        NightVisionHelper.applyWindowNightDimming(window, redLightEnabled = false)
        super.onPause()
    }

    override fun onDestroy() {
        loadDataJob?.cancel()
        renderComputeJob?.cancel()
        binding.coordinatorMapView.onDetach()
        super.onDestroy()
    }

    private fun applySystemBarInsets() {
        val topCardBaseMargin = resources.displayMetrics.density.let { (10f * it).roundToInt() }
        val bottomPopupBaseMargin = resources.displayMetrics.density.let { (12f * it).roundToInt() }
        val emptyCardBaseMargin = resources.displayMetrics.density.let { (14f * it).roundToInt() }

        ViewCompat.setOnApplyWindowInsetsListener(binding.coordinatorMapRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())

            (binding.coordinatorTopBarCard.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.topMargin = bars.top + topCardBaseMargin
                lp.leftMargin = bars.left + topCardBaseMargin
                lp.rightMargin = bars.right + topCardBaseMargin
                binding.coordinatorTopBarCard.layoutParams = lp
            }
            (binding.coordinatorPopupContainer.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.bottomMargin = bars.bottom + bottomPopupBaseMargin
                lp.leftMargin = bars.left + topCardBaseMargin
                lp.rightMargin = bars.right + topCardBaseMargin
                binding.coordinatorPopupContainer.layoutParams = lp
            }
            (binding.coordinatorMapEmptyCard.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.bottomMargin = bars.bottom + emptyCardBaseMargin
                lp.leftMargin = bars.left + emptyCardBaseMargin
                lp.rightMargin = bars.right + emptyCardBaseMargin
                binding.coordinatorMapEmptyCard.layoutParams = lp
            }
            insets
        }
    }

    private fun setupMapView() {
        val mapView = binding.coordinatorMapView
        mapView.setMultiTouchControls(true)
        mapView.minZoomLevel = 7.0
        mapView.maxZoomLevel = 19.0
        mapView.controller.setZoom(DEFAULT_ZOOM)
        mapView.controller.setCenter(GeoPoint(DEFAULT_CENTER_LAT, DEFAULT_CENTER_LON))

        // Overlay-volgorde: 1) Getelde UTM-hokken, 2) Pijlen & standplaatsen, 3) Waarnemingsmarkers (+ tikafhandeling)
        mapView.overlays.clear()
        mapView.overlays.add(countedBlocksOverlay)
        mapView.overlays.add(connectionsAndStationsOverlay)
        mapView.overlays.add(markersOverlay)

        // Respecteer slimme dag/nacht-standaard bij openen
        val initialTheme = NightVisionHelper.resolveActiveMode(this)
        activeLayerStyle = if (initialTheme == NightVisionHelper.MapThemeMode.DAY) {
            MapLayerStyle.TOPO
        } else {
            MapLayerStyle.DARK
        }
        applyMapLayerStyle(activeLayerStyle)
    }

    private fun setupTopBarAndFilters() {
        binding.btnCoordinatorMapBack.setOnClickListener { finish() }

        binding.btnToggleFilters.setOnClickListener {
            setFilterPanelExpanded(!isFilterPanelExpanded)
        }

        binding.btnFitZoom.setOnClickListener {
            fitToVisibleBounds(animate = true, showEmptyToast = true)
        }

        isBindingFilters = true
        when (activeLayerStyle) {
            MapLayerStyle.TOPO -> binding.chipLayerTopo.isChecked = true
            MapLayerStyle.DARK -> binding.chipLayerDark.isChecked = true
            MapLayerStyle.SATELLITE -> binding.chipLayerSatellite.isChecked = true
        }
        isBindingFilters = false

        binding.chipGroupMapLayer.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isBindingFilters) return@setOnCheckedStateChangeListener
            val style = when (checkedIds.firstOrNull()) {
                R.id.chip_layer_dark -> MapLayerStyle.DARK
                R.id.chip_layer_satellite -> MapLayerStyle.SATELLITE
                else -> MapLayerStyle.TOPO
            }
            if (style != activeLayerStyle) {
                activeLayerStyle = style
                applyMapLayerStyle(style)
            }
        }

        binding.spinnerFilterYear.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (isBindingFilters) return
                val newYear = yearOptions.getOrNull(position)?.year
                if (newYear != selectedYear) {
                    selectedYear = newYear
                    recomputeVisibleMapState(autoFitAfter = false)
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        binding.spinnerFilterObserver.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (isBindingFilters) return
                val newKey = observerOptions.getOrNull(position)?.observerKey
                if (newKey != selectedObserverKey) {
                    selectedObserverKey = newKey
                    if (newKey == OWN_OBSERVER_KEY && !includeOwnSurveys) {
                        includeOwnSurveys = true
                        isBindingFilters = true
                        binding.chipToggleOwnSurveys.isChecked = true
                        isBindingFilters = false
                    }
                    recomputeVisibleMapState(autoFitAfter = false)
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        binding.chipGroupFilterRound.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isBindingFilters) return@setOnCheckedStateChangeListener
            val newRound = when (checkedIds.firstOrNull()) {
                R.id.chip_round_1 -> 1
                R.id.chip_round_2 -> 2
                R.id.chip_round_3 -> 3
                else -> null
            }
            if (newRound != selectedRound) {
                selectedRound = newRound
                recomputeVisibleMapState(autoFitAfter = false)
            }
        }

        binding.chipToggleOwnSurveys.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingFilters) return@setOnCheckedChangeListener
            includeOwnSurveys = isChecked
            if (!isChecked && selectedObserverKey == OWN_OBSERVER_KEY) {
                selectedObserverKey = null
            }
            dataset?.let { rebuildObserverSpinner(it) }
            recomputeVisibleMapState(autoFitAfter = false)
        }

        binding.chipToggleStations.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingFilters) return@setOnCheckedChangeListener
            showStations = isChecked
            connectionsAndStationsOverlay.setVisibilityFlags(showStations = showStations, showArrows = showArrows)
            updateFilterButtonLabel()
            binding.coordinatorMapView.invalidate()
        }

        binding.chipToggleArrows.setOnCheckedChangeListener { _, isChecked ->
            if (isBindingFilters) return@setOnCheckedChangeListener
            showArrows = isChecked
            connectionsAndStationsOverlay.setVisibilityFlags(showStations = showStations, showArrows = showArrows)
            updateFilterButtonLabel()
            binding.coordinatorMapView.invalidate()
        }
    }

    private fun setupPopupActions() {
        val popup = binding.coordinatorPopup
        popup.btnPopupClose.setOnClickListener { dismissPopup() }
        popup.btnPopupPrev.setOnClickListener { stepPopupCandidate(-1) }
        popup.btnPopupNext.setOnClickListener { stepPopupCandidate(+1) }
    }

    private fun setFilterPanelExpanded(expanded: Boolean) {
        isFilterPanelExpanded = expanded
        binding.coordinatorFilterPanel.isVisible = expanded
        updateFilterButtonLabel()
    }

    private fun updateFilterButtonLabel() {
        var activeCount = 0
        if (selectedYear != null) activeCount++
        if (selectedObserverKey != null) activeCount++
        if (selectedRound != null) activeCount++
        if (!showStations) activeCount++
        if (!showArrows) activeCount++
        val hasOwn = dataset?.hasLocalOwnData == true
        if (hasOwn && !includeOwnSurveys) activeCount++

        binding.btnToggleFilters.text = if (activeCount > 0) {
            getString(R.string.coordinator_map_filters_button_active_format, activeCount)
        } else {
            getString(R.string.coordinator_map_filters_button)
        }
    }

    private fun applyMapLayerStyle(style: MapLayerStyle) {
        val mapView = binding.coordinatorMapView
        val tilesOverlay = mapView.overlayManager.tilesOverlay
        when (style) {
            MapLayerStyle.TOPO -> {
                if (mapView.tileProvider.tileSource.name() != AthenaMapTileSources.openTopoMap.name()) {
                    mapView.setTileSource(AthenaMapTileSources.openTopoMap)
                }
                tilesOverlay.setColorFilter(null)
                tilesOverlay.loadingBackgroundColor = Color.rgb(216, 208, 208)
                tilesOverlay.loadingLineColor = Color.rgb(200, 192, 192)
                mapView.setBackgroundColor(Color.rgb(216, 208, 208))
            }
            MapLayerStyle.DARK -> {
                if (mapView.tileProvider.tileSource.name() != TileSourceFactory.MAPNIK.name()) {
                    mapView.setTileSource(TileSourceFactory.MAPNIK)
                }
                tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
                tilesOverlay.loadingBackgroundColor = Color.rgb(14, 18, 24)
                tilesOverlay.loadingLineColor = Color.rgb(30, 38, 48)
                mapView.setBackgroundColor(Color.rgb(14, 18, 24))
            }
            MapLayerStyle.SATELLITE -> {
                if (mapView.tileProvider.tileSource.name() != AthenaMapTileSources.satellite.name()) {
                    mapView.setTileSource(AthenaMapTileSources.satellite)
                }
                tilesOverlay.setColorFilter(null)
                tilesOverlay.loadingBackgroundColor = Color.rgb(14, 18, 24)
                tilesOverlay.loadingLineColor = Color.rgb(30, 38, 48)
                mapView.setBackgroundColor(Color.rgb(14, 18, 24))
            }
        }
        mapView.invalidate()
    }

    // -------------------------------------------------------------------------
    // Gecombineerde datalaag laden op Dispatchers.IO
    // -------------------------------------------------------------------------

    private fun loadOverviewDataset(autoFitWhenDone: Boolean) {
        loadDataJob?.cancel()
        binding.coordinatorMapLoadingContainer.isVisible = true

        val appContext = applicationContext
        loadDataJob = lifecycleScope.launch {
            try {
                val dataVersion = ObservationDataEvents.dataVersion.value
                val loaded = withContext(Dispatchers.IO) {
                    buildOverviewDataset(appContext)
                }
                if (isFinishing || isDestroyed) return@launch

                lastLoadedDataVersion = dataVersion
                dataset = loaded

                // Standaard AAN als de projectverantwoordelijke zelf lokale tellingen heeft
                if (!hasAutoFittedOnce) {
                    includeOwnSurveys = loaded.hasLocalOwnData
                }

                isBindingFilters = true
                binding.chipToggleOwnSurveys.isVisible = loaded.hasLocalOwnData
                binding.chipToggleOwnSurveys.isChecked = includeOwnSurveys
                isBindingFilters = false

                rebuildYearSpinner(loaded)
                rebuildObserverSpinner(loaded)

                recomputeVisibleMapState(autoFitAfter = autoFitWhenDone || !hasAutoFittedOnce)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Laden van totaalkaart-dataset mislukt", e)
                if (!isFinishing && !isDestroyed) {
                    binding.coordinatorMapLoadingContainer.isVisible = false
                    Toast.makeText(
                        this@CoordinatorOverviewMapActivity,
                        getString(R.string.coordinator_map_load_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private suspend fun buildOverviewDataset(context: Context): OverviewDataset {
        val profile = UserProfileStore.read(context)
        val ownDisplayName = profile.fullName.trim().ifBlank {
            context.getString(R.string.coordinator_map_own_survey_label)
        }
        val ownEmail = profile.email.trim()

        return SurveyDatabaseProvider.withDb(context) { db ->
            val coordinatorDao = db.coordinatorDao()
            val surveyDao = db.surveyDao()

            val submissions: List<CoordinatorSubmissionEntity> = coordinatorDao.getAllSubmissions()
            val coordObservations: List<CoordinatorObservationEntity> = coordinatorDao.getAllCoordinatorObservations()
            val coordStationVisits: List<CoordinatorStationVisitEntity> = coordinatorDao.getAllCoordinatorStationVisits()
            val coordLinks: List<CoordinatorSimultaneousLinkEntity> = coordinatorDao.getAllCoordinatorSimultaneousLinks()

            val localObservations: List<ObservationEntity> = surveyDao.getAllObservations()
            val localStationVisits: List<StationVisitEntity> = surveyDao.getAllStationVisits()
            val localFieldVisits: List<FieldSurveyVisitEntity> = surveyDao.getAllFieldSurveyVisits()
            val localRounds: List<SurveyRoundEntity> = surveyDao.getAllSurveyRounds()
            val localLinks: List<SimultaneousLinkEntity> = surveyDao.getAllSimultaneousLinks()

            val hasLocalData = localObservations.isNotEmpty() || localStationVisits.isNotEmpty()

            val observers = LinkedHashMap<String, OverviewObserverInfo>()
            var nextPaletteIndex = 0
            if (hasLocalData) {
                val ownCountedCodes = linkedSetOf<String>()
                localObservations.forEach { obs ->
                    val code = AthenaExchangeManager.normalizeUtmDisplayCode(
                        obs.stationUtmCode.ifBlank { obs.utmCode }
                    )
                    if (code.isNotEmpty()) ownCountedCodes += code
                }
                localStationVisits.forEach { visit ->
                    val code = AthenaExchangeManager.normalizeUtmDisplayCode(visit.utmCode)
                    if (code.isNotEmpty()) ownCountedCodes += code
                }
                observers[OWN_OBSERVER_KEY] = OverviewObserverInfo(
                    observerKey = OWN_OBSERVER_KEY,
                    displayName = ownDisplayName,
                    email = ownEmail,
                    isLocalOwn = true,
                    colorInt = OBSERVER_COLOR_PALETTE[0],
                    countedUtmCodes = ownCountedCodes.sorted()
                )
                nextPaletteIndex = 1
            }

            // Consistente kleurtoewijzing op gesorteerde observerKey
            val sortedSubmissions = submissions.sortedWith(
                compareBy<CoordinatorSubmissionEntity>(
                    { it.observerName.lowercase(Locale.ROOT) },
                    { it.observerKey }
                )
            )
            sortedSubmissions.forEach { sub ->
                val color = OBSERVER_COLOR_PALETTE[nextPaletteIndex++ % OBSERVER_COLOR_PALETTE.size]
                val countedCodes = CoordinatorImportManager.parseStringArrayJson(sub.countedUtmBlocksJson)
                    .map { AthenaExchangeManager.normalizeUtmDisplayCode(it) }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .sorted()
                observers[sub.observerKey] = OverviewObserverInfo(
                    observerKey = sub.observerKey,
                    displayName = sub.observerName.trim().ifBlank { sub.observerKey },
                    email = sub.observerEmail.trim(),
                    isLocalOwn = false,
                    colorInt = color,
                    countedUtmCodes = countedCodes
                )
            }

            val allObservations = ArrayList<OverviewObservation>(coordObservations.size + localObservations.size)
            val allStations = ArrayList<OverviewStationVisit>(coordStationVisits.size + localStationVisits.size)
            val allLinks = ArrayList<OverviewSimultaneousLink>(coordLinks.size + localLinks.size)
            val years = linkedSetOf<Int>()

            // Lookup-map voor het oplossen van simultane link-ID's per waarnemer
            val coordObsLookup = HashMap<Pair<String, String>, OverviewObservation>()

            coordObservations.forEach { entity ->
                val obsInfo = observers[entity.observerKey]
                val color = obsInfo?.colorInt ?: OBSERVER_COLOR_PALETTE[1]
                val uniqueId = "coord:${entity.id}"
                val normUtm = AthenaExchangeManager.normalizeUtmDisplayCode(entity.utmCode)
                val normStationUtm = AthenaExchangeManager.normalizeUtmDisplayCode(entity.stationUtmCode)
                val resolvedYear = resolveYear(entity.surveyYear, entity.surveyDate, entity.observedAtMillis)
                if (resolvedYear > 0) years += resolvedYear

                val item = OverviewObservation(
                    uniqueId = uniqueId,
                    observerKey = entity.observerKey,
                    observerName = entity.observerName.trim()
                        .ifBlank { obsInfo?.displayName ?: entity.observerKey },
                    observerEmail = obsInfo?.email.orEmpty(),
                    isLocalOwn = false,
                    colorInt = color,
                    surveyYear = resolvedYear,
                    surveyDate = entity.surveyDate.trim().ifBlank {
                        if (entity.observedAtMillis > 0L) {
                            SurveyNightClock.surveyNightDate(entity.observedAtMillis)
                        } else {
                            ""
                        }
                    },
                    roundNumber = entity.roundNumber,
                    observationCode = entity.observationCode.trim(),
                    observationTime = entity.observationTime.trim().ifBlank {
                        formatTimeFromMillis(entity.observedAtMillis)
                    },
                    observedAtMillis = entity.observedAtMillis,
                    species = entity.species.trim().ifBlank { "Steenuil" },
                    individualCount = entity.individualCount.coerceAtLeast(1),
                    behaviorType = entity.behaviorType.trim(),
                    observationType = entity.observationType.trim(),
                    simultaneous = entity.simultaneous,
                    simultaneousGroupId = entity.simultaneousGroupId.trim(),
                    triggerPhase = entity.triggerPhase.trim(),
                    responseLatencySeconds = entity.responseLatencySeconds,
                    hasCoordinates = entity.hasCoordinates &&
                        ObservationGeometryHelper.isValidCoordinate(entity.latitude, entity.longitude),
                    latitude = entity.latitude,
                    longitude = entity.longitude,
                    hasObserverCoordinates = entity.hasObserverCoordinates &&
                        ObservationGeometryHelper.isValidCoordinate(
                            entity.observerLatitude,
                            entity.observerLongitude
                        ),
                    observerLatitude = entity.observerLatitude,
                    observerLongitude = entity.observerLongitude,
                    utmCode = normUtm,
                    utmQuadrant = entity.utmQuadrant.trim(),
                    stationUtmCode = normStationUtm,
                    headingDegrees = entity.headingDegrees,
                    distanceMeters = entity.distanceMeters,
                    hasDistance = entity.hasDistance,
                    directionAndDistance = entity.directionAndDistance.trim(),
                    temperatureC = entity.temperatureC.trim(),
                    precipitation = entity.precipitation.trim(),
                    cloudCover = entity.cloudCover.trim(),
                    wind = entity.wind.trim(),
                    windBeaufort = entity.windBeaufort,
                    windSpeedMs = entity.windSpeedMs,
                    moonPhase = entity.moonPhase.trim(),
                    notes = entity.notes.trim()
                )
                allObservations += item
                coordObsLookup[entity.observerKey to entity.id] = item
                if (entity.originalObservationId.isNotBlank()) {
                    coordObsLookup[entity.observerKey to entity.originalObservationId] = item
                }
            }

            coordStationVisits.forEach { entity ->
                val obsInfo = observers[entity.observerKey]
                val normUtm = AthenaExchangeManager.normalizeUtmDisplayCode(entity.utmCode)
                val resolvedYear = resolveYear(entity.surveyYear, entity.surveyDate, entity.startedAtMillis)
                if (resolvedYear > 0) years += resolvedYear

                allStations += OverviewStationVisit(
                    uniqueId = "coord-sv:${entity.id}",
                    observerKey = entity.observerKey,
                    observerName = entity.observerName.trim()
                        .ifBlank { obsInfo?.displayName ?: entity.observerKey },
                    isLocalOwn = false,
                    surveyYear = resolvedYear,
                    roundNumber = entity.roundNumber,
                    utmCode = normUtm,
                    quadrant = entity.quadrant.trim(),
                    surveyDate = entity.surveyDate.trim(),
                    latitude = entity.latitude,
                    longitude = entity.longitude,
                    outcome = entity.outcome.trim()
                )
            }

            val explicitLinkGroups = HashSet<Pair<String, String>>()
            coordLinks.forEach { link ->
                val fromObs = coordObsLookup[link.observerKey to link.fromObservationId]
                val toObs = coordObsLookup[link.observerKey to link.toObservationId]
                val fromLat = if (ObservationGeometryHelper.isValidCoordinate(link.fromLatitude, link.fromLongitude)) {
                    link.fromLatitude
                } else {
                    fromObs?.latitude ?: Double.NaN
                }
                val fromLon = if (ObservationGeometryHelper.isValidCoordinate(link.fromLatitude, link.fromLongitude)) {
                    link.fromLongitude
                } else {
                    fromObs?.longitude ?: Double.NaN
                }
                val toLat = if (ObservationGeometryHelper.isValidCoordinate(link.toLatitude, link.toLongitude)) {
                    link.toLatitude
                } else {
                    toObs?.latitude ?: Double.NaN
                }
                val toLon = if (ObservationGeometryHelper.isValidCoordinate(link.toLatitude, link.toLongitude)) {
                    link.toLongitude
                } else {
                    toObs?.longitude ?: Double.NaN
                }
                if (!ObservationGeometryHelper.isValidCoordinate(fromLat, fromLon) ||
                    !ObservationGeometryHelper.isValidCoordinate(toLat, toLon)
                ) {
                    return@forEach
                }
                val dist = if (link.distanceMeters.isFinite() && link.distanceMeters > 0.0) {
                    link.distanceMeters
                } else {
                    ObservationGeometryHelper.distanceMeters(fromLat, fromLon, toLat, toLon)
                }
                allLinks += OverviewSimultaneousLink(
                    observerKey = link.observerKey,
                    simultaneousGroupId = link.simultaneousGroupId.trim(),
                    fromObsUniqueId = fromObs?.uniqueId ?: "coord:${link.fromObservationId}",
                    toObsUniqueId = toObs?.uniqueId ?: "coord:${link.toObservationId}",
                    fromLat = fromLat,
                    fromLon = fromLon,
                    toLat = toLat,
                    toLon = toLon,
                    distanceMeters = dist
                )
                if (link.simultaneousGroupId.isNotBlank()) {
                    explicitLinkGroups += (link.observerKey to link.simultaneousGroupId.trim())
                }
            }

            // Lokale gegevens van de projectverantwoordelijke zelf
            if (hasLocalData) {
                val ownInfo = observers[OWN_OBSERVER_KEY]!!
                val fieldVisitsById = localFieldVisits.associateBy { it.id }
                val roundsById = localRounds.associateBy { it.id }
                val localObsLookup = HashMap<String, OverviewObservation>()

                localObservations.forEach { entity ->
                    val fieldVisit = entity.visitId?.let { fieldVisitsById[it] }
                    val round = roundsById[entity.roundId]
                    val refMillis = entity.observedAtMillis.takeIf { it > 0L } ?: entity.createdAtMillis
                    val surveyDate = fieldVisit?.surveyDate?.takeIf { it.isNotBlank() }
                        ?: if (refMillis > 0L) SurveyNightClock.surveyNightDate(refMillis) else round?.surveyDate.orEmpty()
                    val resolvedYear = fieldVisit?.surveyYear?.takeIf { it > 0 }
                        ?: round?.surveyYear?.takeIf { it > 0 }
                        ?: resolveYear(0, surveyDate, refMillis)
                    if (resolvedYear > 0) years += resolvedYear

                    val resolvedRound = entity.roundNumber.takeIf { it > 0 }
                        ?: fieldVisit?.roundNumber?.takeIf { it > 0 }
                        ?: round?.roundNumber?.takeIf { it > 0 }
                        ?: 0

                    val normUtm = AthenaExchangeManager.normalizeUtmDisplayCode(entity.utmCode)
                    val normStationUtm = AthenaExchangeManager.normalizeUtmDisplayCode(
                        entity.stationUtmCode.ifBlank { fieldVisit?.utmCode.orEmpty() }
                    )

                    val uniqueId = "local:${entity.id}"
                    val item = OverviewObservation(
                        uniqueId = uniqueId,
                        observerKey = OWN_OBSERVER_KEY,
                        observerName = ownInfo.displayName,
                        observerEmail = ownInfo.email,
                        isLocalOwn = true,
                        colorInt = ownInfo.colorInt,
                        surveyYear = resolvedYear,
                        surveyDate = surveyDate,
                        roundNumber = resolvedRound,
                        observationCode = entity.observationCode.trim(),
                        observationTime = entity.observationTime.trim().ifBlank {
                            formatTimeFromMillis(refMillis)
                        },
                        observedAtMillis = refMillis,
                        species = entity.species.trim().ifBlank { "Steenuil" },
                        individualCount = entity.individualCount.coerceAtLeast(1),
                        behaviorType = entity.behaviorType.trim(),
                        observationType = entity.observationType.trim(),
                        simultaneous = entity.simultaneous,
                        simultaneousGroupId = entity.simultaneousGroupId.trim(),
                        triggerPhase = entity.triggerPhase.trim(),
                        responseLatencySeconds = entity.responseLatencySeconds,
                        hasCoordinates = entity.hasCoordinates &&
                            ObservationGeometryHelper.isValidCoordinate(entity.latitude, entity.longitude),
                        latitude = entity.latitude,
                        longitude = entity.longitude,
                        hasObserverCoordinates = entity.hasObserverCoordinates &&
                            ObservationGeometryHelper.isValidCoordinate(
                                entity.observerLatitude,
                                entity.observerLongitude
                            ),
                        observerLatitude = entity.observerLatitude,
                        observerLongitude = entity.observerLongitude,
                        utmCode = normUtm,
                        utmQuadrant = entity.utmQuadrant.trim(),
                        stationUtmCode = normStationUtm,
                        headingDegrees = entity.headingDegrees,
                        distanceMeters = entity.distanceMeters,
                        hasDistance = entity.hasDistance,
                        directionAndDistance = entity.directionAndDistance.trim(),
                        temperatureC = entity.temperatureC.trim(),
                        precipitation = entity.precipitation.trim(),
                        cloudCover = entity.cloudCover.trim(),
                        wind = entity.wind.trim(),
                        windBeaufort = entity.windBeaufort,
                        windSpeedMs = entity.windSpeedMs,
                        moonPhase = entity.moonPhase.trim(),
                        notes = entity.notes.trim()
                    )
                    allObservations += item
                    localObsLookup[entity.id] = item
                }

                localStationVisits.forEach { entity ->
                    val fieldVisit = entity.visitId?.let { fieldVisitsById[it] }
                    val normUtm = AthenaExchangeManager.normalizeUtmDisplayCode(
                        entity.utmCode.ifBlank { fieldVisit?.utmCode.orEmpty() }
                    )
                    val surveyDate = entity.surveyDate.trim().ifBlank { fieldVisit?.surveyDate.orEmpty() }
                    val resolvedYear = entity.surveyYear.takeIf { it > 0 }
                        ?: fieldVisit?.surveyYear?.takeIf { it > 0 }
                        ?: resolveYear(0, surveyDate, entity.startedAtMillis)
                    if (resolvedYear > 0) years += resolvedYear

                    val resolvedRound = entity.roundNumber.takeIf { it > 0 }
                        ?: fieldVisit?.roundNumber?.takeIf { it > 0 }
                        ?: 0

                    allStations += OverviewStationVisit(
                        uniqueId = "local-sv:${entity.id}",
                        observerKey = OWN_OBSERVER_KEY,
                        observerName = ownInfo.displayName,
                        isLocalOwn = true,
                        surveyYear = resolvedYear,
                        roundNumber = resolvedRound,
                        utmCode = normUtm,
                        quadrant = entity.quadrant.trim(),
                        surveyDate = surveyDate,
                        latitude = entity.latitude,
                        longitude = entity.longitude,
                        outcome = entity.outcome.trim()
                    )
                }

                localLinks.forEach { link ->
                    val fromObs = localObsLookup[link.fromObservationId]
                    val toObs = localObsLookup[link.toObservationId]
                    val fromLat = if (ObservationGeometryHelper.isValidCoordinate(link.fromLatitude, link.fromLongitude)) {
                        link.fromLatitude
                    } else {
                        fromObs?.latitude ?: Double.NaN
                    }
                    val fromLon = if (ObservationGeometryHelper.isValidCoordinate(link.fromLatitude, link.fromLongitude)) {
                        link.fromLongitude
                    } else {
                        fromObs?.longitude ?: Double.NaN
                    }
                    val toLat = if (ObservationGeometryHelper.isValidCoordinate(link.toLatitude, link.toLongitude)) {
                        link.toLatitude
                    } else {
                        toObs?.latitude ?: Double.NaN
                    }
                    val toLon = if (ObservationGeometryHelper.isValidCoordinate(link.toLatitude, link.toLongitude)) {
                        link.toLongitude
                    } else {
                        toObs?.longitude ?: Double.NaN
                    }
                    if (!ObservationGeometryHelper.isValidCoordinate(fromLat, fromLon) ||
                        !ObservationGeometryHelper.isValidCoordinate(toLat, toLon)
                    ) {
                        return@forEach
                    }
                    val dist = if (link.distanceMeters.isFinite() && link.distanceMeters > 0.0) {
                        link.distanceMeters
                    } else {
                        ObservationGeometryHelper.distanceMeters(fromLat, fromLon, toLat, toLon)
                    }
                    allLinks += OverviewSimultaneousLink(
                        observerKey = OWN_OBSERVER_KEY,
                        simultaneousGroupId = link.simultaneousGroupId.trim(),
                        fromObsUniqueId = fromObs?.uniqueId ?: "local:${link.fromObservationId}",
                        toObsUniqueId = toObs?.uniqueId ?: "local:${link.toObservationId}",
                        fromLat = fromLat,
                        fromLon = fromLon,
                        toLat = toLat,
                        toLon = toLon,
                        distanceMeters = dist
                    )
                    if (link.simultaneousGroupId.isNotBlank()) {
                        explicitLinkGroups += (OWN_OBSERVER_KEY to link.simultaneousGroupId.trim())
                    }
                }
            }

            // Fallback via SimultaneousLinkBuilder voor simultane groepen zonder opgeslagen linkrijen
            val groupedSimultaneous = allObservations
                .filter { it.simultaneous && it.simultaneousGroupId.isNotBlank() && it.hasCoordinates }
                .groupBy { it.observerKey to it.simultaneousGroupId }

            groupedSimultaneous.forEach { (groupKey, members) ->
                if (groupKey in explicitLinkGroups || members.size < 2) return@forEach
                val nodes = members.map { obs ->
                    SimultaneousNode(obs.uniqueId, obs.latitude, obs.longitude)
                }
                val computedEdges = SimultaneousLinkBuilder.computeNearestEdges(nodes)
                computedEdges.forEach { edge ->
                    allLinks += OverviewSimultaneousLink(
                        observerKey = groupKey.first,
                        simultaneousGroupId = groupKey.second,
                        fromObsUniqueId = edge.fromId,
                        toObsUniqueId = edge.toId,
                        fromLat = edge.fromLatitude,
                        fromLon = edge.fromLongitude,
                        toLat = edge.toLatitude,
                        toLon = edge.toLongitude,
                        distanceMeters = edge.distanceMeters
                    )
                }
            }

            OverviewDataset(
                observers = observers,
                observations = allObservations,
                stationVisits = allStations,
                simultaneousLinks = allLinks,
                availableYears = years.sortedDescending(),
                hasLocalOwnData = hasLocalData
            )
        }
    }

    // -------------------------------------------------------------------------
    // Spinners (donkere Glassmorph dropdowns — NOOIT standaard wit)
    // -------------------------------------------------------------------------

    private fun rebuildYearSpinner(data: OverviewDataset) {
        val options = buildList {
            add(YearOption(null, getString(R.string.coordinator_map_year_all)))
            data.availableYears.forEach { year ->
                add(YearOption(year, year.toString()))
            }
        }
        yearOptions = options
        if (selectedYear != null && options.none { it.year == selectedYear }) {
            selectedYear = null
        }

        isBindingFilters = true
        binding.spinnerFilterYear.adapter = createGlassSpinnerAdapter(
            spinner = binding.spinnerFilterYear,
            items = options,
            labelOf = { it.label }
        )
        val idx = options.indexOfFirst { it.year == selectedYear }.coerceAtLeast(0)
        binding.spinnerFilterYear.setSelection(idx, false)
        isBindingFilters = false
    }

    private fun rebuildObserverSpinner(data: OverviewDataset) {
        val options = buildList {
            add(ObserverOption(null, getString(R.string.coordinator_map_observer_all)))
            if (data.hasLocalOwnData && includeOwnSurveys) {
                val own = data.observers[OWN_OBSERVER_KEY]
                val label = if (own != null && own.displayName != getString(R.string.coordinator_map_own_survey_label)) {
                    "${getString(R.string.coordinator_map_own_surveys_option)} (${own.displayName})"
                } else {
                    getString(R.string.coordinator_map_own_surveys_option)
                }
                add(ObserverOption(OWN_OBSERVER_KEY, label))
            }
            data.observers.values
                .filter { !it.isLocalOwn }
                .forEach { info ->
                    add(ObserverOption(info.observerKey, info.displayName))
                }
        }
        observerOptions = options
        if (selectedObserverKey != null && options.none { it.observerKey == selectedObserverKey }) {
            selectedObserverKey = null
        }

        isBindingFilters = true
        binding.spinnerFilterObserver.adapter = createGlassSpinnerAdapter(
            spinner = binding.spinnerFilterObserver,
            items = options,
            labelOf = { it.label }
        )
        val idx = options.indexOfFirst { it.observerKey == selectedObserverKey }.coerceAtLeast(0)
        binding.spinnerFilterObserver.setSelection(idx, false)
        isBindingFilters = false
    }

    private fun <T> createGlassSpinnerAdapter(
        spinner: Spinner,
        items: List<T>,
        labelOf: (T) -> String
    ): ArrayAdapter<T> {
        val inflater = LayoutInflater.from(this)
        val selectedBg = ContextCompat.getColor(this, R.color.vt5_glass_tile_recent_bg)
        return object : ArrayAdapter<T>(this, R.layout.item_glass_dropdown, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = (convertView ?: inflater.inflate(R.layout.item_glass_dropdown, parent, false)) as TextView
                view.text = getItem(position)?.let(labelOf).orEmpty()
                view.setBackgroundColor(Color.TRANSPARENT)
                return view
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = (convertView ?: inflater.inflate(R.layout.item_glass_dropdown, parent, false)) as TextView
                view.text = getItem(position)?.let(labelOf).orEmpty()
                val isSelected = spinner.selectedItemPosition == position
                view.setBackgroundColor(if (isSelected) selectedBg else Color.TRANSPARENT)
                return view
            }
        }
    }

    // -------------------------------------------------------------------------
    // Filteren & vooraf berekenen van alle geometrie op Dispatchers.Default
    // -------------------------------------------------------------------------

    private fun recomputeVisibleMapState(autoFitAfter: Boolean) {
        val currentData = dataset ?: return
        val yearFilter = selectedYear
        val observerFilter = selectedObserverKey
        val roundFilter = selectedRound
        val includeOwn = includeOwnSurveys

        renderComputeJob?.cancel()
        renderComputeJob = lifecycleScope.launch {
            val state = withContext(Dispatchers.Default) {
                computeRenderedState(
                    data = currentData,
                    yearFilter = yearFilter,
                    observerFilter = observerFilter,
                    roundFilter = roundFilter,
                    includeOwn = includeOwn
                )
            }
            if (isFinishing || isDestroyed) return@launch

            renderedState = state
            binding.coordinatorMapLoadingContainer.isVisible = false

            countedBlocksOverlay.setBlocks(state.blocks)
            connectionsAndStationsOverlay.setVisibilityFlags(
                showStations = showStations,
                showArrows = showArrows
            )
            connectionsAndStationsOverlay.setData(
                stations = state.stations,
                bearingArrows = state.bearingArrows,
                simultaneousArrows = state.simultaneousArrows
            )
            markersOverlay.setData(
                markers = state.markers,
                blocks = state.blocks
            )

            binding.tvCoordinatorMapSummary.text = getString(
                R.string.coordinator_map_summary_format,
                state.countedBlockCount,
                state.filteredObservationCount,
                state.totalIndividuals,
                state.activeObserverCount
            )
            updateFilterButtonLabel()

            val isCompletelyEmpty = state.blocks.isEmpty() &&
                state.stations.isEmpty() &&
                state.markers.isEmpty()
            binding.coordinatorMapEmptyCard.isVisible = isCompletelyEmpty

            reconcileActivePopupWithState(state)
            binding.coordinatorMapView.invalidate()

            if (autoFitAfter) {
                hasAutoFittedOnce = true
                if (!isCompletelyEmpty) {
                    binding.coordinatorMapView.post {
                        if (!isFinishing && !isDestroyed) {
                            fitToVisibleBounds(animate = false, showEmptyToast = false)
                        }
                    }
                }
            }
        }
    }

    private fun computeRenderedState(
        data: OverviewDataset,
        yearFilter: Int?,
        observerFilter: String?,
        roundFilter: Int?,
        includeOwn: Boolean
    ): RenderedOverviewState {
        fun observerAllowed(observerKey: String, isLocalOwn: Boolean): Boolean {
            if (isLocalOwn && !includeOwn) return false
            if (observerFilter != null && observerKey != observerFilter) return false
            return true
        }

        val filteredObservations = data.observations.filter { obs ->
            observerAllowed(obs.observerKey, obs.isLocalOwn) &&
                (yearFilter == null || obs.surveyYear == yearFilter) &&
                (roundFilter == null || obs.roundNumber == roundFilter)
        }

        val filteredStations = data.stationVisits.filter { visit ->
            observerAllowed(visit.observerKey, visit.isLocalOwn) &&
                (yearFilter == null || visit.surveyYear == yearFilter) &&
                (roundFilter == null || visit.roundNumber == roundFilter)
        }

        val visibleObsById = filteredObservations.associateBy { it.uniqueId }

        // 1. Waarnemingsmarkers
        val markers = filteredObservations
            .filter { it.hasCoordinates }
            .map { obs ->
                RenderedMarker(
                    observation = obs,
                    position = GeoPoint(obs.latitude, obs.longitude)
                )
            }

        // 2. Standplaatsen (gecanoniseerd binnen 75 m zodat alle pijlen exact in één vinkje samenkomen)
        val stationCandidates = ArrayList<StationAnchorResolver.StationCandidate>(
            filteredStations.size + filteredObservations.size
        )
        filteredStations.forEach { visit ->
            if (!StationAnchorResolver.isValidNonZeroCoordinate(visit.latitude, visit.longitude)) return@forEach
            stationCandidates += StationAnchorResolver.StationCandidate(
                latitude = visit.latitude,
                longitude = visit.longitude,
                utmCode = visit.utmCode,
                quadrant = visit.quadrant,
                timestampMillis = 0L,
                isFromStationVisit = true,
                isInProgress = visit.outcome == StationVisitEntity.OUTCOME_IN_PROGRESS,
                sourceId = visit.uniqueId
            )
        }
        val visitOnlyIndex = StationAnchorResolver.buildIndexFromCandidates(
            candidates = stationCandidates,
            radiusMeters = STATION_DEDUP_METERS
        )
        filteredObservations.forEach { obs ->
            if (!obs.hasObserverCoordinates) return@forEach
            if (!StationAnchorResolver.isValidNonZeroCoordinate(obs.observerLatitude, obs.observerLongitude)) {
                return@forEach
            }
            stationCandidates += StationAnchorResolver.StationCandidate(
                latitude = obs.observerLatitude,
                longitude = obs.observerLongitude,
                utmCode = obs.stationUtmCode.ifBlank { obs.utmCode },
                quadrant = "",
                timestampMillis = obs.observedAtMillis,
                isFromStationVisit = false,
                isInProgress = false,
                sourceId = obs.uniqueId
            )
        }
        val stationIndex = StationAnchorResolver.buildIndexFromCandidates(
            candidates = stationCandidates,
            radiusMeters = STATION_DEDUP_METERS
        )
        val stationPoints = ArrayList<GeoPoint>(stationIndex.stations.size).apply {
            stationIndex.stations.forEach { add(GeoPoint(it.latitude, it.longitude)) }
        }
        val stationUtmCounts = HashMap<String, Int>()
        val stationNullCounts = HashMap<String, Int>()
        val utmRounds = HashMap<String, MutableSet<Int>>()
        val utmYears = HashMap<String, MutableSet<Int>>()
        val utmObservers = HashMap<String, MutableSet<String>>()
        val utmObsCounts = HashMap<String, Int>()
        val utmIndividuals = HashMap<String, Int>()
        val utmSpecies = HashMap<String, MutableSet<String>>()
        val utmQuadrantRounds = HashMap<String, MutableMap<Int, Int>>()
        val countedUtmCodes = LinkedHashSet<String>()

        fun recordCompletedQuadrant(utmCode: String, quadrantRaw: String, roundNumber: Int) {
            val q = quadrantRaw.trim().toIntOrNull()?.takeIf { it in 1..4 } ?: return
            val map = utmQuadrantRounds.getOrPut(utmCode) { linkedMapOf() }
            val resolvedRound = roundNumber.takeIf { it in 1..3 } ?: 1
            val existing = map[q]
            if (existing == null || resolvedRound > existing) {
                map[q] = resolvedRound
            }
        }

        filteredStations.forEach { visit ->
            val fallbackCell = if (ObservationGeometryHelper.isValidCoordinate(visit.latitude, visit.longitude)) {
                UtmUtil.cellFor(visit.latitude, visit.longitude)
            } else {
                null
            }
            val code = visit.utmCode.ifBlank { fallbackCell?.hok.orEmpty() }
            if (code.isNotEmpty()) {
                countedUtmCodes += code
                stationUtmCounts[code] = (stationUtmCounts[code] ?: 0) + 1
                if (visit.outcome == StationVisitEntity.OUTCOME_NO_RESPONSE) {
                    stationNullCounts[code] = (stationNullCounts[code] ?: 0) + 1
                }
                if (visit.roundNumber > 0) {
                    utmRounds.getOrPut(code) { linkedSetOf() } += visit.roundNumber
                }
                if (visit.outcome != StationVisitEntity.OUTCOME_IN_PROGRESS) {
                    val quad = visit.quadrant.ifBlank { fallbackCell?.kwadrant.orEmpty() }
                    recordCompletedQuadrant(code, quad, visit.roundNumber)
                }
                if (visit.surveyYear > 0) {
                    utmYears.getOrPut(code) { linkedSetOf() } += visit.surveyYear
                }
                if (visit.observerName.isNotBlank()) {
                    utmObservers.getOrPut(code) { linkedSetOf() } += visit.observerName
                }
            }
        }

        // 3. Peilingspijlen (standplaats -> exemplaar) + UTM-statistieken uit waarnemingen
        val countedFallbackAnchors = HashSet<StationAnchorResolver.CanonicalStation>()
        val bearingArrows = ArrayList<BearingArrow>()
        filteredObservations.forEach { obs ->
            val obsStationCell = if (obs.hasObserverCoordinates) {
                UtmUtil.cellFor(obs.observerLatitude, obs.observerLongitude)
            } else {
                null
            }
            val snappedAnchor = if (obs.hasObserverCoordinates) {
                stationIndex.snapStation(obs.observerLatitude, obs.observerLongitude)
            } else {
                null
            }
            if (obs.hasObserverCoordinates && snappedAnchor != null) {
                val coveredByVisit = visitOnlyIndex.snapStation(
                    obs.observerLatitude,
                    obs.observerLongitude
                ) != null
                if (!coveredByVisit && countedFallbackAnchors.add(snappedAnchor)) {
                    val fallbackStationUtm = obs.stationUtmCode.ifBlank { obsStationCell?.hok.orEmpty() }
                    if (fallbackStationUtm.isNotEmpty()) {
                        stationUtmCounts[fallbackStationUtm] = (stationUtmCounts[fallbackStationUtm] ?: 0) + 1
                    }
                }
            }

            if (obs.hasObserverCoordinates && obs.hasCoordinates) {
                val origin = snappedAnchor?.let { GeoPoint(it.latitude, it.longitude) }
                    ?: GeoPoint(obs.observerLatitude, obs.observerLongitude)
                val dist = ObservationGeometryHelper.distanceMeters(
                    origin.latitude,
                    origin.longitude,
                    obs.latitude,
                    obs.longitude
                )
                if (dist >= 1.0) {
                    bearingArrows += BearingArrow(
                        from = origin,
                        to = GeoPoint(obs.latitude, obs.longitude)
                    )
                }
            }

            val primaryUtm = obs.stationUtmCode.ifBlank {
                obs.utmCode.ifBlank {
                    if (obs.hasCoordinates) {
                        UtmUtil.cellFor(obs.latitude, obs.longitude)?.hok.orEmpty()
                    } else {
                        ""
                    }
                }
            }
            if (primaryUtm.isNotEmpty()) {
                countedUtmCodes += primaryUtm
                utmObsCounts[primaryUtm] = (utmObsCounts[primaryUtm] ?: 0) + 1
                utmIndividuals[primaryUtm] = (utmIndividuals[primaryUtm] ?: 0) + obs.individualCount
                if (obs.roundNumber > 0) {
                    utmRounds.getOrPut(primaryUtm) { linkedSetOf() } += obs.roundNumber
                }
                val obsQuad = obsStationCell?.kwadrant?.takeIf(String::isNotBlank)
                    ?: obs.utmQuadrant.takeIf(String::isNotBlank)
                    ?: if (obs.hasCoordinates) UtmUtil.cellFor(obs.latitude, obs.longitude)?.kwadrant.orEmpty() else ""
                recordCompletedQuadrant(primaryUtm, obsQuad, obs.roundNumber)
                if (obs.surveyYear > 0) {
                    utmYears.getOrPut(primaryUtm) { linkedSetOf() } += obs.surveyYear
                }
                if (obs.observerName.isNotBlank()) {
                    utmObservers.getOrPut(primaryUtm) { linkedSetOf() } += obs.observerName
                }
                if (obs.species.isNotBlank()) {
                    utmSpecies.getOrPut(primaryUtm) { linkedSetOf() } += obs.species
                }
            }
            // Als het doel-exemplaar in een aangrenzend UTM-hok zit, tel ook dat hok niet dubbel als nulbezoek,
            // maar enkel hokken met effectieve tellingen/bezoeken blijven als geteld hok gemarkeerd.
        }

        // Wanneer er geen specifiek jaar/ronde-filter actief is, voeg ook getelde UTM-hokken uit submission-metadata toe
        if (yearFilter == null && roundFilter == null) {
            data.observers.values.forEach { observer ->
                if (!observerAllowed(observer.observerKey, observer.isLocalOwn)) return@forEach
                observer.countedUtmCodes.forEach { code ->
                    if (code.isNotEmpty()) {
                        countedUtmCodes += code
                        utmObservers.getOrPut(code) { linkedSetOf() } += observer.displayName
                    }
                }
            }
        }

        // 4. Simultane groene 'dashed' pijlen + koppelingstabel voor popup
        val simultaneousArrows = ArrayList<SimultaneousArrow>()
        val partnersByObsId = HashMap<String, MutableList<SimultaneousPartnerInfo>>()
        val seenLinkPairs = HashSet<String>()

        data.simultaneousLinks.forEach { link ->
            val fromObs = visibleObsById[link.fromObsUniqueId]
            val toObs = visibleObsById[link.toObsUniqueId]
            if (fromObs == null || toObs == null) return@forEach

            val canonicalPairKey = if (fromObs.uniqueId <= toObs.uniqueId) {
                "${fromObs.uniqueId}|${toObs.uniqueId}"
            } else {
                "${toObs.uniqueId}|${fromObs.uniqueId}"
            }
            if (!seenLinkPairs.add(canonicalPairKey)) return@forEach

            val fromLat = if (fromObs.hasCoordinates) fromObs.latitude else link.fromLat
            val fromLon = if (fromObs.hasCoordinates) fromObs.longitude else link.fromLon
            val toLat = if (toObs.hasCoordinates) toObs.latitude else link.toLat
            val toLon = if (toObs.hasCoordinates) toObs.longitude else link.toLon
            if (!ObservationGeometryHelper.isValidCoordinate(fromLat, fromLon) ||
                !ObservationGeometryHelper.isValidCoordinate(toLat, toLon)
            ) {
                return@forEach
            }

            val dist = if (link.distanceMeters.isFinite() && link.distanceMeters > 0.0) {
                link.distanceMeters
            } else {
                ObservationGeometryHelper.distanceMeters(fromLat, fromLon, toLat, toLon)
            }

            simultaneousArrows += SimultaneousArrow(
                from = GeoPoint(fromLat, fromLon),
                to = GeoPoint(toLat, toLon),
                distanceMeters = dist
            )

            partnersByObsId.getOrPut(fromObs.uniqueId) { mutableListOf() } += SimultaneousPartnerInfo(
                partnerCode = toObs.observationCode.ifBlank { "?" },
                partnerSpecies = toObs.species,
                distanceMeters = dist
            )
            partnersByObsId.getOrPut(toObs.uniqueId) { mutableListOf() } += SimultaneousPartnerInfo(
                partnerCode = fromObs.observationCode.ifBlank { "?" },
                partnerSpecies = fromObs.species,
                distanceMeters = dist
            )
        }

        partnersByObsId.values.forEach { list ->
            list.sortWith(compareBy<SimultaneousPartnerInfo>({ it.distanceMeters }, { it.partnerCode }))
        }

        // 5. UTM-hokgeometrie (1x1 km polygonen) via AssignedRouteGeometry + cache
        val renderedBlocks = ArrayList<RenderedUtmBlock>(countedUtmCodes.size)
        countedUtmCodes.sorted().forEach { utmCode ->
            val geometry = resolveUtmBlockGeometry(utmCode) ?: return@forEach
            val corners = geometry.corners.toGeoPoints()
            if (corners.size < 4) return@forEach
            val centerLat = corners.sumOf { it.latitude } / corners.size
            val centerLon = corners.sumOf { it.longitude } / corners.size
            val obsCount = utmObsCounts[utmCode] ?: 0
            val indCount = utmIndividuals[utmCode] ?: 0
            val visitCount = stationUtmCounts[utmCode] ?: 0
            val nullCount = stationNullCounts[utmCode] ?: 0

            val completedQuads = utmQuadrantRounds[utmCode]
                ?.entries
                ?.sortedBy { it.key }
                ?.mapNotNull { (q, round) ->
                    val qCorners = geometry.quadrantCorners.getOrNull(q - 1)?.toGeoPoints()
                        ?: return@mapNotNull null
                    RenderedQuadrantOverlay(
                        quadrant = q,
                        roundNumber = round,
                        corners = qCorners
                    )
                }
                .orEmpty()

            renderedBlocks += RenderedUtmBlock(
                utmCode = geometry.block.displayCode,
                corners = corners,
                center = GeoPoint(centerLat, centerLon),
                hasObservations = obsCount > 0,
                observationCount = obsCount,
                totalIndividuals = indCount,
                stationVisitCount = visitCount,
                nullVisitCount = nullCount,
                rounds = utmRounds[utmCode]?.sorted().orEmpty(),
                years = utmYears[utmCode]?.sortedDescending().orEmpty(),
                observerNames = utmObservers[utmCode]?.sorted().orEmpty(),
                speciesList = utmSpecies[utmCode]?.sorted().orEmpty(),
                completedQuadrants = completedQuads
            )
        }

        // 6. BoundingBox over alle zichtbare UTM-hokken, standplaatsen en markers
        val allGeoPoints = ArrayList<GeoPoint>(
            renderedBlocks.size * 4 + stationPoints.size + markers.size
        )
        renderedBlocks.forEach { allGeoPoints.addAll(it.corners) }
        allGeoPoints.addAll(stationPoints)
        markers.forEach { allGeoPoints.add(it.position) }
        val bounds = computeBoundingBox(allGeoPoints)

        // 7. Actieve waarnemers tellen
        val activeObserverKeys = LinkedHashSet<String>()
        filteredObservations.forEach { activeObserverKeys += it.observerKey }
        filteredStations.forEach { activeObserverKeys += it.observerKey }
        if (yearFilter == null && roundFilter == null) {
            data.observers.values.forEach { obs ->
                if (observerAllowed(obs.observerKey, obs.isLocalOwn) && obs.countedUtmCodes.isNotEmpty()) {
                    activeObserverKeys += obs.observerKey
                }
            }
        }

        val totalIndividuals = filteredObservations.sumOf { it.individualCount.coerceAtLeast(1) }

        return RenderedOverviewState(
            blocks = renderedBlocks,
            stations = stationPoints,
            bearingArrows = bearingArrows,
            simultaneousArrows = simultaneousArrows,
            markers = markers,
            simultaneousPartnersByObsId = partnersByObsId,
            boundingBox = bounds,
            countedBlockCount = renderedBlocks.size,
            filteredObservationCount = filteredObservations.size,
            totalIndividuals = totalIndividuals,
            activeObserverCount = activeObserverKeys.size
        )
    }

    private fun resolveUtmBlockGeometry(utmCode: String): AssignedBlockGeometry? {
        val normalized = AthenaExchangeManager.normalizeUtmDisplayCode(utmCode)
        if (normalized.isEmpty()) return null
        utmGeometryCache[normalized]?.let { return it }
        return runCatching {
            AssignedRouteGeometry.fromCodes(setOf(normalized)).firstOrNull()
        }.getOrNull()?.also { geom ->
            utmGeometryCache[normalized] = geom
        }
    }

    private fun computeBoundingBox(points: List<GeoPoint>): BoundingBox? {
        if (points.isEmpty()) return null
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLon = Double.POSITIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY
        for (p in points) {
            if (!ObservationGeometryHelper.isValidCoordinate(p.latitude, p.longitude)) continue
            if (p.latitude < minLat) minLat = p.latitude
            if (p.latitude > maxLat) maxLat = p.latitude
            if (p.longitude < minLon) minLon = p.longitude
            if (p.longitude > maxLon) maxLon = p.longitude
        }
        if (!minLat.isFinite() || !maxLat.isFinite() || !minLon.isFinite() || !maxLon.isFinite()) {
            return null
        }
        return BoundingBox(maxLat, maxLon, minLat, minLon)
    }

    private fun fitToVisibleBounds(animate: Boolean, showEmptyToast: Boolean) {
        val bounds = renderedState?.boundingBox
        if (bounds == null) {
            if (showEmptyToast) {
                Toast.makeText(
                    this,
                    getString(R.string.coordinator_map_no_bounds_toast),
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }
        val mapView = binding.coordinatorMapView
        val latSpan = bounds.latNorth - bounds.latSouth
        val lonSpan = bounds.lonEast - bounds.lonWest
        if (latSpan < 0.0005 && lonSpan < 0.0005) {
            val center = GeoPoint(
                (bounds.latNorth + bounds.latSouth) / 2.0,
                (bounds.lonEast + bounds.lonWest) / 2.0
            )
            if (animate) {
                mapView.controller.animateTo(center, SINGLE_POINT_ZOOM, 450L)
            } else {
                mapView.controller.setZoom(SINGLE_POINT_ZOOM)
                mapView.controller.setCenter(center)
            }
            return
        }

        // Ruime padding zodat de glazen bovenbalk de bovenste hokken niet bedekt
        val density = resources.displayMetrics.density
        val borderPaddingPx = (72f * density).roundToInt()
        val paddedBounds = BoundingBox(
            min(85.0, bounds.latNorth + latSpan * 0.28),
            min(180.0, bounds.lonEast + lonSpan * 0.08),
            max(-85.0, bounds.latSouth - latSpan * 0.12),
            max(-180.0, bounds.lonWest - lonSpan * 0.08)
        )
        runCatching {
            mapView.zoomToBoundingBox(paddedBounds, animate, borderPaddingPx)
        }.onFailure {
            val center = GeoPoint(
                (bounds.latNorth + bounds.latSouth) / 2.0,
                (bounds.lonEast + bounds.lonWest) / 2.0
            )
            mapView.controller.setZoom(DEFAULT_ZOOM)
            mapView.controller.setCenter(center)
        }
    }

    // -------------------------------------------------------------------------
    // Interactieve zwevende Glassmorph Popup-laag
    // -------------------------------------------------------------------------

    private fun handleMarkersTapped(candidates: List<OverviewObservation>) {
        if (candidates.isEmpty()) return
        if (isFilterPanelExpanded) {
            setFilterPanelExpanded(false)
        }
        val selection = PopupSelection.Observations(candidates = candidates, index = 0)
        currentPopupSelection = selection
        markersOverlay.setSelectedObservationId(candidates.first().uniqueId)
        countedBlocksOverlay.setSelectedUtmCode(null)
        binding.coordinatorMapView.invalidate()
        bindAndShowPopup(selection)
    }

    private fun handleUtmBlockTapped(block: RenderedUtmBlock) {
        if (isFilterPanelExpanded) {
            setFilterPanelExpanded(false)
        }
        val selection = PopupSelection.UtmBlock(block = block)
        currentPopupSelection = selection
        markersOverlay.setSelectedObservationId(null)
        countedBlocksOverlay.setSelectedUtmCode(block.utmCode)
        binding.coordinatorMapView.invalidate()
        bindAndShowPopup(selection)
    }

    private fun stepPopupCandidate(delta: Int) {
        val current = currentPopupSelection as? PopupSelection.Observations ?: return
        if (current.candidates.size <= 1) return
        val nextIndex = (current.index + delta + current.candidates.size) % current.candidates.size
        val updated = current.copy(index = nextIndex)
        currentPopupSelection = updated
        val selectedObs = updated.candidates[nextIndex]
        markersOverlay.setSelectedObservationId(selectedObs.uniqueId)
        binding.coordinatorMapView.invalidate()
        bindAndShowPopup(updated)
    }

    private fun reconcileActivePopupWithState(state: RenderedOverviewState) {
        val selection = currentPopupSelection ?: return
        when (selection) {
            is PopupSelection.Observations -> {
                val visibleById = state.markers.associate { it.observation.uniqueId to it.observation }
                val remaining = selection.candidates.mapNotNull { visibleById[it.uniqueId] }
                if (remaining.isEmpty()) {
                    dismissPopup()
                } else {
                    val newIdx = selection.index.coerceIn(0, remaining.lastIndex)
                    val updated = PopupSelection.Observations(remaining, newIdx)
                    currentPopupSelection = updated
                    markersOverlay.setSelectedObservationId(remaining[newIdx].uniqueId)
                    bindAndShowPopup(updated)
                }
            }
            is PopupSelection.UtmBlock -> {
                val updatedBlock = state.blocks.firstOrNull { it.utmCode == selection.block.utmCode }
                if (updatedBlock == null) {
                    dismissPopup()
                } else {
                    val updated = PopupSelection.UtmBlock(updatedBlock)
                    currentPopupSelection = updated
                    countedBlocksOverlay.setSelectedUtmCode(updatedBlock.utmCode)
                    bindAndShowPopup(updated)
                }
            }
        }
    }

    private fun bindAndShowPopup(selection: PopupSelection) {
        val popup = binding.coordinatorPopup
        when (selection) {
            is PopupSelection.Observations -> bindObservationPopup(selection)
            is PopupSelection.UtmBlock -> bindUtmBlockPopup(selection.block)
        }

        // Scroll bovenaan zetten en maximale hoogte begrenzen voor kleine telefoonschermen
        popup.popupContentScroll.scrollTo(0, 0)
        popup.popupContentScroll.post {
            val scrollView = popup.popupContentScroll
            val child = scrollView.getChildAt(0) ?: return@post
            val maxPx = (POPUP_MAX_SCROLL_DP * resources.displayMetrics.density).roundToInt()
                .coerceAtMost((binding.coordinatorMapRoot.height * 0.38f).roundToInt().coerceAtLeast(180))
            val desiredHeight = child.measuredHeight
            val lp = scrollView.layoutParams
            val targetHeight = if (desiredHeight > maxPx) maxPx else ViewGroup.LayoutParams.WRAP_CONTENT
            if (lp.height != targetHeight) {
                lp.height = targetHeight
                scrollView.layoutParams = lp
            }
        }

        showPopupAnimated()
    }

    private fun bindObservationPopup(selection: PopupSelection.Observations) {
        val popup = binding.coordinatorPopup
        val obs = selection.candidates[selection.index]
        val hasOverlap = selection.candidates.size > 1

        popup.popupPaginationBar.isVisible = hasOverlap
        popup.popupPaginationDivider.isVisible = hasOverlap
        if (hasOverlap) {
            popup.tvPopupPaginationIndex.text = getString(
                R.string.coordinator_map_popup_pagination_format,
                selection.index + 1,
                selection.candidates.size
            )
        }

        // Waarnemer-kleurstip
        popup.popupObserverColorDot.isVisible = true
        popup.popupObserverColorDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(obs.colorInt)
            setStroke((1.5f * resources.displayMetrics.density).roundToInt(), Color.WHITE)
        }

        // Header: Soort + Aantal-badge + Gedragstype
        popup.tvPopupTitle.text = obs.species
        popup.tvPopupCountBadge.text = getString(
            R.string.coordinator_map_popup_count_badge_format,
            obs.individualCount
        )
        popup.tvPopupCountBadge.setBackgroundResource(R.drawable.bg_vt5_glass_badge_new)
        popup.tvPopupCountBadge.setTextColor(ContextCompat.getColor(this, R.color.vt5_green))

        val behaviorLabel = resolveBehaviorDisplayLabel(obs.behaviorType, obs.observationType)
        popup.tvPopupSubtitle.isVisible = behaviorLabel.isNotBlank()
        popup.tvPopupSubtitle.text = behaviorLabel

        // Kernrij 1: Datum + Uur + Ronde + Code
        val formattedDate = formatDateDisplay(obs.surveyDate, obs.observedAtMillis)
            .ifBlank { getString(R.string.coordinator_map_popup_date_unknown) }
        val formattedTime = obs.observationTime.ifBlank {
            formatTimeFromMillis(obs.observedAtMillis)
        }.ifBlank { getString(R.string.coordinator_map_popup_time_unknown) }

        popup.tvPopupRowTime.text = when {
            obs.roundNumber > 0 && obs.observationCode.isNotBlank() -> getString(
                R.string.coordinator_map_popup_time_round_code_format,
                formattedDate,
                formattedTime,
                obs.roundNumber,
                obs.observationCode
            )
            obs.roundNumber > 0 -> getString(
                R.string.coordinator_map_popup_time_round_format,
                formattedDate,
                formattedTime,
                obs.roundNumber
            )
            obs.observationCode.isNotBlank() -> getString(
                R.string.coordinator_map_popup_time_code_format,
                formattedDate,
                formattedTime,
                obs.observationCode
            )
            else -> getString(
                R.string.coordinator_map_popup_time_only_format,
                formattedDate,
                formattedTime
            )
        }

        // Kernrij 2: Waarnemer + Eigen telling badge + e-mail
        popup.tvPopupRowObserver.text = getString(
            R.string.coordinator_map_popup_observer_format,
            obs.observerName
        )
        popup.tvPopupOwnBadge.isVisible = obs.isLocalOwn
        val showEmail = !obs.isLocalOwn && obs.observerEmail.isNotBlank()
        popup.tvPopupObserverEmail.isVisible = showEmail
        popup.tvPopupObserverEmail.text = obs.observerEmail

        // Kernrij 3: Locatie (UTM-hok + kwadrant) & peiling vanaf standplaats
        val displayUtm = obs.utmCode.ifBlank { obs.stationUtmCode }
        val locationBase = when {
            displayUtm.isNotBlank() && obs.utmQuadrant.isNotBlank() -> getString(
                R.string.coordinator_map_popup_utm_quadrant_format,
                displayUtm,
                obs.utmQuadrant
            )
            displayUtm.isNotBlank() -> getString(
                R.string.coordinator_map_popup_utm_only_format,
                displayUtm
            )
            else -> String.format(Locale.US, "%.5f, %.5f", obs.latitude, obs.longitude)
        }
        val locationText = if (obs.stationUtmCode.isNotBlank() && obs.stationUtmCode != displayUtm) {
            "$locationBase${getString(R.string.coordinator_map_popup_station_utm_suffix_format, obs.stationUtmCode)}"
        } else {
            locationBase
        }
        popup.tvPopupRowLocation.text = locationText

        val bearingText = resolveBearingSummary(obs)
        popup.tvPopupRowBearing.isVisible = bearingText.isNotBlank()
        if (bearingText.isNotBlank()) {
            popup.tvPopupRowBearing.text = getString(
                R.string.coordinator_map_popup_bearing_format,
                bearingText
            )
        }

        // Kernrij 4a: Simultane koppelingen uit simultaneous_links
        val partners = renderedState?.simultaneousPartnersByObsId?.get(obs.uniqueId).orEmpty()
        when {
            partners.isNotEmpty() -> {
                val joined = partners.joinToString(", ") { partner ->
                    val distRounded = partner.distanceMeters.roundToInt().coerceAtLeast(0)
                    "${partner.partnerCode} ($distRounded m)"
                }
                popup.tvPopupRowSimultaneous.isVisible = true
                popup.tvPopupRowSimultaneous.text = getString(
                    R.string.coordinator_map_popup_simultaneous_links_format,
                    joined
                )
            }
            obs.simultaneous -> {
                popup.tvPopupRowSimultaneous.isVisible = true
                popup.tvPopupRowSimultaneous.text = getString(
                    R.string.coordinator_map_popup_simultaneous_generic
                )
            }
            else -> {
                popup.tvPopupRowSimultaneous.isVisible = false
            }
        }

        // Kernrij 4b: Protocol (reactiefase + latentie)
        val protocolSummary = resolveProtocolSummary(obs.triggerPhase, obs.responseLatencySeconds)
        popup.tvPopupRowProtocol.isVisible = protocolSummary.isNotBlank()
        if (protocolSummary.isNotBlank()) {
            popup.tvPopupRowProtocol.text = getString(
                R.string.coordinator_map_popup_protocol_format,
                protocolSummary
            )
        }

        // Kernrij 4c: Weer
        val weatherSummary = buildWeatherSummary(obs)
        popup.tvPopupRowWeather.isVisible = weatherSummary.isNotBlank()
        if (weatherSummary.isNotBlank()) {
            popup.tvPopupRowWeather.text = getString(
                R.string.coordinator_map_popup_weather_format,
                weatherSummary
            )
        }

        // Kernrij 4d: Opmerkingen
        popup.tvPopupRowNotes.isVisible = obs.notes.isNotBlank()
        if (obs.notes.isNotBlank()) {
            popup.tvPopupRowNotes.text = getString(
                R.string.coordinator_map_popup_notes_format,
                obs.notes
            )
        }
    }

    private fun bindUtmBlockPopup(block: RenderedUtmBlock) {
        val popup = binding.coordinatorPopup
        popup.popupPaginationBar.isVisible = false
        popup.popupPaginationDivider.isVisible = false

        // Kleurstip volgens hokstatus (groen met waarnemingen / cyaan bij nulbezoek)
        val statusColor = ContextCompat.getColor(
            this,
            if (block.hasObservations) R.color.vt5_green else R.color.vt5_glass_cyan_bright
        )
        popup.popupObserverColorDot.isVisible = true
        popup.popupObserverColorDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(statusColor)
            setStroke((1.5f * resources.displayMetrics.density).roundToInt(), Color.WHITE)
        }

        popup.tvPopupTitle.text = getString(R.string.coordinator_map_popup_utm_title_format, block.utmCode)
        if (block.hasObservations) {
            popup.tvPopupCountBadge.text = getString(R.string.coordinator_map_popup_utm_badge_obs)
            popup.tvPopupCountBadge.setBackgroundResource(R.drawable.bg_vt5_glass_badge_new)
            popup.tvPopupCountBadge.setTextColor(ContextCompat.getColor(this, R.color.vt5_green))
        } else {
            popup.tvPopupCountBadge.text = getString(R.string.coordinator_map_popup_utm_badge_null)
            popup.tvPopupCountBadge.setBackgroundResource(R.drawable.bg_vt5_glass_badge_base)
            popup.tvPopupCountBadge.setTextColor(ContextCompat.getColor(this, R.color.vt5_glass_cyan_bright))
        }

        popup.tvPopupSubtitle.isVisible = block.years.isNotEmpty()
        popup.tvPopupSubtitle.text = block.years.joinToString(", ")

        // Kernrij 1: Getelde rondes + kwadrantvoortgang
        val roundsText = if (block.rounds.isNotEmpty()) {
            getString(
                R.string.coordinator_map_popup_utm_rounds_format,
                block.rounds.joinToString(", ") { "R$it" }
            )
        } else {
            getString(R.string.coordinator_map_popup_utm_rounds_none)
        }
        val quadCount = block.completedQuadrants.size
        popup.tvPopupRowTime.text = if (quadCount > 0) {
            val quadList = block.completedQuadrants.joinToString(", ") { it.quadrant.toString() }
            val quadLine = if (quadCount >= 4) {
                getString(R.string.coordinator_map_popup_utm_quadrants_complete_format, quadList)
            } else {
                getString(R.string.coordinator_map_popup_utm_quadrants_format, quadCount, quadList)
            }
            "$roundsText\n$quadLine"
        } else {
            roundsText
        }

        // Kernrij 2: Waarnemer(s)
        popup.tvPopupRowObserver.text = getString(
            R.string.coordinator_map_popup_utm_observers_format,
            block.observerNames.joinToString(", ").ifBlank { "-" }
        )
        popup.tvPopupOwnBadge.isVisible = false
        popup.tvPopupObserverEmail.isVisible = false

        // Kernrij 3: Tellingen & standplaatsen
        popup.tvPopupRowLocation.text = getString(
            R.string.coordinator_map_popup_utm_stats_format,
            block.observationCount,
            block.totalIndividuals,
            block.stationVisitCount
        )
        popup.tvPopupRowBearing.isVisible = block.nullVisitCount > 0
        if (block.nullVisitCount > 0) {
            popup.tvPopupRowBearing.text = getString(
                R.string.coordinator_map_popup_utm_null_visits_format,
                block.nullVisitCount
            )
        }

        popup.tvPopupRowSimultaneous.isVisible = false
        popup.tvPopupRowProtocol.isVisible = block.speciesList.isNotEmpty()
        if (block.speciesList.isNotEmpty()) {
            popup.tvPopupRowProtocol.text = getString(
                R.string.coordinator_map_popup_utm_species_format,
                block.speciesList.joinToString(", ")
            )
        }
        popup.tvPopupRowWeather.isVisible = false
        popup.tvPopupRowNotes.isVisible = false
    }

    private fun showPopupAnimated() {
        val container = binding.coordinatorPopupContainer
        container.animate().cancel()
        if (!container.isVisible) {
            val slidePx = 24f * resources.displayMetrics.density
            container.alpha = 0f
            container.translationY = slidePx
            container.isVisible = true
            container.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(POPUP_ANIM_DURATION_IN_MS)
                .setInterpolator(DecelerateInterpolator())
                .setListener(null)
                .start()
        } else {
            container.alpha = 1f
            container.translationY = 0f
        }
    }

    private fun dismissPopup() {
        if (currentPopupSelection == null && !binding.coordinatorPopupContainer.isVisible) return
        currentPopupSelection = null
        markersOverlay.setSelectedObservationId(null)
        countedBlocksOverlay.setSelectedUtmCode(null)
        binding.coordinatorMapView.invalidate()

        val container = binding.coordinatorPopupContainer
        container.animate().cancel()
        if (!container.isVisible) return

        val slidePx = 20f * resources.displayMetrics.density
        container.animate()
            .alpha(0f)
            .translationY(slidePx)
            .setDuration(POPUP_ANIM_DURATION_OUT_MS)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    container.isVisible = false
                    container.alpha = 1f
                    container.translationY = 0f
                }
            })
            .start()
    }

    // -------------------------------------------------------------------------
    // Tekst- en datumhulpfuncties
    // -------------------------------------------------------------------------

    private fun resolveYear(explicitYear: Int, surveyDate: String, millis: Long): Int {
        if (explicitYear in 1990..2100) return explicitYear
        if (surveyDate.length >= 4) {
            surveyDate.substring(0, 4).toIntOrNull()?.takeIf { it in 1990..2100 }?.let { return it }
        }
        if (millis > 0L) {
            return SurveyNightClock.surveyNightYear(millis)
        }
        return 0
    }

    private fun formatDateDisplay(surveyDate: String, millis: Long): String {
        val clean = surveyDate.trim()
        if (clean.isNotEmpty()) {
            runCatching {
                return LocalDate.parse(clean).format(DATE_DISPLAY_FORMAT)
            }
            return clean
        }
        if (millis > 0L) {
            return Instant.ofEpochMilli(millis)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(DATE_DISPLAY_FORMAT)
        }
        return ""
    }

    private fun formatTimeFromMillis(millis: Long): String {
        if (millis <= 0L) return ""
        return Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .toLocalTime()
            .format(TIME_DISPLAY_FORMAT)
    }

    private fun resolveBehaviorDisplayLabel(behaviorType: String, observationType: String): String {
        return when (behaviorType.uppercase(Locale.ROOT)) {
            ObservationEditorDialog.BEHAVIOR_TERRITORIAL_CALL ->
                getString(R.string.obs_editor_behavior_territorial)
            ObservationEditorDialog.BEHAVIOR_DUET_PAIR ->
                getString(R.string.obs_editor_behavior_duet)
            ObservationEditorDialog.BEHAVIOR_ALARM_CONTACT ->
                getString(R.string.obs_editor_behavior_alarm)
            ObservationEditorDialog.BEHAVIOR_SIGHT ->
                getString(R.string.obs_editor_behavior_sight)
            else -> behaviorType.ifBlank { observationType }
        }
    }

    private fun resolveProtocolSummary(triggerPhase: String, latencySeconds: Int): String {
        val phaseLabel = when (triggerPhase.uppercase(Locale.ROOT)) {
            ProtocolSessionController.TRIGGER_PLAYBACK ->
                getString(R.string.obs_editor_trigger_playback)
            ProtocolSessionController.TRIGGER_SPONTANEOUS ->
                getString(R.string.obs_editor_trigger_spontaneous)
            ProtocolSessionController.TRIGGER_SESSION_1 ->
                getString(R.string.obs_editor_trigger_session_1)
            ProtocolSessionController.TRIGGER_INTERVAL_1 ->
                getString(R.string.obs_editor_trigger_interval_1)
            ProtocolSessionController.TRIGGER_SESSION_2 ->
                getString(R.string.obs_editor_trigger_session_2)
            ProtocolSessionController.TRIGGER_INTERVAL_2 ->
                getString(R.string.obs_editor_trigger_interval_2)
            ProtocolSessionController.TRIGGER_SESSION_3 ->
                getString(R.string.obs_editor_trigger_session_3)
            ProtocolSessionController.TRIGGER_POST_LISTEN ->
                getString(R.string.obs_editor_trigger_post_listen)
            else -> triggerPhase
        }
        return when {
            phaseLabel.isNotBlank() && latencySeconds >= 0 -> getString(
                R.string.coordinator_map_popup_protocol_latency_format,
                phaseLabel,
                latencySeconds
            )
            phaseLabel.isNotBlank() -> phaseLabel
            latencySeconds >= 0 -> "${latencySeconds} s"
            else -> ""
        }
    }

    private fun resolveBearingSummary(obs: OverviewObservation): String {
        if (obs.directionAndDistance.isNotBlank()) {
            return obs.directionAndDistance
        }
        if (obs.hasDistance && obs.distanceMeters.isFinite() && obs.distanceMeters > 0.0) {
            return ObservationGeometryHelper.formatDirectionAndDistance(
                obs.headingDegrees,
                obs.distanceMeters
            )
        }
        if (obs.hasObserverCoordinates && obs.hasCoordinates) {
            val dist = ObservationGeometryHelper.distanceMeters(
                obs.observerLatitude,
                obs.observerLongitude,
                obs.latitude,
                obs.longitude
            )
            if (dist >= 1.0) {
                val results = FloatArray(2)
                android.location.Location.distanceBetween(
                    obs.observerLatitude,
                    obs.observerLongitude,
                    obs.latitude,
                    obs.longitude,
                    results
                )
                val bearing = ((results[1].toDouble() % 360.0) + 360.0) % 360.0
                return ObservationGeometryHelper.formatDirectionAndDistance(bearing, dist)
            }
        }
        return ""
    }

    private fun buildWeatherSummary(obs: OverviewObservation): String {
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

    // -------------------------------------------------------------------------
    // Canvas Overlay 1: ALLE getelde UTM-hokken (1×1 km glasvakken + UTM-label)
    // -------------------------------------------------------------------------

    private class CountedUtmBlocksOverlay : Overlay() {
        @Volatile
        private var blocks: List<RenderedUtmBlock> = emptyList()

        @Volatile
        private var selectedUtmCode: String? = null

        private var cachedDensity = -1f
        private var colorsInitialized = false
        private val polygonPath = Path()
        private val quadPath = Path()
        private val pt = Point()
        private val pWest = Point()
        private val pEast = Point()

        private val obsFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4722C55E")
            style = Paint.Style.FILL
        }
        private val obsStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DD80D97A")
            style = Paint.Style.STROKE
        }
        private val nullFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#3D38BDF8")
            style = Paint.Style.FILL
        }
        private val nullStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CC38BDF8")
            style = Paint.Style.STROKE
        }
        private val quadR1FillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val quadR1StrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val quadR2FillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val quadR2StrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val quadR3FillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val quadR3StrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val selectedStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFFFFFFF")
            style = Paint.Style.STROKE
        }
        private val labelHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6080E14")
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        fun setBlocks(newBlocks: List<RenderedUtmBlock>) {
            blocks = newBlocks
        }

        fun setSelectedUtmCode(code: String?) {
            selectedUtmCode = code
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val items = blocks
            if (items.isEmpty()) return

            val ctx = mapView.context
            if (!colorsInitialized) {
                quadR1FillPaint.color = ContextCompat.getColor(ctx, R.color.map_quadrant_done_r1_fill)
                quadR1StrokePaint.color = ContextCompat.getColor(ctx, R.color.map_quadrant_done_r1_stroke)
                quadR2FillPaint.color = ContextCompat.getColor(ctx, R.color.map_quadrant_done_r2_fill)
                quadR2StrokePaint.color = ContextCompat.getColor(ctx, R.color.map_quadrant_done_r2_stroke)
                quadR3FillPaint.color = ContextCompat.getColor(ctx, R.color.map_quadrant_done_r3_fill)
                quadR3StrokePaint.color = ContextCompat.getColor(ctx, R.color.map_quadrant_done_r3_stroke)
                colorsInitialized = true
            }

            val density = ctx.resources.displayMetrics.density
            if (density != cachedDensity) {
                cachedDensity = density
                obsStrokePaint.strokeWidth = 2.2f * density
                nullStrokePaint.strokeWidth = 2.0f * density
                quadR1StrokePaint.strokeWidth = 1.4f * density
                quadR2StrokePaint.strokeWidth = 1.4f * density
                quadR3StrokePaint.strokeWidth = 1.4f * density
                selectedStrokePaint.strokeWidth = 3.2f * density
                labelTextPaint.textSize = 12f * density
                labelHaloPaint.textSize = 12f * density
                labelHaloPaint.strokeWidth = 3.5f * density
            }

            val projection = mapView.projection
            val selected = selectedUtmCode
            val textYOffset = (labelTextPaint.descent() + labelTextPaint.ascent()) / 2f
            val minWidthForLabelPx = 44f * density

            for (i in 0 until items.size) {
                val block = items[i]
                val corners = block.corners
                if (corners.size < 4) continue

                polygonPath.reset()
                for (c in 0 until corners.size) {
                    projection.toPixels(corners[c], pt)
                    if (c == 0) {
                        polygonPath.moveTo(pt.x.toFloat(), pt.y.toFloat())
                    } else {
                        polygonPath.lineTo(pt.x.toFloat(), pt.y.toFloat())
                    }
                }
                polygonPath.close()

                // Niet-storende gekleurde 500x500m kwadrant-overlay voor afgewerkte kwadranten
                if (block.completedQuadrants.isNotEmpty()) {
                    for (qIdx in 0 until block.completedQuadrants.size) {
                        val quad = block.completedQuadrants[qIdx]
                        val qCorners = quad.corners
                        if (qCorners.size < 4) continue
                        quadPath.reset()
                        for (c in 0 until qCorners.size) {
                            projection.toPixels(qCorners[c], pt)
                            if (c == 0) {
                                quadPath.moveTo(pt.x.toFloat(), pt.y.toFloat())
                            } else {
                                quadPath.lineTo(pt.x.toFloat(), pt.y.toFloat())
                            }
                        }
                        quadPath.close()
                        val (qFill, qStroke) = when (quad.roundNumber) {
                            2 -> quadR2FillPaint to quadR2StrokePaint
                            3 -> quadR3FillPaint to quadR3StrokePaint
                            else -> quadR1FillPaint to quadR1StrokePaint
                        }
                        canvas.drawPath(quadPath, qFill)
                        canvas.drawPath(quadPath, qStroke)
                    }
                } else {
                    canvas.drawPath(polygonPath, if (block.hasObservations) obsFillPaint else nullFillPaint)
                }

                val isSelected = selected != null && selected == block.utmCode
                canvas.drawPath(
                    polygonPath,
                    when {
                        isSelected -> selectedStrokePaint
                        block.hasObservations -> obsStrokePaint
                        else -> nullStrokePaint
                    }
                )

                // UTM-code in het midden tekenen zodra het hok groot genoeg is op het scherm
                projection.toPixels(corners[0], pWest)
                projection.toPixels(corners[1], pEast)
                val blockWidthPx = hypot(
                    (pEast.x - pWest.x).toDouble(),
                    (pEast.y - pWest.y).toDouble()
                ).toFloat()
                if (blockWidthPx >= minWidthForLabelPx) {
                    projection.toPixels(block.center, pt)
                    val cx = pt.x.toFloat()
                    val cy = pt.y.toFloat() - textYOffset
                    canvas.drawText(block.utmCode, cx, cy, labelHaloPaint)
                    canvas.drawText(block.utmCode, cx, cy, labelTextPaint)
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Canvas Overlay 2: Standplaatsen (groene ✓ in cirkel), peilingspijlen &
    // groene 'dashed' simultane pijlen (◄- - - -►)
    // -------------------------------------------------------------------------

    private class OverviewConnectionsAndStationsOverlay : Overlay() {
        @Volatile
        private var stations: List<GeoPoint> = emptyList()

        @Volatile
        private var bearingArrows: List<BearingArrow> = emptyList()

        @Volatile
        private var simultaneousArrows: List<SimultaneousArrow> = emptyList()

        @Volatile
        private var showStations: Boolean = true

        @Volatile
        private var showArrows: Boolean = true

        private var cachedDensity = -1f
        private var colorsInitialized = false
        private val startPt = Point()
        private val endPt = Point()
        private val arrowPath = Path()
        private val checkPath = Path()

        private val bearingCasingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B30D1110")
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val bearingLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFFFC107")
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val bearingArrowOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B30D1110")
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }
        private val bearingArrowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFFFC107")
            style = Paint.Style.FILL
        }

        private val simultaneousCasingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CC0D1110")
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val simultaneousDashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF22C55E")
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val simultaneousArrowOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CC0D1110")
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }
        private val simultaneousArrowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF22C55E")
            style = Paint.Style.FILL
        }

        private val stationFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF43A047")
            style = Paint.Style.FILL
        }
        private val stationStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
        }
        private val stationCheckPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        fun setData(
            stations: List<GeoPoint>,
            bearingArrows: List<BearingArrow>,
            simultaneousArrows: List<SimultaneousArrow>
        ) {
            this.stations = stations
            this.bearingArrows = bearingArrows
            this.simultaneousArrows = simultaneousArrows
        }

        fun setVisibilityFlags(showStations: Boolean, showArrows: Boolean) {
            this.showStations = showStations
            this.showArrows = showArrows
        }

        private fun drawArrowHead(
            canvas: Canvas,
            tipX: Float,
            tipY: Float,
            dirX: Float,
            dirY: Float,
            headLength: Float,
            halfWidth: Float,
            outlinePaint: Paint,
            fillPaint: Paint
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
            canvas.drawPath(arrowPath, outlinePaint)
            canvas.drawPath(arrowPath, fillPaint)
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val ctx = mapView.context
            if (!colorsInitialized) {
                colorsInitialized = true
                stationFillPaint.color = ContextCompat.getColor(
                    ctx,
                    R.color.map_station_visited_observation
                )
                val simColor = ContextCompat.getColor(ctx, R.color.map_simultaneous_line)
                simultaneousDashedPaint.color = simColor
                simultaneousArrowFillPaint.color = simColor
            }

            val density = ctx.resources.displayMetrics.density
            if (density != cachedDensity) {
                cachedDensity = density
                bearingCasingPaint.strokeWidth = 4.6f * density
                bearingLinePaint.strokeWidth = 2.8f * density
                bearingArrowOutlinePaint.strokeWidth = 1.8f * density

                val dashPattern = DashPathEffect(floatArrayOf(12f * density, 9f * density), 0f)
                simultaneousCasingPaint.strokeWidth = 6.5f * density
                simultaneousCasingPaint.pathEffect = dashPattern
                simultaneousDashedPaint.strokeWidth = 4.0f * density
                simultaneousDashedPaint.pathEffect = dashPattern
                simultaneousArrowOutlinePaint.strokeWidth = 2.0f * density

                stationStrokePaint.strokeWidth = 2.0f * density
                stationCheckPaint.strokeWidth = 2.2f * density
            }

            val projection = mapView.projection

            if (showArrows) {
                val bearingRetractEnd = 10f * density
                val bearingHeadLen = 12f * density
                val bearingHalfW = 6f * density
                val bArrows = bearingArrows
                for (i in 0 until bArrows.size) {
                    val arrow = bArrows[i]
                    projection.toPixels(arrow.from, startPt)
                    projection.toPixels(arrow.to, endPt)
                    val sx = startPt.x.toFloat()
                    val sy = startPt.y.toFloat()
                    val ex = endPt.x.toFloat()
                    val ey = endPt.y.toFloat()
                    val dx = ex - sx
                    val dy = ey - sy
                    val length = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    if (length < 2f) continue

                    val unitX = dx / length
                    val unitY = dy / length
                    val tipX = if (length > bearingRetractEnd + 4f * density) {
                        ex - unitX * bearingRetractEnd
                    } else {
                        ex
                    }
                    val tipY = if (length > bearingRetractEnd + 4f * density) {
                        ey - unitY * bearingRetractEnd
                    } else {
                        ey
                    }

                    canvas.drawLine(sx, sy, tipX, tipY, bearingCasingPaint)
                    canvas.drawLine(sx, sy, tipX, tipY, bearingLinePaint)
                    drawArrowHead(
                        canvas = canvas,
                        tipX = tipX,
                        tipY = tipY,
                        dirX = unitX,
                        dirY = unitY,
                        headLength = bearingHeadLen,
                        halfWidth = bearingHalfW,
                        outlinePaint = bearingArrowOutlinePaint,
                        fillPaint = bearingArrowFillPaint
                    )
                }

                // Groene 'dashed' pijl (◄- - - -►) tussen dichtstbijzijnde simultane exemplaren
                val simRetract = 11f * density
                val simHeadLength = 11f * density
                val simHalfWidth = 5.5f * density
                val sArrows = simultaneousArrows
                for (i in 0 until sArrows.size) {
                    val link = sArrows[i]
                    projection.toPixels(link.from, startPt)
                    projection.toPixels(link.to, endPt)
                    val sx = startPt.x.toFloat()
                    val sy = startPt.y.toFloat()
                    val ex = endPt.x.toFloat()
                    val ey = endPt.y.toFloat()
                    val dx = ex - sx
                    val dy = ey - sy
                    val length = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    if (length < 2f) continue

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

                        canvas.drawLine(lineStartX, lineStartY, lineEndX, lineEndY, simultaneousCasingPaint)
                        canvas.drawLine(lineStartX, lineStartY, lineEndX, lineEndY, simultaneousDashedPaint)

                        drawArrowHead(
                            canvas = canvas,
                            tipX = tipAX,
                            tipY = tipAY,
                            dirX = -unitX,
                            dirY = -unitY,
                            headLength = simHeadLength,
                            halfWidth = simHalfWidth,
                            outlinePaint = simultaneousArrowOutlinePaint,
                            fillPaint = simultaneousArrowFillPaint
                        )
                        drawArrowHead(
                            canvas = canvas,
                            tipX = tipBX,
                            tipY = tipBY,
                            dirX = unitX,
                            dirY = unitY,
                            headLength = simHeadLength,
                            halfWidth = simHalfWidth,
                            outlinePaint = simultaneousArrowOutlinePaint,
                            fillPaint = simultaneousArrowFillPaint
                        )
                    } else {
                        canvas.drawLine(sx, sy, ex, ey, simultaneousCasingPaint)
                        canvas.drawLine(sx, sy, ex, ey, simultaneousDashedPaint)
                    }
                }
            }

            // Groene 'checked-V in een cirkel'-standplaatsen (#43A047 + witte rand + wit vinkje ✓)
            if (showStations) {
                val visitedRadius = 8f * density
                val stList = stations
                for (i in 0 until stList.size) {
                    projection.toPixels(stList[i], startPt)
                    val cx = startPt.x.toFloat()
                    val cy = startPt.y.toFloat()
                    canvas.drawCircle(cx, cy, visitedRadius, stationFillPaint)
                    canvas.drawCircle(cx, cy, visitedRadius, stationStrokePaint)
                    checkPath.reset()
                    checkPath.moveTo(cx - 3.2f * density, cy + 0.2f * density)
                    checkPath.lineTo(cx - 0.8f * density, cy + 2.8f * density)
                    checkPath.lineTo(cx + 3.8f * density, cy - 2.6f * density)
                    canvas.drawPath(checkPath, stationCheckPaint)
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Canvas Overlay 3: ALLE ingezonden waarnemingen + hit-testing op kaarttik
    // -------------------------------------------------------------------------

    private class OverviewMarkersOverlay(
        private val onMarkersTapped: (List<OverviewObservation>) -> Unit,
        private val onUtmBlockTapped: (RenderedUtmBlock) -> Unit,
        private val onEmptyTapped: () -> Unit
    ) : Overlay() {
        @Volatile
        private var markers: List<RenderedMarker> = emptyList()

        @Volatile
        private var blocks: List<RenderedUtmBlock> = emptyList()

        @Volatile
        private var selectedObservationId: String? = null

        private var cachedDensity = -1f
        private var colorsInitialized = false
        private val screenPt = Point()

        private val markerOuterHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CC080E14")
            style = Paint.Style.FILL
        }
        private val markerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val markerStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
        }
        private val selectedGlowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4038BDF8")
            style = Paint.Style.FILL
        }
        private val selectedRingStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF38BDF8")
            style = Paint.Style.STROKE
        }
        private val countTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6121A24")
            style = Paint.Style.FILL
        }
        private val labelBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF38BDF8")
            style = Paint.Style.STROKE
        }
        private val labelSimBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF22C55E")
            style = Paint.Style.STROKE
        }
        private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        fun setData(markers: List<RenderedMarker>, blocks: List<RenderedUtmBlock>) {
            this.markers = markers
            this.blocks = blocks
        }

        fun setSelectedObservationId(observationId: String?) {
            selectedObservationId = observationId
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled) return
            val items = markers
            if (items.isEmpty()) return

            val ctx = mapView.context
            if (!colorsInitialized) {
                colorsInitialized = true
                val cyanBright = ContextCompat.getColor(ctx, R.color.vt5_glass_cyan_bright)
                val simGreen = ContextCompat.getColor(ctx, R.color.map_simultaneous_line)
                selectedRingStrokePaint.color = cyanBright
                labelBorderPaint.color = cyanBright
                labelSimBorderPaint.color = simGreen
            }

            val density = ctx.resources.displayMetrics.density
            if (density != cachedDensity) {
                cachedDensity = density
                markerStrokePaint.strokeWidth = 2.0f * density
                selectedRingStrokePaint.strokeWidth = 2.8f * density
                countTextPaint.textSize = 11f * density
                labelBorderPaint.strokeWidth = 1.4f * density
                labelSimBorderPaint.strokeWidth = 1.8f * density
                labelTextPaint.textSize = 11f * density
            }

            val projection = mapView.projection
            val selectedId = selectedObservationId
            val baseRadius = 9.0f * density
            val multiRadius = 11.0f * density
            val haloExtra = 2.0f * density
            val selectedGlowRadius = 17.0f * density

            val badgePaddingH = 5.5f * density
            val badgeHeight = 17f * density
            val badgeRadius = 8.5f * density
            val labelOffsetX = 14f * density
            val labelOffsetY = -14f * density
            val labelTextYOffset = (labelTextPaint.descent() + labelTextPaint.ascent()) / 2f
            val countTextYOffset = (countTextPaint.descent() + countTextPaint.ascent()) / 2f

            // Teken eerst niet-geselecteerde markers, daarna de geselecteerde bovenop
            var selectedMarker: RenderedMarker? = null
            for (i in 0 until items.size) {
                val item = items[i]
                if (selectedId != null && item.observation.uniqueId == selectedId) {
                    selectedMarker = item
                    continue
                }
                drawSingleMarker(
                    canvas = canvas,
                    projection = projection,
                    item = item,
                    isSelected = false,
                    baseRadius = baseRadius,
                    multiRadius = multiRadius,
                    haloExtra = haloExtra,
                    selectedGlowRadius = selectedGlowRadius,
                    badgePaddingH = badgePaddingH,
                    badgeHeight = badgeHeight,
                    badgeRadius = badgeRadius,
                    labelOffsetX = labelOffsetX,
                    labelOffsetY = labelOffsetY,
                    labelTextYOffset = labelTextYOffset,
                    countTextYOffset = countTextYOffset
                )
            }
            selectedMarker?.let { selected ->
                drawSingleMarker(
                    canvas = canvas,
                    projection = projection,
                    item = selected,
                    isSelected = true,
                    baseRadius = baseRadius,
                    multiRadius = multiRadius,
                    haloExtra = haloExtra,
                    selectedGlowRadius = selectedGlowRadius,
                    badgePaddingH = badgePaddingH,
                    badgeHeight = badgeHeight,
                    badgeRadius = badgeRadius,
                    labelOffsetX = labelOffsetX,
                    labelOffsetY = labelOffsetY,
                    labelTextYOffset = labelTextYOffset,
                    countTextYOffset = countTextYOffset
                )
            }
        }

        private fun drawSingleMarker(
            canvas: Canvas,
            projection: org.osmdroid.views.Projection,
            item: RenderedMarker,
            isSelected: Boolean,
            baseRadius: Float,
            multiRadius: Float,
            haloExtra: Float,
            selectedGlowRadius: Float,
            badgePaddingH: Float,
            badgeHeight: Float,
            badgeRadius: Float,
            labelOffsetX: Float,
            labelOffsetY: Float,
            labelTextYOffset: Float,
            countTextYOffset: Float
        ) {
            val obs = item.observation
            projection.toPixels(item.position, screenPt)
            val cx = screenPt.x.toFloat()
            val cy = screenPt.y.toFloat()
            val radius = if (obs.individualCount > 1) multiRadius else baseRadius

            if (isSelected) {
                canvas.drawCircle(cx, cy, selectedGlowRadius, selectedGlowFillPaint)
                canvas.drawCircle(cx, cy, selectedGlowRadius, selectedRingStrokePaint)
            }

            canvas.drawCircle(cx, cy, radius + haloExtra, markerOuterHaloPaint)
            markerFillPaint.color = obs.colorInt
            canvas.drawCircle(cx, cy, radius, markerFillPaint)
            canvas.drawCircle(cx, cy, radius, markerStrokePaint)

            if (obs.individualCount > 1) {
                canvas.drawText(
                    obs.individualCount.toString(),
                    cx,
                    cy - countTextYOffset,
                    countTextPaint
                )
            }

            // Waarnemingscode-label (A, B, ...) naast de marker
            val code = obs.observationCode
            if (code.isNotEmpty()) {
                val lx = cx + labelOffsetX
                val ly = cy + labelOffsetY
                val textWidth = labelTextPaint.measureText(code)
                val halfW = max(badgeRadius, textWidth / 2f + badgePaddingH)
                val halfH = badgeHeight / 2f
                canvas.drawRoundRect(
                    lx - halfW,
                    ly - halfH,
                    lx + halfW,
                    ly + halfH,
                    badgeRadius,
                    badgeRadius,
                    labelBgPaint
                )
                canvas.drawRoundRect(
                    lx - halfW,
                    ly - halfH,
                    lx + halfW,
                    ly + halfH,
                    badgeRadius,
                    badgeRadius,
                    if (obs.simultaneous) labelSimBorderPaint else labelBorderPaint
                )
                canvas.drawText(code, lx, ly - labelTextYOffset, labelTextPaint)
            }
        }

        override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
            val tapX = e.x
            val tapY = e.y
            val density = mapView.context.resources.displayMetrics.density
            val maxDistPx = HIT_RADIUS_DP * density
            val maxDistSq = maxDistPx * maxDistPx
            val projection = mapView.projection

            // 1. Zoek alle zichtbare waarnemingsmarkers binnen 36dp (gesorteerd op afstand)
            val hits = ArrayList<Pair<Float, OverviewObservation>>()
            val items = markers
            for (i in 0 until items.size) {
                val item = items[i]
                projection.toPixels(item.position, screenPt)
                val dx = screenPt.x - tapX
                val dy = screenPt.y - tapY
                val distSq = dx * dx + dy * dy
                if (distSq <= maxDistSq) {
                    hits += distSq to item.observation
                }
            }

            if (hits.isNotEmpty()) {
                hits.sortWith(
                    compareBy<Pair<Float, OverviewObservation>>(
                        { it.first },
                        { -it.second.observedAtMillis },
                        { it.second.observationCode }
                    )
                )
                onMarkersTapped(hits.map { it.second })
                return true
            }

            // 2. Geen waarnemingsmarker geraakt -> controleer getelde UTM-hokken
            val geoTap = projection.fromPixels(tapX.toInt(), tapY.toInt())
            val tapLat = geoTap.latitude
            val tapLon = geoTap.longitude
            val utmBlocks = blocks
            for (i in 0 until utmBlocks.size) {
                val block = utmBlocks[i]
                if (isPointInPolygon(tapLat, tapLon, block.corners)) {
                    onUtmBlockTapped(block)
                    return true
                }
            }

            // 3. Buiten hokken en markers getikt -> popup netjes sluiten
            onEmptyTapped()
            return false
        }

        private fun isPointInPolygon(lat: Double, lon: Double, corners: List<GeoPoint>): Boolean {
            if (corners.size < 3) return false
            var inside = false
            var j = corners.lastIndex
            for (i in corners.indices) {
                val xi = corners[i].longitude
                val yi = corners[i].latitude
                val xj = corners[j].longitude
                val yj = corners[j].latitude
                val intersects = ((yi > lat) != (yj > lat)) &&
                    (lon < (xj - xi) * (lat - yi) / ((yj - yi).takeIf { it != 0.0 } ?: 1e-12) + xi)
                if (intersects) inside = !inside
                j = i
            }
            return inside
        }
    }
}
