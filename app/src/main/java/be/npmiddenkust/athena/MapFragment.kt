package be.npmiddenkust.athena

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Point as ScreenPoint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import be.npmiddenkust.athena.databinding.FragmentMapBinding
import mil.nga.grid.features.Point
import mil.nga.mgrs.MGRS
import mil.nga.mgrs.utm.UTM
import org.osmdroid.config.Configuration
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.FolderOverlay
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.util.Locale
import kotlin.math.floor

class MapFragment : Fragment() {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    private var locationOverlay: MyLocationNewOverlay? = null
    private val utmGridOverlay = FolderOverlay()
    private val subGrid500mOverlay = FolderOverlay()
    private val quadrantLabelsOverlay = QuadrantLabelsOverlay()

    private var showSubGrid500m: Boolean = true
    private var isDayMode: Boolean = false
    private var isSatelliteMode: Boolean = false
    private var lastCenter: GeoPoint = GeoPoint(51.238, 2.976)

    // Gedetailleerde topografische kaart (bomenrijen, grachten, paden, reliëf)
    private val topoTileSource = object : OnlineTileSourceBase(
        "OpenTopoMap",
        0,
        17,
        256,
        ".png",
        arrayOf(
            "https://a.tile.opentopomap.org/",
            "https://b.tile.opentopomap.org/",
            "https://c.tile.opentopomap.org/"
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return "$baseUrl$z/$x/$y$mImageFilenameEnding"
        }
    }

    // Satellietbeelden (Esri World Imagery)
    private val satelliteTileSource = object : OnlineTileSourceBase(
        "EsriWorldImagery",
        0,
        19,
        256,
        "",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/")
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            val z = MapTileIndex.getZoom(pMapTileIndex)
            val x = MapTileIndex.getX(pMapTileIndex)
            val y = MapTileIndex.getY(pMapTileIndex)
            return "$baseUrl$z/$y/$x"
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            enableMyLocation()
        } else {
            binding.tvGpsStatus.text = "Locatietoestemming geweigerd — kaart toont Bredene"
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        Configuration.getInstance().userAgentValue = requireContext().packageName
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val map = binding.mapView
        map.setMultiTouchControls(true)

        // Start in donkere nachtmodus voor veldwerk
        applyMapTheme()

        // Startpositie: Bredene (UTM DS9876)
        map.controller.setZoom(14.0)
        map.controller.setCenter(lastCenter)

        map.overlays.add(utmGridOverlay)
        map.overlays.add(subGrid500mOverlay)
        map.overlays.add(quadrantLabelsOverlay)
        drawUtmGridAround(lastCenter)

        binding.chipGrid500m.setOnCheckedChangeListener { _, isChecked ->
            showSubGrid500m = isChecked
            subGrid500mOverlay.isEnabled = isChecked
            quadrantLabelsOverlay.isEnabled = isChecked
            if (isChecked) {
                drawUtmGridAround(lastCenter)
            } else {
                binding.mapView.invalidate()
            }
        }

        binding.chipDayMode.setOnCheckedChangeListener { _, isChecked ->
            isDayMode = isChecked
            binding.chipSatellite.visibility = if (isChecked) View.VISIBLE else View.GONE
            applyMapTheme()
            drawUtmGridAround(lastCenter)
        }

        binding.chipSatellite.setOnCheckedChangeListener { _, isChecked ->
            isSatelliteMode = isChecked
            applyMapTheme()
            drawUtmGridAround(lastCenter)
        }

        map.addMapListener(DelayedMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean {
                val center = map.mapCenter
                drawUtmGridAround(GeoPoint(center.latitude, center.longitude))
                return false
            }

            override fun onZoom(event: ZoomEvent?): Boolean {
                val center = map.mapCenter
                drawUtmGridAround(GeoPoint(center.latitude, center.longitude))
                return false
            }
        }, 200))

        binding.btnCenterGps.setOnClickListener {
            val myLoc = locationOverlay?.myLocation
            if (myLoc != null) {
                map.controller.animateTo(myLoc)
                drawUtmGridAround(myLoc)
            } else {
                requestLocationPermissionIfNeeded()
            }
        }

        requestLocationPermissionIfNeeded()
    }

    private fun useLightMapColors(): Boolean = isDayMode && !isSatelliteMode

    private fun applyMapTheme() {
        val map = binding.mapView
        when {
            !isDayMode -> {
                map.setTileSource(TileSourceFactory.MAPNIK)
                map.overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
            }
            isSatelliteMode -> {
                map.setTileSource(satelliteTileSource)
                map.overlayManager.tilesOverlay.setColorFilter(null)
            }
            else -> {
                map.setTileSource(topoTileSource)
                map.overlayManager.tilesOverlay.setColorFilter(null)
            }
        }
        quadrantLabelsOverlay.setLightBackground(useLightMapColors())
        map.invalidate()
    }

    private fun requestLocationPermissionIfNeeded() {
        val fineGranted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted) {
            enableMyLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun enableMyLocation() {
        if (locationOverlay != null) return

        val provider = GpsMyLocationProvider(requireContext())
        val overlay = MyLocationNewOverlay(provider, binding.mapView).apply {
            enableMyLocation()
        }

        locationOverlay = overlay
        binding.mapView.overlays.add(overlay)
        binding.mapView.invalidate()
        binding.tvGpsStatus.text = "GPS actief — tik rechtsonder om te centreren"
    }

    private fun formatBelgianUtm(mgrs: MGRS): String {
        val eKm = (mgrs.easting / 1000L).toInt()
        val nKm = (mgrs.northing / 1000L).toInt()
        return String.format(Locale.US, "%c%c%02d%02d", mgrs.column, mgrs.row, eKm, nKm)
    }

    // 1 = linksboven (NW), 2 = rechtsboven (NO), 3 = linksonder (ZW), 4 = rechtsonder (ZO)
    private fun getQuadrant500m(utm: UTM): String {
        val modE = ((utm.easting % 1000.0) + 1000.0) % 1000.0
        val modN = ((utm.northing % 1000.0) + 1000.0) % 1000.0
        val isWest = modE < 500.0
        val isNorth = modN >= 500.0
        return when {
            isNorth && isWest -> "1"
            isNorth && !isWest -> "2"
            !isNorth && isWest -> "3"
            else -> "4"
        }
    }

    private fun drawUtmGridAround(center: GeoPoint) {
        lastCenter = center
        val centerUtm = try {
            UTM.from(Point.point(center.longitude, center.latitude))
        } catch (_: Exception) {
            return
        }

        val centerMgrs = centerUtm.toMGRS()
        val utmCode = formatBelgianUtm(centerMgrs)
        val quadrant = getQuadrant500m(centerUtm)

        binding.tvUtmCode.text = "UTM: $utmCode · kwadrant $quadrant"
        binding.tvGpsStatus.text = String.format(
            Locale.getDefault(),
            "Zone %d%c · Lat %.5f · Lon %.5f",
            centerMgrs.zone,
            centerMgrs.band,
            center.latitude,
            center.longitude
        )

        utmGridOverlay.items.clear()
        subGrid500mOverlay.items.clear()
        val labels = mutableListOf<QuadrantLabel>()

        val baseEasting = floor(centerUtm.easting / 1000.0) * 1000.0
        val baseNorthing = floor(centerUtm.northing / 1000.0) * 1000.0
        val dashEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)

        val lightBg = useLightMapColors()
        val centerStroke = if (lightBg) Color.parseColor("#1B5E20") else Color.parseColor("#8FC99E")
        val otherStroke = if (lightBg) Color.parseColor("#801B5E20") else Color.parseColor("#668FC99E")
        val centerFill = if (lightBg) Color.parseColor("#201B5E20") else Color.parseColor("#268FC99E")
        val subCenterStroke = if (lightBg) Color.parseColor("#B31B5E20") else Color.parseColor("#B38FC99E")
        val subOtherStroke = if (lightBg) Color.parseColor("#591B5E20") else Color.parseColor("#4D8FC99E")

        for (dx in -2..2) {
            for (dy in -2..2) {
                val e = baseEasting + dx * 1000.0
                val n = baseNorthing + dy * 1000.0

                try {
                    val sw = UTM(centerUtm.zone, centerUtm.hemisphere, e, n).toPoint()
                    val se = UTM(centerUtm.zone, centerUtm.hemisphere, e + 1000.0, n).toPoint()
                    val ne = UTM(centerUtm.zone, centerUtm.hemisphere, e + 1000.0, n + 1000.0).toPoint()
                    val nw = UTM(centerUtm.zone, centerUtm.hemisphere, e, n + 1000.0).toPoint()

                    val cellCenterMgrs = UTM(centerUtm.zone, centerUtm.hemisphere, e + 500.0, n + 500.0).toMGRS()
                    val cellCode = formatBelgianUtm(cellCenterMgrs)

                    val isCenterCell = dx == 0 && dy == 0
                    val polygon = Polygon(binding.mapView).apply {
                        points = listOf(
                            GeoPoint(sw.latitude, sw.longitude),
                            GeoPoint(se.latitude, se.longitude),
                            GeoPoint(ne.latitude, ne.longitude),
                            GeoPoint(nw.latitude, nw.longitude)
                        )
                        outlinePaint.color = if (isCenterCell) centerStroke else otherStroke
                        outlinePaint.strokeWidth = if (isCenterCell) 4f else 2f
                        fillPaint.color = if (isCenterCell) centerFill else Color.TRANSPARENT
                        title = "UTM $cellCode"
                    }
                    utmGridOverlay.add(polygon)

                    if (showSubGrid500m) {
                        val midSouth = UTM(centerUtm.zone, centerUtm.hemisphere, e + 500.0, n).toPoint()
                        val midNorth = UTM(centerUtm.zone, centerUtm.hemisphere, e + 500.0, n + 1000.0).toPoint()
                        val midWest = UTM(centerUtm.zone, centerUtm.hemisphere, e, n + 500.0).toPoint()
                        val midEast = UTM(centerUtm.zone, centerUtm.hemisphere, e + 1000.0, n + 500.0).toPoint()

                        val subColor = if (isCenterCell) subCenterStroke else subOtherStroke

                        val verticalLine = Polyline(binding.mapView).apply {
                            setPoints(
                                listOf(
                                    GeoPoint(midSouth.latitude, midSouth.longitude),
                                    GeoPoint(midNorth.latitude, midNorth.longitude)
                                )
                            )
                            outlinePaint.color = subColor
                            outlinePaint.strokeWidth = 2f
                            outlinePaint.pathEffect = dashEffect
                        }

                        val horizontalLine = Polyline(binding.mapView).apply {
                            setPoints(
                                listOf(
                                    GeoPoint(midWest.latitude, midWest.longitude),
                                    GeoPoint(midEast.latitude, midEast.longitude)
                                )
                            )
                            outlinePaint.color = subColor
                            outlinePaint.strokeWidth = 2f
                            outlinePaint.pathEffect = dashEffect
                        }

                        subGrid500mOverlay.add(verticalLine)
                        subGrid500mOverlay.add(horizontalLine)

                        // Labels 1 (NW), 2 (NO), 3 (ZW), 4 (ZO) in het midden van elk 500x500 m vak
                        val q1 = UTM(centerUtm.zone, centerUtm.hemisphere, e + 250.0, n + 750.0).toPoint()
                        val q2 = UTM(centerUtm.zone, centerUtm.hemisphere, e + 750.0, n + 750.0).toPoint()
                        val q3 = UTM(centerUtm.zone, centerUtm.hemisphere, e + 250.0, n + 250.0).toPoint()
                        val q4 = UTM(centerUtm.zone, centerUtm.hemisphere, e + 750.0, n + 250.0).toPoint()

                        labels.add(QuadrantLabel("1", GeoPoint(q1.latitude, q1.longitude), isCenterCell))
                        labels.add(QuadrantLabel("2", GeoPoint(q2.latitude, q2.longitude), isCenterCell))
                        labels.add(QuadrantLabel("3", GeoPoint(q3.latitude, q3.longitude), isCenterCell))
                        labels.add(QuadrantLabel("4", GeoPoint(q4.latitude, q4.longitude), isCenterCell))
                    }
                } catch (_: Exception) {
                    // Sla randgevallen over
                }
            }
        }

        quadrantLabelsOverlay.setLabels(labels)
        subGrid500mOverlay.isEnabled = showSubGrid500m
        quadrantLabelsOverlay.isEnabled = showSubGrid500m
        binding.mapView.invalidate()
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        binding.mapView.onPause()
    }

    override fun onDestroyView() {
        locationOverlay?.disableMyLocation()
        _binding = null
        super.onDestroyView()
    }

    private data class QuadrantLabel(
        val text: String,
        val position: GeoPoint,
        val isCenterCell: Boolean
    )

    private class QuadrantLabelsOverlay : Overlay() {
        private var labels: List<QuadrantLabel> = emptyList()
        private val screenPoint = ScreenPoint()
        private var lightBackground: Boolean = false

        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 36f
            isFakeBoldText = true
        }

        private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 36f
            isFakeBoldText = true
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }

        fun setLabels(newLabels: List<QuadrantLabel>) {
            labels = newLabels
        }

        fun setLightBackground(isLight: Boolean) {
            lightBackground = isLight
        }

        override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
            if (shadow || !isEnabled || mapView.zoomLevelDouble < 13.0) return

            val projection = mapView.projection
            for (label in labels) {
                projection.toPixels(label.position, screenPoint)

                if (lightBackground) {
                    textPaint.color = if (label.isCenterCell) Color.parseColor("#1B5E20") else Color.parseColor("#991B5E20")
                    haloPaint.color = Color.parseColor("#CCFFFFFF")
                } else {
                    textPaint.color = if (label.isCenterCell) Color.parseColor("#8FC99E") else Color.parseColor("#998FC99E")
                    haloPaint.color = Color.parseColor("#CC0D1110")
                }

                val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(label.text, screenPoint.x.toFloat(), screenPoint.y - yOffset, haloPaint)
                canvas.drawText(label.text, screenPoint.x.toFloat(), screenPoint.y - yOffset, textPaint)
            }
        }
    }
}