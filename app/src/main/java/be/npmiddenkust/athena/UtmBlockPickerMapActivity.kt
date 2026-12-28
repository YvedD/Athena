package be.npmiddenkust.athena

import android.Manifest
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point as ScreenPoint
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.databinding.ActivityUtmBlockPickerMapBinding
import com.google.android.material.button.MaterialButton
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
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Overlay
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Volledig scherm kaartkiezer waarmee de gebruiker toegewezen 1×1 km UTM-hokken
 * visueel kan selecteren en deselecteren (bewust zonder 500×500 m kwadranten).
 */
class UtmBlockPickerMapActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SELECTED_UTM_BLOCKS = "be.npmiddenkust.athena.SELECTED_UTM_BLOCKS"
        const val EXTRA_HOME_LATITUDE = "be.npmiddenkust.athena.HOME_LATITUDE"
        const val EXTRA_HOME_LONGITUDE = "be.npmiddenkust.athena.HOME_LONGITUDE"
        private const val STATE_SELECTED_CODES = "selected_utm_codes"
        private const val MIN_GRID_ZOOM = 10.5
        private const val DEFAULT_BELGIUM_LAT = 51.215
        private const val DEFAULT_BELGIUM_LON = 2.927
    }

    private enum class MapLayer {
        TOPO,
        OSM,
        SATELLITE
    }

    private data class UtmCellQuad(
        val fullCode: String,
        val labelCode: String,
        val southWest: GeoPoint,
        val southEast: GeoPoint,
        val northEast: GeoPoint,
        val northWest: GeoPoint,
        val center: GeoPoint
    )

    private data class UtmGridSnapshot(
        val visibleCells: List<UtmCellQuad>,
        val selectedCells: List<UtmCellQuad>,
        val tooZoomedOut: Boolean
    )

    private lateinit var binding: ActivityUtmBlockPickerMapBinding
    private val selectedCodes: MutableSet<String> = linkedSetOf()
    private var pendingHighlightCode: String? = null
    private var activeConfirmDialog: Dialog? = null

    private var activeLayer: MapLayer = MapLayer.TOPO
    private var isRedLightEnabled: Boolean = false
    private var isSyncingChips: Boolean = false

    private var homePoint: GeoPoint? = null
    private var gpsPoint: GeoPoint? = null
    private var gridJob: Job? = null
    private var lastGridKey: String? = null

    private val utmGridOverlay = UtmPickerGridOverlay()
    private val referenceOverlay = ReferencePointsOverlay()

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (granted) {
                centerOnCurrentGps(showToastIfMissing = true)
            } else {
                Toast.makeText(this, getString(R.string.utm_picker_no_gps_toast), Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContext = applicationContext
        OfflineMapCacheManager.applyConfigurationDefaults(appContext)
        lifecycleScope.launch(Dispatchers.IO) {
            OfflineMapCacheManager.configure(appContext)
        }

        binding = ActivityUtmBlockPickerMapBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.utmPickerOverlayContainer) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val restored = savedInstanceState?.getStringArrayList(STATE_SELECTED_CODES)
            ?: intent.getStringArrayListExtra(EXTRA_SELECTED_UTM_BLOCKS)
        restored.orEmpty()
            .mapNotNull { UtmUtil.parseAssignedBlock(it)?.code }
            .forEach { selectedCodes.add(it) }

        val homeLat = intent.getDoubleExtra(EXTRA_HOME_LATITUDE, Double.NaN)
        val homeLon = intent.getDoubleExtra(EXTRA_HOME_LONGITUDE, Double.NaN)
        if (homeLat.isFinite() && homeLon.isFinite()) {
            homePoint = GeoPoint(homeLat, homeLon)
        }

        val resolvedTheme = NightVisionHelper.resolveActiveMode(this)
        isRedLightEnabled = resolvedTheme == NightVisionHelper.MapThemeMode.RED_LIGHT
        activeLayer = MapLayer.TOPO

        setupMapView()
        setupListeners()
        syncLayerChips()
        applyMapTheme()
        renderSelectionUi()
        positionMapInitially()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(STATE_SELECTED_CODES, ArrayList(selectedCodes.sorted()))
    }

    override fun onResume() {
        super.onResume()
        binding.utmPickerMapView.onResume()
        NightVisionHelper.applyWindowNightDimming(window, isRedLightEnabled)
    }

    override fun onPause() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        binding.utmPickerMapView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        gridJob?.cancel()
        activeConfirmDialog?.dismiss()
        activeConfirmDialog = null
        NightVisionHelper.applyWindowNightDimming(window, false)
        super.onDestroy()
    }

    private fun setupMapView() {
        val map = binding.utmPickerMapView
        map.setMultiTouchControls(true)
        map.minZoomLevel = 7.5
        map.maxZoomLevel = 18.0
        map.isTilesScaledToDpi = true

        val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                if (p != null) {
                    handleMapTap(p)
                }
                return true
            }

            override fun longPressHelper(p: GeoPoint?): Boolean = false
        })

        map.overlays.add(eventsOverlay)
        map.overlays.add(utmGridOverlay)
        map.overlays.add(referenceOverlay)

        map.addMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean {
                scheduleGridUpdate()
                return false
            }

            override fun onZoom(event: ZoomEvent?): Boolean {
                scheduleGridUpdate()
                return false
            }
        })

        map.post {
            scheduleGridUpdate(force = true)
        }
    }

    private fun setupListeners() {
        binding.btnUtmPickerBack.setOnClickListener { finish() }

        binding.btnUtmPickerSave.setOnClickListener {
            val resultIntent = Intent().apply {
                putStringArrayListExtra(
                    EXTRA_SELECTED_UTM_BLOCKS,
                    ArrayList(selectedCodes.sorted())
                )
            }
            setResult(RESULT_OK, resultIntent)
            finish()
        }

        binding.btnUtmPickerMyLocation.setOnClickListener {
            if (DeviceLocationHelper.hasLocationPermission(this)) {
                centerOnCurrentGps(showToastIfMissing = true)
            } else {
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        }

        binding.chipLayerTopo.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingChips) return@setOnCheckedChangeListener
            if (isChecked) {
                activeLayer = MapLayer.TOPO
                syncLayerChips()
                applyMapTheme()
            } else if (activeLayer == MapLayer.TOPO) {
                syncLayerChips()
            }
        }

        binding.chipLayerOsm.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingChips) return@setOnCheckedChangeListener
            if (isChecked) {
                activeLayer = MapLayer.OSM
                syncLayerChips()
                applyMapTheme()
            } else if (activeLayer == MapLayer.OSM) {
                syncLayerChips()
            }
        }

        binding.chipLayerSatellite.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingChips) return@setOnCheckedChangeListener
            if (isChecked) {
                activeLayer = MapLayer.SATELLITE
                if (isRedLightEnabled) {
                    isRedLightEnabled = false
                }
                syncLayerChips()
                applyMapTheme()
            } else if (activeLayer == MapLayer.SATELLITE) {
                syncLayerChips()
            }
        }

        binding.chipLayerRedLight.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingChips) return@setOnCheckedChangeListener
            isRedLightEnabled = isChecked
            if (isChecked && activeLayer == MapLayer.SATELLITE) {
                activeLayer = MapLayer.TOPO
            }
            syncLayerChips()
            applyMapTheme()
        }
    }

    private fun syncLayerChips() {
        isSyncingChips = true
        try {
            binding.chipLayerTopo.isChecked = activeLayer == MapLayer.TOPO
            binding.chipLayerOsm.isChecked = activeLayer == MapLayer.OSM
            binding.chipLayerSatellite.isChecked = activeLayer == MapLayer.SATELLITE
            binding.chipLayerRedLight.isChecked = isRedLightEnabled
        } finally {
            isSyncingChips = false
        }
    }

    private fun applyMapTheme() {
        val map = binding.utmPickerMapView
        val tileSource = when (activeLayer) {
            MapLayer.TOPO -> AthenaMapTileSources.openTopoMap
            MapLayer.OSM -> TileSourceFactory.MAPNIK
            MapLayer.SATELLITE -> AthenaMapTileSources.satellite
        }
        if (map.tileProvider.tileSource.name() != tileSource.name()) {
            map.setTileSource(tileSource)
        }

        val themeMode = if (isRedLightEnabled) {
            NightVisionHelper.MapThemeMode.RED_LIGHT
        } else {
            NightVisionHelper.MapThemeMode.DAY
        }
        NightVisionHelper.applyToMapView(
            map,
            themeMode,
            isSatellite = activeLayer == MapLayer.SATELLITE
        )
        NightVisionHelper.applyWindowNightDimming(window, isRedLightEnabled)

        val lightBg = !isRedLightEnabled && activeLayer != MapLayer.SATELLITE
        utmGridOverlay.updateStyle(this, lightBg = lightBg, isRedLight = isRedLightEnabled)
        referenceOverlay.updateStyle(this, isRedLight = isRedLightEnabled)
        map.invalidate()
    }

    private fun positionMapInitially() {
        val map = binding.utmPickerMapView
        val lastKnown = DeviceLocationHelper.getBestLastKnownLocation(this)
        if (lastKnown != null) {
            gpsPoint = GeoPoint(lastKnown.latitude, lastKnown.longitude)
        }
        referenceOverlay.setPoints(homePoint, gpsPoint)

        val selectedGeometries = selectedCodes.mapNotNull { code ->
            runCatching { buildCellQuadForCode(code) }.getOrNull()
        }
        when {
            selectedGeometries.size > 1 -> {
                val allPoints = selectedGeometries.flatMap {
                    listOf(it.southWest, it.southEast, it.northEast, it.northWest)
                }
                val box = BoundingBox.fromGeoPoints(allPoints)
                map.post {
                    if (!isFinishing && !isDestroyed) {
                        map.zoomToBoundingBox(box, false, (64 * resources.displayMetrics.density).roundToInt())
                        if (map.zoomLevelDouble > 13.5) {
                            map.controller.setZoom(13.5)
                        }
                        scheduleGridUpdate(force = true)
                    }
                }
            }
            selectedGeometries.size == 1 -> {
                map.controller.setZoom(12.8)
                map.controller.setCenter(selectedGeometries.first().center)
            }
            homePoint != null -> {
                map.controller.setZoom(12.5)
                map.controller.setCenter(homePoint)
            }
            gpsPoint != null -> {
                map.controller.setZoom(12.5)
                map.controller.setCenter(gpsPoint)
            }
            else -> {
                map.controller.setZoom(11.5)
                map.controller.setCenter(GeoPoint(DEFAULT_BELGIUM_LAT, DEFAULT_BELGIUM_LON))
                if (DeviceLocationHelper.hasLocationPermission(this)) {
                    centerOnCurrentGps(showToastIfMissing = false)
                }
            }
        }
    }

    private fun centerOnCurrentGps(showToastIfMissing: Boolean) {
        lifecycleScope.launch {
            val location = try {
                DeviceLocationHelper.fetchCurrentLocation(applicationContext)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (isFinishing || isDestroyed) return@launch
            if (location != null) {
                val point = GeoPoint(location.latitude, location.longitude)
                gpsPoint = point
                referenceOverlay.setPoints(homePoint, gpsPoint)
                val map = binding.utmPickerMapView
                if (map.zoomLevelDouble < 12.0) {
                    map.controller.setZoom(12.5)
                }
                map.controller.animateTo(point)
                scheduleGridUpdate(force = true)
            } else if (showToastIfMissing) {
                Toast.makeText(
                    this@UtmBlockPickerMapActivity,
                    getString(R.string.utm_picker_no_gps_toast),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun handleMapTap(point: GeoPoint) {
        val map = binding.utmPickerMapView
        if (map.zoomLevelDouble < MIN_GRID_ZOOM) {
            Toast.makeText(this, getString(R.string.utm_picker_zoom_in_toast), Toast.LENGTH_SHORT).show()
            map.controller.animateTo(point, 12.2, 450L)
            return
        }

        val block = resolveBlockAt(point) ?: return
        val displayLabel = "${block.code.take(3)} ${block.displayCode}"
        val alreadySelected = block.code in selectedCodes

        pendingHighlightCode = block.code
        utmGridOverlay.setSelectionState(selectedCodes.toSet(), pendingHighlightCode)
        map.invalidate()

        showBlockConfirmDialog(
            blockCode = block.code,
            displayLabel = displayLabel,
            isAlreadySelected = alreadySelected
        )
    }

    private fun resolveBlockAt(point: GeoPoint): UtmUtil.AssignedBlock? = try {
        val utm = UTM.from(Point.point(point.longitude, point.latitude))
        val mgrs = utm.toMGRS()
        val hok = UtmUtil.hokFor(mgrs)
        UtmUtil.parseAssignedBlock("${mgrs.zone}${mgrs.band}$hok")
    } catch (_: Exception) {
        null
    }

    private fun showBlockConfirmDialog(
        blockCode: String,
        displayLabel: String,
        isAlreadySelected: Boolean
    ) {
        activeConfirmDialog?.dismiss()
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val view = layoutInflater.inflate(R.layout.dialog_glass_confirm, null, false)

        val titleView = view.findViewById<TextView>(R.id.tv_confirm_title)
        val messageView = view.findViewById<TextView>(R.id.tv_confirm_message)
        val negativeButton = view.findViewById<MaterialButton>(R.id.btn_confirm_negative)
        val positiveButton = view.findViewById<MaterialButton>(R.id.btn_confirm_positive)
        val destructiveButton = view.findViewById<MaterialButton>(R.id.btn_confirm_destructive)

        if (isAlreadySelected) {
            titleView.text = getString(R.string.utm_picker_remove_dialog_title, displayLabel)
            messageView.text = getString(R.string.utm_picker_remove_dialog_message, displayLabel)
            positiveButton.visibility = View.GONE
            destructiveButton.visibility = View.VISIBLE
            destructiveButton.text = getString(R.string.utm_picker_action_remove)
            destructiveButton.setOnClickListener {
                selectedCodes.remove(blockCode)
                dialog.dismiss()
                renderSelectionUi()
                scheduleGridUpdate(force = true)
            }
        } else {
            titleView.text = getString(R.string.utm_picker_add_dialog_title, displayLabel)
            messageView.text = getString(R.string.utm_picker_add_dialog_message, displayLabel)
            positiveButton.visibility = View.VISIBLE
            destructiveButton.visibility = View.GONE
            positiveButton.text = getString(R.string.utm_picker_action_ok)
            positiveButton.setOnClickListener {
                selectedCodes.add(blockCode)
                dialog.dismiss()
                renderSelectionUi()
                scheduleGridUpdate(force = true)
            }
        }

        negativeButton.setOnClickListener { dialog.dismiss() }

        dialog.setContentView(view)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.setOnDismissListener {
            if (activeConfirmDialog === dialog) {
                activeConfirmDialog = null
            }
            pendingHighlightCode = null
            utmGridOverlay.setSelectionState(selectedCodes.toSet(), null)
            binding.utmPickerMapView.invalidate()
        }
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val metrics = resources.displayMetrics
            val maxWidth = minOf(
                (metrics.widthPixels * 0.90f).toInt(),
                (440 * metrics.density).toInt()
            )
            setLayout(maxWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        activeConfirmDialog = dialog
        dialog.show()
    }

    private fun renderSelectionUi() {
        binding.tvUtmPickerCountBadge.text =
            getString(R.string.utm_picker_count_badge_format, selectedCodes.size)
        val hasItems = selectedCodes.isNotEmpty()
        binding.tvUtmPickerEmptyHint.isVisible = !hasItems
        binding.utmPickerChipsScroll.isVisible = hasItems

        binding.utmPickerSelectedChips.removeAllViews()
        selectedCodes.sorted().forEach { code ->
            val block = UtmUtil.parseAssignedBlock(code)
            val label = block?.let { "${code.take(3)} ${it.displayCode}" } ?: code
            val chip = layoutInflater.inflate(
                R.layout.view_chip,
                binding.utmPickerSelectedChips,
                false
            ) as Chip
            chip.apply {
                text = label
                isCheckable = false
                isCloseIconVisible = true
                contentDescription = getString(R.string.profile_utm_chip_desc, label)
                setOnClickListener {
                    buildCellQuadForCode(code)?.let { quad ->
                        binding.utmPickerMapView.controller.animateTo(quad.center)
                    }
                }
                setOnCloseIconClickListener {
                    selectedCodes.remove(code)
                    renderSelectionUi()
                    scheduleGridUpdate(force = true)
                }
            }
            binding.utmPickerSelectedChips.addView(chip)
        }
    }

    private fun scheduleGridUpdate(force: Boolean = false) {
        val map = binding.utmPickerMapView
        if (map.width <= 0 || map.height <= 0) return

        val box = map.boundingBox
        val zoom = map.zoomLevelDouble
        val center = GeoPoint(map.mapCenter.latitude, map.mapCenter.longitude)
        val selectedKey = selectedCodes.sorted().joinToString(",")
        val key = String.format(
            java.util.Locale.US,
            "%.3f:%.3f:%.3f:%.3f:%.1f:%s",
            box.latSouth,
            box.latNorth,
            box.lonWest,
            box.lonEast,
            zoom,
            selectedKey
        )
        if (!force && key == lastGridKey) return
        lastGridKey = key

        val screenSamples = listOf(
            GeoPoint(box.latNorth, box.lonWest),
            GeoPoint(box.latNorth, box.lonEast),
            GeoPoint(box.latSouth, box.lonWest),
            GeoPoint(box.latSouth, box.lonEast),
            center
        )
        val selectedSnapshot = selectedCodes.toSet()

        gridJob?.cancel()
        gridJob = lifecycleScope.launch {
            val snapshot = withContext(Dispatchers.Default) {
                computeGridSnapshot(
                    center = center,
                    screenSamples = screenSamples,
                    zoom = zoom,
                    selectedCodesSnapshot = selectedSnapshot
                )
            }
            if (!isFinishing && !isDestroyed) {
                utmGridOverlay.setSnapshot(snapshot, selectedCodes.toSet(), pendingHighlightCode)
                binding.tvUtmPickerZoomHint.isVisible = snapshot.tooZoomedOut
                binding.utmPickerMapView.invalidate()
            }
        }
    }

    private suspend fun computeGridSnapshot(
        center: GeoPoint,
        screenSamples: List<GeoPoint>,
        zoom: Double,
        selectedCodesSnapshot: Set<String>
    ): UtmGridSnapshot {
        val selectedCells = selectedCodesSnapshot.sorted().mapNotNull { code ->
            currentCoroutineContext().ensureActive()
            buildCellQuadForCode(code)
        }

        if (zoom < MIN_GRID_ZOOM) {
            return UtmGridSnapshot(
                visibleCells = emptyList(),
                selectedCells = selectedCells,
                tooZoomedOut = true
            )
        }

        val centerUtm = try {
            UTM.from(Point.point(center.longitude, center.latitude))
        } catch (_: Exception) {
            return UtmGridSnapshot(emptyList(), selectedCells, tooZoomedOut = false)
        }

        val zoneSamples = screenSamples.mapNotNull { pt ->
            try {
                UTM.from(Point.point(pt.longitude, pt.latitude))
            } catch (_: Exception) {
                null
            }
        }.toMutableList().apply { add(centerUtm) }
        val zoneGroups = zoneSamples.groupBy { it.zone to it.hemisphere }

        val visibleCells = ArrayList<UtmCellQuad>()
        var exceededLimit = false

        zoneGroups.forEach { (zoneKey, samples) ->
            currentCoroutineContext().ensureActive()
            val (zone, hemisphere) = zoneKey
            val firstEasting = floor(samples.minOf { it.easting } / 1000.0) * 1000.0 - 1000.0
            val lastEasting = floor(samples.maxOf { it.easting } / 1000.0) * 1000.0 + 1000.0
            val firstNorthing = floor(samples.minOf { it.northing } / 1000.0) * 1000.0 - 1000.0
            val lastNorthing = floor(samples.maxOf { it.northing } / 1000.0) * 1000.0 + 1000.0
            val colCount = ((lastEasting - firstEasting) / 1000.0).toInt() + 1
            val rowCount = ((lastNorthing - firstNorthing) / 1000.0).toInt() + 1
            if (colCount.toLong() * rowCount > 750L) {
                exceededLimit = true
                return@forEach
            }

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
                        val centerUtmCell = UTM(zone, hemisphere, e + 500.0, n + 500.0)
                        val centerPt = centerUtmCell.toPoint()
                        val mgrs = centerUtmCell.toMGRS()
                        val shortCode = UtmUtil.hokFor(mgrs)
                        val fullCode = "${mgrs.zone}${mgrs.band}$shortCode"
                        val label = if (zoneGroups.size > 1) {
                            "${mgrs.zone}${mgrs.band} $shortCode"
                        } else {
                            shortCode
                        }
                        visibleCells.add(
                            UtmCellQuad(
                                fullCode = fullCode,
                                labelCode = label,
                                southWest = GeoPoint(sw.latitude, sw.longitude),
                                southEast = GeoPoint(se.latitude, se.longitude),
                                northEast = GeoPoint(ne.latitude, ne.longitude),
                                northWest = GeoPoint(nw.latitude, nw.longitude),
                                center = GeoPoint(centerPt.latitude, centerPt.longitude)
                            )
                        )
                    } catch (_: Exception) {
                        // Sla eventuele randcellen over
                    }
                    n += 1000.0
                }
                e += 1000.0
            }
        }

        return UtmGridSnapshot(
            visibleCells = visibleCells,
            selectedCells = selectedCells,
            tooZoomedOut = exceededLimit && visibleCells.isEmpty()
        )
    }

    private fun buildCellQuadForCode(code: String): UtmCellQuad? {
        val block = UtmUtil.parseAssignedBlock(code) ?: return null
        return try {
            val e = block.easting
            val n = block.northing
            val sw = UTM(block.zone, block.hemisphere, e, n).toPoint()
            val se = UTM(block.zone, block.hemisphere, e + 1000.0, n).toPoint()
            val ne = UTM(block.zone, block.hemisphere, e + 1000.0, n + 1000.0).toPoint()
            val nw = UTM(block.zone, block.hemisphere, e, n + 1000.0).toPoint()
            val c = UTM(block.zone, block.hemisphere, e + 500.0, n + 500.0).toPoint()
            UtmCellQuad(
                fullCode = block.code,
                labelCode = block.displayCode,
                southWest = GeoPoint(sw.latitude, sw.longitude),
                southEast = GeoPoint(se.latitude, se.longitude),
                northEast = GeoPoint(ne.latitude, ne.longitude),
                northWest = GeoPoint(nw.latitude, nw.longitude),
                center = GeoPoint(c.latitude, c.longitude)
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Tekent uitsluitend het 1×1 km UTM-raster met hokcodes en duidelijke markering
     * van geselecteerde hokken (geen 500×500 m kwadranten).
     */
    private class UtmPickerGridOverlay : Overlay() {
        private var snapshot: UtmGridSnapshot? = null
        private var selectedCodes: Set<String> = emptySet()
        private var pendingCode: String? = null

        private val p0 = ScreenPoint()
        private val p1 = ScreenPoint()
        private val p2 = ScreenPoint()
        private val p3 = ScreenPoint()
        private val pCenter = ScreenPoint()

        private val regularPath = Path()
        private val selectedFillPath = Path()
        private val selectedStrokePath = Path()
        private val pendingPath = Path()

        private val regularStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        private val selectedFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val selectedStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        private val pendingFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val pendingStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        private val labelFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val labelHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        private var regularLabelColor: Int = Color.WHITE
        private var selectedLabelColor: Int = Color.WHITE
        private var labelHaloColor: Int = Color.BLACK
        private var baseTextSizePx: Float = 36f

        fun setSnapshot(data: UtmGridSnapshot, selected: Set<String>, pending: String?) {
            snapshot = data
            selectedCodes = selected
            pendingCode = pending
        }

        fun setSelectionState(selected: Set<String>, pending: String?) {
            selectedCodes = selected
            pendingCode = pending
        }

        fun updateStyle(context: Context, lightBg: Boolean, isRedLight: Boolean) {
            baseTextSizePx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP,
                13f,
                context.resources.displayMetrics
            )
            val density = context.resources.displayMetrics.density
            regularStrokePaint.strokeWidth = 1.2f * density
            selectedStrokePaint.strokeWidth = 2.6f * density
            pendingStrokePaint.strokeWidth = 3.2f * density

            when {
                isRedLight -> {
                    regularStrokePaint.color =
                        ContextCompat.getColor(context, R.color.map_grid_red_light_other)
                    selectedFillPaint.color =
                        ContextCompat.getColor(context, R.color.map_quadrant_done_red_light_fill)
                    selectedStrokePaint.color =
                        ContextCompat.getColor(context, R.color.map_assigned_block_red_light_stroke)
                    pendingFillPaint.color = Color.argb(95, 217, 75, 43)
                    pendingStrokePaint.color =
                        ContextCompat.getColor(context, R.color.night_vision_red_accent)
                    regularLabelColor =
                        ContextCompat.getColor(context, R.color.map_utm_code_red_light_other)
                    selectedLabelColor =
                        ContextCompat.getColor(context, R.color.map_utm_code_red_light_center)
                    labelHaloColor =
                        ContextCompat.getColor(context, R.color.map_utm_code_red_light_halo)
                }
                lightBg -> {
                    regularStrokePaint.color = Color.argb(150, 27, 94, 32)
                    selectedFillPaint.color = Color.argb(92, 34, 197, 94)
                    selectedStrokePaint.color = Color.rgb(16, 130, 62)
                    pendingFillPaint.color = Color.argb(95, 56, 189, 248)
                    pendingStrokePaint.color =
                        ContextCompat.getColor(context, R.color.vt5_glass_cyan_bright)
                    regularLabelColor =
                        ContextCompat.getColor(context, R.color.map_utm_code_light_center)
                    selectedLabelColor = Color.rgb(10, 66, 30)
                    labelHaloColor =
                        ContextCompat.getColor(context, R.color.map_utm_code_light_halo)
                }
                else -> {
                    regularStrokePaint.color = Color.argb(145, 215, 242, 220)
                    selectedFillPaint.color = Color.argb(100, 128, 217, 122)
                    selectedStrokePaint.color =
                        ContextCompat.getColor(context, R.color.vt5_green)
                    pendingFillPaint.color = Color.argb(105, 56, 189, 248)
                    pendingStrokePaint.color =
                        ContextCompat.getColor(context, R.color.vt5_glass_cyan_bright)
                    regularLabelColor =
                        ContextCompat.getColor(context, R.color.map_utm_code_dark_center)
                    selectedLabelColor = Color.WHITE
                    labelHaloColor =
                        ContextCompat.getColor(context, R.color.map_utm_code_dark_halo)
                }
            }
            labelHaloPaint.color = labelHaloColor
            labelHaloPaint.strokeWidth = 3f * density
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow) return
            val data = snapshot ?: return
            val proj = mapView.projection

            regularPath.reset()
            selectedFillPath.reset()
            selectedStrokePath.reset()
            pendingPath.reset()

            val cellsToDraw = if (data.visibleCells.isNotEmpty()) {
                data.visibleCells
            } else {
                data.selectedCells
            }

            val drawnCodes = HashSet<String>(cellsToDraw.size)
            for (cell in cellsToDraw) {
                drawnCodes.add(cell.fullCode)
                proj.toPixels(cell.southWest, p0)
                proj.toPixels(cell.southEast, p1)
                proj.toPixels(cell.northEast, p2)
                proj.toPixels(cell.northWest, p3)

                when {
                    cell.fullCode == pendingCode -> {
                        appendQuad(pendingPath)
                    }
                    cell.fullCode in selectedCodes -> {
                        appendQuad(selectedFillPath)
                        appendQuad(selectedStrokePath)
                    }
                    else -> {
                        appendQuad(regularPath)
                    }
                }
            }

            // Teken geselecteerde hokken die eventueel buiten de zichtbare grid-loop vielen
            for (cell in data.selectedCells) {
                if (cell.fullCode !in selectedCodes || cell.fullCode in drawnCodes) continue
                proj.toPixels(cell.southWest, p0)
                proj.toPixels(cell.southEast, p1)
                proj.toPixels(cell.northEast, p2)
                proj.toPixels(cell.northWest, p3)
                appendQuad(selectedFillPath)
                appendQuad(selectedStrokePath)
            }

            canvas.drawPath(regularPath, regularStrokePaint)
            canvas.drawPath(selectedFillPath, selectedFillPaint)
            canvas.drawPath(selectedStrokePath, selectedStrokePaint)
            canvas.drawPath(pendingPath, pendingFillPaint)
            canvas.drawPath(pendingPath, pendingStrokePaint)

            // Hokcodes in het midden van elke cel tekenen (enkel als cel breed genoeg is)
            val widthPx = canvas.width
            val heightPx = canvas.height
            for (cell in cellsToDraw) {
                proj.toPixels(cell.southWest, p0)
                proj.toPixels(cell.southEast, p1)
                proj.toPixels(cell.center, pCenter)
                if (pCenter.x < -80 || pCenter.x > widthPx + 80 ||
                    pCenter.y < -80 || pCenter.y > heightPx + 80
                ) {
                    continue
                }
                val cellWidthPx = hypot(
                    (p1.x - p0.x).toDouble(),
                    (p1.y - p0.y).toDouble()
                ).toFloat()
                val isSelected = cell.fullCode in selectedCodes || cell.fullCode == pendingCode
                if (cellWidthPx < 42f && !isSelected) continue

                val fittedSize = (cellWidthPx * 0.21f).coerceIn(baseTextSizePx * 0.68f, baseTextSizePx * 1.15f)
                labelFillPaint.textSize = fittedSize
                labelHaloPaint.textSize = fittedSize
                labelFillPaint.color = if (isSelected) selectedLabelColor else regularLabelColor

                val textY = pCenter.y - (labelFillPaint.descent() + labelFillPaint.ascent()) / 2f
                canvas.drawText(cell.labelCode, pCenter.x.toFloat(), textY, labelHaloPaint)
                canvas.drawText(cell.labelCode, pCenter.x.toFloat(), textY, labelFillPaint)
            }
        }

        private fun appendQuad(path: Path) {
            path.moveTo(p0.x.toFloat(), p0.y.toFloat())
            path.lineTo(p1.x.toFloat(), p1.y.toFloat())
            path.lineTo(p2.x.toFloat(), p2.y.toFloat())
            path.lineTo(p3.x.toFloat(), p3.y.toFloat())
            path.close()
        }
    }

    /**
     * Subtiele markeringen voor thuislocatie en huidige GPS-positie ter oriëntatie.
     */
    private class ReferencePointsOverlay : Overlay() {
        private var home: GeoPoint? = null
        private var gps: GeoPoint? = null
        private val screenPoint = ScreenPoint()
        private var density: Float = 2f

        private val gpsFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val gpsHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val homeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
        }

        fun setPoints(homePoint: GeoPoint?, gpsPoint: GeoPoint?) {
            home = homePoint
            gps = gpsPoint
        }

        fun updateStyle(context: Context, isRedLight: Boolean) {
            density = context.resources.displayMetrics.density
            borderPaint.strokeWidth = 2f * density
            if (isRedLight) {
                gpsFill.color = ContextCompat.getColor(context, R.color.night_vision_red_accent)
                gpsHalo.color = Color.argb(60, 217, 75, 43)
                homeFill.color = ContextCompat.getColor(context, R.color.map_navigation_current_red_light)
                borderPaint.color = ContextCompat.getColor(context, R.color.map_navigation_outline_red_light)
            } else {
                gpsFill.color = ContextCompat.getColor(context, R.color.vt5_glass_cyan_bright)
                gpsHalo.color = Color.argb(65, 56, 189, 248)
                homeFill.color = ContextCompat.getColor(context, R.color.vt5_orange)
                borderPaint.color = Color.WHITE
            }
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow) return
            val proj = mapView.projection
            home?.let { pt ->
                proj.toPixels(pt, screenPoint)
                val r = 7f * density
                canvas.drawCircle(screenPoint.x.toFloat(), screenPoint.y.toFloat(), r, homeFill)
                canvas.drawCircle(screenPoint.x.toFloat(), screenPoint.y.toFloat(), r, borderPaint)
            }
            gps?.let { pt ->
                proj.toPixels(pt, screenPoint)
                val r = 6.5f * density
                canvas.drawCircle(screenPoint.x.toFloat(), screenPoint.y.toFloat(), r * 2.1f, gpsHalo)
                canvas.drawCircle(screenPoint.x.toFloat(), screenPoint.y.toFloat(), r, gpsFill)
                canvas.drawCircle(screenPoint.x.toFloat(), screenPoint.y.toFloat(), r, borderPaint)
            }
        }
    }
}
