package be.npmiddenkust.athena

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point as ScreenPoint
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import be.npmiddenkust.athena.databinding.ActivityHomeLocationPickerMapBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Overlay

/**
 * Volledig scherm kaartkiezer om de vertrekplaats Thuis visueel op de kaart
 * aan te wijzen (of direct naar de huidige GPS-locatie te springen) en te bewaren.
 */
class HomeLocationPickerMapActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_INITIAL_LATITUDE = "be.npmiddenkust.athena.HOME_PICK_INIT_LAT"
        const val EXTRA_INITIAL_LONGITUDE = "be.npmiddenkust.athena.HOME_PICK_INIT_LON"
        const val EXTRA_LATITUDE = "be.npmiddenkust.athena.HOME_PICK_LAT"
        const val EXTRA_LONGITUDE = "be.npmiddenkust.athena.HOME_PICK_LON"
        const val EXTRA_ADDRESS_LABEL = "be.npmiddenkust.athena.HOME_PICK_LABEL"
        private const val STATE_SELECTED_LAT = "selected_lat"
        private const val STATE_SELECTED_LON = "selected_lon"
        private const val STATE_FROM_GPS = "selected_from_gps"
        private const val DEFAULT_BELGIUM_LAT = 51.215
        private const val DEFAULT_BELGIUM_LON = 2.927
    }

    private enum class MapLayer {
        TOPO,
        OSM,
        SATELLITE
    }

    private lateinit var binding: ActivityHomeLocationPickerMapBinding
    private var selectedPoint: GeoPoint? = null
    private var selectedFromGps: Boolean = false
    private var gpsPoint: GeoPoint? = null

    private var activeLayer: MapLayer = MapLayer.OSM
    private var isRedLightEnabled: Boolean = false
    private var isSyncingChips: Boolean = false

    private val pinOverlay = HomePinOverlay()

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (granted) {
                pickCurrentGpsLocation(showFeedback = true)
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

        binding = ActivityHomeLocationPickerMapBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.homePickerOverlayContainer) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val restoredLat = savedInstanceState?.getDouble(STATE_SELECTED_LAT, Double.NaN)
            ?: intent.getDoubleExtra(EXTRA_INITIAL_LATITUDE, Double.NaN)
        val restoredLon = savedInstanceState?.getDouble(STATE_SELECTED_LON, Double.NaN)
            ?: intent.getDoubleExtra(EXTRA_INITIAL_LONGITUDE, Double.NaN)
        selectedFromGps = savedInstanceState?.getBoolean(STATE_FROM_GPS, false) ?: false

        if (restoredLat.isFinite() && restoredLon.isFinite()) {
            selectedPoint = GeoPoint(restoredLat, restoredLon)
        }

        val resolvedTheme = NightVisionHelper.resolveActiveMode(this)
        isRedLightEnabled = resolvedTheme == NightVisionHelper.MapThemeMode.RED_LIGHT
        activeLayer = MapLayer.OSM

        setupMapView()
        setupListeners()
        syncLayerChips()
        applyMapTheme()
        positionMapInitially()
        renderSelectedPointUi()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        selectedPoint?.let { pt ->
            outState.putDouble(STATE_SELECTED_LAT, pt.latitude)
            outState.putDouble(STATE_SELECTED_LON, pt.longitude)
        }
        outState.putBoolean(STATE_FROM_GPS, selectedFromGps)
    }

    override fun onResume() {
        super.onResume()
        binding.homePickerMapView.onResume()
        NightVisionHelper.applyWindowNightDimming(window, isRedLightEnabled)
    }

    override fun onPause() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        binding.homePickerMapView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        NightVisionHelper.applyWindowNightDimming(window, false)
        super.onDestroy()
    }

    private fun setupMapView() {
        val map = binding.homePickerMapView
        map.setMultiTouchControls(true)
        map.minZoomLevel = 7.5
        map.maxZoomLevel = 19.0
        map.isTilesScaledToDpi = true

        val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                if (p != null) {
                    selectedPoint = GeoPoint(p.latitude, p.longitude)
                    selectedFromGps = false
                    pinOverlay.setPoints(selectedPoint, gpsPoint)
                    renderSelectedPointUi()
                    map.invalidate()
                }
                return true
            }

            override fun longPressHelper(p: GeoPoint?): Boolean = false
        })

        map.overlays.add(eventsOverlay)
        map.overlays.add(pinOverlay)
    }

    private fun setupListeners() {
        binding.btnHomePickerBack.setOnClickListener { finish() }

        binding.btnHomePickerUseGps.setOnClickListener {
            if (DeviceLocationHelper.hasLocationPermission(this)) {
                pickCurrentGpsLocation(showFeedback = true)
            } else {
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        }

        binding.btnHomePickerSave.setOnClickListener {
            val pt = selectedPoint
            if (pt == null) {
                Toast.makeText(
                    this,
                    getString(R.string.home_picker_select_point_first),
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            val hok = UtmUtil.cellFor(pt.latitude, pt.longitude)?.hok?.takeIf { it.isNotBlank() }
            val label = when {
                selectedFromGps && hok != null ->
                    getString(R.string.settings_home_label_current_location_utm, hok)
                selectedFromGps ->
                    getString(R.string.settings_home_label_current_location)
                hok != null ->
                    getString(R.string.settings_home_label_map_pick_utm, hok)
                else ->
                    getString(R.string.settings_home_label_map_pick)
            }
            val resultIntent = Intent().apply {
                putExtra(EXTRA_LATITUDE, pt.latitude)
                putExtra(EXTRA_LONGITUDE, pt.longitude)
                putExtra(EXTRA_ADDRESS_LABEL, label)
            }
            setResult(RESULT_OK, resultIntent)
            finish()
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
                if (isRedLightEnabled) isRedLightEnabled = false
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
                activeLayer = MapLayer.OSM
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
        val map = binding.homePickerMapView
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
        pinOverlay.updateStyle(this, isRedLight = isRedLightEnabled)
        map.invalidate()
    }

    private fun positionMapInitially() {
        val map = binding.homePickerMapView
        val lastKnown = DeviceLocationHelper.getBestLastKnownLocation(this)
        if (lastKnown != null) {
            gpsPoint = GeoPoint(lastKnown.latitude, lastKnown.longitude)
        }

        if (selectedPoint == null && gpsPoint != null) {
            selectedPoint = GeoPoint(gpsPoint!!.latitude, gpsPoint!!.longitude)
            selectedFromGps = true
        }

        pinOverlay.setPoints(selectedPoint, gpsPoint)

        val focusPoint = selectedPoint ?: gpsPoint
        if (focusPoint != null) {
            map.controller.setZoom(15.5)
            map.controller.setCenter(focusPoint)
        } else {
            map.controller.setZoom(11.5)
            map.controller.setCenter(GeoPoint(DEFAULT_BELGIUM_LAT, DEFAULT_BELGIUM_LON))
            if (DeviceLocationHelper.hasLocationPermission(this)) {
                pickCurrentGpsLocation(showFeedback = false)
            }
        }
    }

    private fun pickCurrentGpsLocation(showFeedback: Boolean) {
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
                val pt = GeoPoint(location.latitude, location.longitude)
                gpsPoint = pt
                selectedPoint = pt
                selectedFromGps = true
                pinOverlay.setPoints(selectedPoint, gpsPoint)
                renderSelectedPointUi()
                val map = binding.homePickerMapView
                map.controller.animateTo(pt, 16.0, 450L)
                map.invalidate()
                if (showFeedback) {
                    Toast.makeText(
                        this@HomeLocationPickerMapActivity,
                        getString(R.string.home_picker_gps_centered_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } else if (showFeedback) {
                Toast.makeText(
                    this@HomeLocationPickerMapActivity,
                    getString(R.string.utm_picker_no_gps_toast),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun renderSelectedPointUi() {
        val pt = selectedPoint
        if (pt == null) {
            binding.tvHomePickerCoords.setText(R.string.home_picker_tap_to_select)
            binding.btnHomePickerSave.isEnabled = false
        } else {
            val hok = UtmUtil.cellFor(pt.latitude, pt.longitude)?.hok?.takeIf { it.isNotBlank() }
            binding.tvHomePickerCoords.text = if (hok != null) {
                getString(
                    R.string.home_picker_selected_coords_format,
                    pt.latitude,
                    pt.longitude,
                    hok
                )
            } else {
                getString(
                    R.string.home_picker_selected_coords_no_utm_format,
                    pt.latitude,
                    pt.longitude
                )
            }
            binding.btnHomePickerSave.isEnabled = true
        }
    }

    /**
     * Duidelijke huis-pin op de kaart voor de gekozen vertrekplaats Thuis (+ subtiele GPS-stip).
     */
    private class HomePinOverlay : Overlay() {
        private var selected: GeoPoint? = null
        private var gps: GeoPoint? = null
        private val screenPoint = ScreenPoint()
        private var density: Float = 2f

        private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val pinFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val pinStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
        }
        private val housePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        private val gpsFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val housePath = Path()

        fun setPoints(selectedPoint: GeoPoint?, gpsPoint: GeoPoint?) {
            selected = selectedPoint
            gps = gpsPoint
        }

        fun updateStyle(context: Context, isRedLight: Boolean) {
            density = context.resources.displayMetrics.density
            pinStrokePaint.strokeWidth = 2.5f * density
            if (isRedLight) {
                haloPaint.color = Color.argb(65, 217, 75, 43)
                pinFillPaint.color = ContextCompat.getColor(context, R.color.night_vision_red_accent)
                pinStrokePaint.color = ContextCompat.getColor(context, R.color.map_navigation_outline_red_light)
                housePaint.color = ContextCompat.getColor(context, R.color.night_vision_red_chip_checked_text)
                gpsFillPaint.color = ContextCompat.getColor(context, R.color.map_navigation_current_red_light)
            } else {
                haloPaint.color = Color.argb(75, 128, 217, 122)
                pinFillPaint.color = Color.rgb(16, 130, 62)
                pinStrokePaint.color = Color.WHITE
                housePaint.color = Color.WHITE
                gpsFillPaint.color = ContextCompat.getColor(context, R.color.vt5_glass_cyan_bright)
            }
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow) return
            val proj = mapView.projection

            gps?.let { pt ->
                proj.toPixels(pt, screenPoint)
                val r = 5.5f * density
                canvas.drawCircle(screenPoint.x.toFloat(), screenPoint.y.toFloat(), r, gpsFillPaint)
                canvas.drawCircle(screenPoint.x.toFloat(), screenPoint.y.toFloat(), r, pinStrokePaint)
            }

            selected?.let { pt ->
                proj.toPixels(pt, screenPoint)
                val cx = screenPoint.x.toFloat()
                val cy = screenPoint.y.toFloat()
                val radius = 15f * density

                canvas.drawCircle(cx, cy, radius * 1.65f, haloPaint)
                canvas.drawCircle(cx, cy, radius, pinFillPaint)
                canvas.drawCircle(cx, cy, radius, pinStrokePaint)

                // Eenvoudig huis-icoon in de pin
                val s = 6.5f * density
                housePath.reset()
                housePath.moveTo(cx, cy - s)
                housePath.lineTo(cx + s, cy - 0.1f * s)
                housePath.lineTo(cx + 0.72f * s, cy - 0.1f * s)
                housePath.lineTo(cx + 0.72f * s, cy + 0.85f * s)
                housePath.lineTo(cx - 0.72f * s, cy + 0.85f * s)
                housePath.lineTo(cx - 0.72f * s, cy - 0.1f * s)
                housePath.lineTo(cx - s, cy - 0.1f * s)
                housePath.close()
                canvas.drawPath(housePath, housePaint)
            }
        }
    }
}
