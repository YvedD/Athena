package be.npmiddenkust.athena.map

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import be.npmiddenkust.athena.GeoCoordinate
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import kotlin.math.abs

/**
 * Tekent het 1 × 1 km UTM-grid, 500 m kwadrantlijnen, toegewezen UTM-hokken,
 * hokkencodes en kwadrantlabels (`1..4`) op een Android OSMDroid [MapView].
 */
internal class OsmUtmGridOverlay : Overlay() {
    private var scene: AthenaMapScene = AthenaMapScene()
    private var cachedDensity: Float = -1f
    private var appliedLayer: AthenaMapLayer? = null
    private var appliedSubGridStyle: MapSubGridLineStyle? = null

    private val p0 = Point()
    private val p1 = Point()
    private val p2 = Point()
    private val p3 = Point()
    private val reusableGeo = GeoPoint(0.0, 0.0)
    private val otherCellsPath = Path()
    private val centerCellPath = Path()
    private val otherSubPath = Path()
    private val centerSubPath = Path()
    private val assignedPath = Path()

    private val centerCellStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f }
    private val otherCellStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f }
    private val centerCellFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val subCenterStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f }
    private val subOtherStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f }
    private val assignedStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5f }
    private val gridText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val gridHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        style = Paint.Style.STROKE
    }
    private val quadText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val quadHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        style = Paint.Style.STROKE
    }

    private var gridCenterColor = 0
    private var gridOtherColor = 0
    private var quadCenterColor = 0
    private var quadOtherColor = 0

    fun updateScene(newScene: AthenaMapScene) {
        scene = newScene
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || !isEnabled) return
        val grid = scene.utmGrid ?: return
        val metrics = mapView.context.resources.displayMetrics
        syncThemeAndMetrics(metrics.density, metrics.scaledDensity)
        drawUtmGrid(canvas, mapView, grid)
        drawGridLabels(canvas, mapView, grid, metrics.scaledDensity)
    }

    private fun syncThemeAndMetrics(density: Float, scaledDensity: Float) {
        if (density != cachedDensity) {
            cachedDensity = density
            quadText.textSize = 13f * scaledDensity
            quadHalo.textSize = 13f * scaledDensity
            quadHalo.strokeWidth = 2.5f * density
        }

        if (appliedSubGridStyle != scene.subGridLineStyle) {
            appliedSubGridStyle = scene.subGridLineStyle
            val effect = OsmNightVisionApplier.resolveSubGridDashEffect(scene.subGridLineStyle)
            subCenterStroke.pathEffect = effect
            subOtherStroke.pathEffect = effect
        }

        if (appliedLayer == scene.layer) return
        appliedLayer = scene.layer
        when {
            scene.layer.isRedLight -> {
                centerCellStroke.color = 0xD9B83227.toInt()
                otherCellStroke.color = 0x7A7F1D1D
                centerCellFill.color = 0x226E1414
                subCenterStroke.color = 0xB3A83E1E.toInt()
                subOtherStroke.color = 0x6E7A2A16
                assignedStroke.color = 0xD9C85A17.toInt()
                gridCenterColor = 0xE6D95A2B.toInt()
                gridOtherColor = 0xB3A83B22.toInt()
                gridHalo.color = 0xE60A0000.toInt()
                quadCenterColor = 0xE6C44524.toInt()
                quadOtherColor = 0x998C2B1C.toInt()
                quadHalo.color = 0xCC0A0000.toInt()
            }
            scene.layer.isLightBackground -> {
                centerCellStroke.color = 0xFF1B5E20.toInt()
                otherCellStroke.color = 0x801B5E20.toInt()
                centerCellFill.color = 0x201B5E20
                subCenterStroke.color = 0xFFA04567.toInt()
                subOtherStroke.color = 0xFFA04567.toInt()
                assignedStroke.color = 0xFFFFA94D.toInt()
                gridCenterColor = 0xFF1B5E20.toInt()
                gridOtherColor = 0x991B5E20.toInt()
                gridHalo.color = 0xE6FFFFFF.toInt()
                quadCenterColor = 0xFF1B5E20.toInt()
                quadOtherColor = 0x991B5E20.toInt()
                quadHalo.color = 0xCCFFFFFF.toInt()
            }
            else -> {
                centerCellStroke.color = 0xFF8FC99E.toInt()
                otherCellStroke.color = 0x668FC99E
                centerCellFill.color = 0x268FC99E
                subCenterStroke.color = 0xFFA04567.toInt()
                subOtherStroke.color = 0xFFA04567.toInt()
                assignedStroke.color = 0xFFFFA94D.toInt()
                gridCenterColor = 0xFFD7F2DC.toInt()
                gridOtherColor = 0xFFD7F2DC.toInt()
                gridHalo.color = 0xE60D1110.toInt()
                quadCenterColor = 0xFF8FC99E.toInt()
                quadOtherColor = 0x998FC99E.toInt()
                quadHalo.color = 0xCC0D1110.toInt()
            }
        }
    }

    private fun drawUtmGrid(canvas: Canvas, mapView: MapView, data: UtmGridRenderData) {
        val projection = mapView.projection
        otherCellsPath.reset()
        centerCellPath.reset()
        var hasOther = false
        var hasCenter = false

        for (cell in data.cells) {
            toPixels(projection, cell.southWest, p0)
            toPixels(projection, cell.southEast, p1)
            toPixels(projection, cell.northEast, p2)
            toPixels(projection, cell.northWest, p3)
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
        if (hasOther) canvas.drawPath(otherCellsPath, otherCellStroke)
        if (hasCenter) {
            canvas.drawPath(centerCellPath, centerCellFill)
            canvas.drawPath(centerCellPath, centerCellStroke)
        }

        if (scene.showSubGrid500m && mapView.zoomLevelDouble >= UtmGridCalculator.SUB_GRID_MIN_ZOOM) {
            otherSubPath.reset()
            centerSubPath.reset()
            var hasOtherSub = false
            var hasCenterSub = false
            for (seg in data.subGridSegments) {
                toPixels(projection, seg.start, p0)
                toPixels(projection, seg.end, p1)
                val target = if (seg.isCenterCell) {
                    hasCenterSub = true
                    centerSubPath
                } else {
                    hasOtherSub = true
                    otherSubPath
                }
                target.moveTo(p0.x.toFloat(), p0.y.toFloat())
                target.lineTo(p1.x.toFloat(), p1.y.toFloat())
            }
            if (hasOtherSub) canvas.drawPath(otherSubPath, subOtherStroke)
            if (hasCenterSub) canvas.drawPath(centerSubPath, subCenterStroke)
        }

        if (data.assignedBlockQuads.isNotEmpty()) {
            assignedPath.reset()
            for (quad in data.assignedBlockQuads) {
                toPixels(projection, quad.southWest, p0)
                toPixels(projection, quad.southEast, p1)
                toPixels(projection, quad.northEast, p2)
                toPixels(projection, quad.northWest, p3)
                assignedPath.moveTo(p0.x.toFloat(), p0.y.toFloat())
                assignedPath.lineTo(p1.x.toFloat(), p1.y.toFloat())
                assignedPath.lineTo(p2.x.toFloat(), p2.y.toFloat())
                assignedPath.lineTo(p3.x.toFloat(), p3.y.toFloat())
                assignedPath.close()
            }
            canvas.drawPath(assignedPath, assignedStroke)
        }
    }

    private fun drawGridLabels(
        canvas: Canvas,
        mapView: MapView,
        data: UtmGridRenderData,
        scaledDensity: Float
    ) {
        val projection = mapView.projection
        val baseSize = 14f * scaledDensity

        for (label in data.cellLabels) {
            toPixels(projection, label.position, p0)
            toPixels(projection, label.southWest, p1)
            toPixels(projection, label.southEast, p2)
            val cellWidth = abs(p2.x - p1.x).toFloat()
            gridText.textSize = baseSize
            val measured = gridText.measureText(label.code)
            if (measured <= 0f) continue
            val scale = minOf(1f, cellWidth * 0.78f / measured)
            if (baseSize * scale < 12f) continue
            gridText.textSize = baseSize * scale
            gridHalo.textSize = gridText.textSize
            gridHalo.strokeWidth = maxOf(1.5f, gridText.textSize * 0.16f)
            gridText.color = if (label.isCenterCell) gridCenterColor else gridOtherColor
            val yOffset = (gridText.descent() + gridText.ascent()) / 2f
            canvas.drawText(label.code, p0.x.toFloat(), p0.y - yOffset, gridHalo)
            canvas.drawText(label.code, p0.x.toFloat(), p0.y - yOffset, gridText)
        }

        if (!scene.showQuadrantLabels || mapView.zoomLevelDouble < UtmGridCalculator.SUB_GRID_MIN_ZOOM) return
        val yOffset = (quadText.descent() + quadText.ascent()) / 2f
        for (q in data.quadrantLabels) {
            toPixels(projection, q.position, p0)
            quadText.color = if (q.isCenterCell) quadCenterColor else quadOtherColor
            canvas.drawText(q.number, p0.x.toFloat(), p0.y - yOffset, quadHalo)
            canvas.drawText(q.number, p0.x.toFloat(), p0.y - yOffset, quadText)
        }
    }

    private fun toPixels(projection: org.osmdroid.views.Projection, coord: GeoCoordinate, out: Point) {
        reusableGeo.setCoords(coord.latitude, coord.longitude)
        projection.toPixels(reusableGeo, out)
    }
}
