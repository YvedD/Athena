package be.npmiddenkust.athena.map

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.RectF
import be.npmiddenkust.athena.GeoCoordinate
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import kotlin.math.hypot

/**
 * Tekent toegewezen/getelde UTM-hokken, afgewerkte kwadranten (met `R1 ✓`/`R2 ✓`/`R3 ✓` badge)
 * en protocol-afstandsringen op een Android OSMDroid [MapView].
 */
internal class OsmPolygonsAndCirclesOverlay : Overlay() {
    private var scene: AthenaMapScene = AthenaMapScene()
    private var cachedDensity: Float = -1f
    private var dashedRingEffect: DashPathEffect? = null

    private val p0 = Point()
    private val p1 = Point()
    private val reusableGeo = GeoPoint(0.0, 0.0)
    private val path = Path()
    private val badgeRect = RectF()

    private val polyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val polyStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val badgeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val centerLabelHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val centerLabelText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val ringFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ringCenterFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringCenterStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }
    private val ringLabelHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val ringLabelText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    fun updateScene(newScene: AthenaMapScene) {
        scene = newScene
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || !isEnabled) return
        val density = mapView.context.resources.displayMetrics.density
        if (density != cachedDensity) {
            cachedDensity = density
            badgeStroke.strokeWidth = 1.1f * density
            badgeText.textSize = 11f * density
            centerLabelText.textSize = 12f * density
            centerLabelHalo.textSize = 12f * density
            centerLabelHalo.strokeWidth = 3.5f * density
            ringStroke.strokeWidth = 2f * density
            dashedRingEffect = DashPathEffect(floatArrayOf(10f * density, 7f * density), 0f)
            ringCenterStroke.strokeWidth = 2f * density
            ringLabelText.textSize = 11.5f * density
            ringLabelHalo.textSize = 11.5f * density
            ringLabelHalo.strokeWidth = 3.5f * density
        }

        drawPolygons(canvas, mapView, density)
        drawCircles(canvas, mapView, density)
    }

    private fun drawPolygons(canvas: Canvas, mapView: MapView, density: Float) {
        val polygons = scene.polygons
        if (polygons.isEmpty()) return
        val projection = mapView.projection
        val isRed = scene.layer.isRedLight
        val minBadgeWidthPx = 64f * density
        val minCenterLabelWidthPx = 44f * density
        val textYOffset = (badgeText.descent() + badgeText.ascent()) / 2f
        val centerTextYOffset = (centerLabelText.descent() + centerLabelText.ascent()) / 2f
        badgeBg.color = if (isRed) 0xCC1A0505.toInt() else 0xBF0E141D.toInt()
        centerLabelHalo.color = if (isRed) 0xE60A0000.toInt() else 0xE6080E14.toInt()
        centerLabelText.color = if (isRed) 0xFFF5C6B8.toInt() else Color.WHITE

        for (poly in polygons) {
            if (poly.corners.size < 3) continue
            path.reset()
            var minX = Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var sumX = 0f
            var sumY = 0f
            var firstX = 0f
            var firstY = 0f
            var secondX = 0f
            var secondY = 0f
            for (i in poly.corners.indices) {
                toPixels(projection, poly.corners[i], p0)
                val x = p0.x.toFloat()
                val y = p0.y.toFloat()
                sumX += x
                sumY += y
                if (i == 0) {
                    path.moveTo(x, y)
                    firstX = x
                    firstY = y
                } else {
                    path.lineTo(x, y)
                    if (i == 1) {
                        secondX = x
                        secondY = y
                    }
                }
                if (x < minX) minX = x
                if (y < minY) minY = y
            }
            path.close()

            val defaultColors = defaultPolygonColors(poly, isRed)
            val fillColor = poly.fillColorArgb?.toInt() ?: defaultColors.first
            val strokeColor = poly.strokeColorArgb?.toInt() ?: defaultColors.second

            if (Color.alpha(fillColor) > 0) {
                polyFill.color = fillColor
                canvas.drawPath(path, polyFill)
            }
            if (Color.alpha(strokeColor) > 0) {
                polyStroke.color = strokeColor
                polyStroke.strokeWidth = poly.strokeWidthDp * density
                canvas.drawPath(path, polyStroke)
            }

            val badgeLabel = when {
                poly.label.isNotBlank() -> poly.label
                poly.kind == MapPolygonKind.COMPLETED_QUADRANT -> "R${poly.roundNumber} ✓"
                else -> ""
            }
            if (badgeLabel.isNotBlank()) {
                val widthPx = hypot((secondX - firstX).toDouble(), (secondY - firstY).toDouble()).toFloat()
                if (poly.centerLabel) {
                    if (widthPx >= minCenterLabelWidthPx) {
                        val cx = sumX / poly.corners.size
                        val cy = (sumY / poly.corners.size) - centerTextYOffset
                        canvas.drawText(badgeLabel, cx, cy, centerLabelHalo)
                        canvas.drawText(badgeLabel, cx, cy, centerLabelText)
                    }
                } else if (widthPx >= minBadgeWidthPx) {
                    val padH = 6f * density
                    val padV = 3f * density
                    val inset = 6f * density
                    val radius = 7f * density
                    val tw = badgeText.measureText(badgeLabel)
                    val th = badgeText.descent() - badgeText.ascent()
                    badgeRect.set(
                        minX + inset,
                        minY + inset,
                        minX + inset + tw + padH * 2f,
                        minY + inset + th + padV * 2f
                    )
                    badgeStroke.color = strokeColor
                    badgeText.color = strokeColor
                    canvas.drawRoundRect(badgeRect, radius, radius, badgeBg)
                    canvas.drawRoundRect(badgeRect, radius, radius, badgeStroke)
                    canvas.drawText(badgeLabel, badgeRect.centerX(), badgeRect.centerY() - textYOffset, badgeText)
                }
            }
        }
    }

    private fun defaultPolygonColors(poly: MapPolygonModel, isRed: Boolean): Pair<Int, Int> =
        when (poly.kind) {
            MapPolygonKind.ASSIGNED_UTM_BLOCK ->
                0x00000000 to if (isRed) 0xD9C85A17.toInt() else 0xFFFFA94D.toInt()
            MapPolygonKind.COUNTED_UTM_BLOCK ->
                if (isRed) 0x36B84A24 to 0xB3D95A2B.toInt() else 0x3322C55E to 0xB380D97A.toInt()
            MapPolygonKind.COMPLETED_QUADRANT ->
                if (isRed) {
                    0x36B84A24 to 0xB3D95A2B.toInt()
                } else {
                    when (poly.roundNumber) {
                        2 -> 0x3338BDF8 to 0xB338BDF8.toInt()
                        3 -> 0x33FFA94D to 0xB3FFA94D.toInt()
                        else -> 0x3322C55E to 0xB380D97A.toInt()
                    }
                }
            MapPolygonKind.CUSTOM -> 0x2238BDF8 to 0xCC38BDF8.toInt()
        }

    private fun drawCircles(canvas: Canvas, mapView: MapView, density: Float) {
        val circles = scene.circles
        if (circles.isEmpty()) return
        val projection = mapView.projection
        val isRed = scene.layer.isRedLight
        ringCenterFill.color = if (isRed) 0xFFD94B2B.toInt() else 0xFF38BDF8.toInt()
        ringLabelHalo.color = if (isRed) 0xD90A0000.toInt() else 0xD9080E14.toInt()
        ringLabelText.color = if (isRed) 0xFFF5C6B8.toInt() else Color.WHITE

        for (circle in circles) {
            if (circle.radiusMeters <= 0.0) continue
            val centerGeo = GeoPoint(circle.center.latitude, circle.center.longitude)
            val eastGeo = centerGeo.destinationPoint(circle.radiusMeters, 90.0)
            projection.toPixels(centerGeo, p0)
            projection.toPixels(eastGeo, p1)
            val radiusPx = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble()).toFloat()
            if (radiusPx < 4f) continue

            val cx = p0.x.toFloat()
            val cy = p0.y.toFloat()
            val defaultStroke = if (isRed) 0xB3D95A2B.toInt() else 0xCC38BDF8.toInt()
            val defaultFill = if (isRed) 0x16B84A24 else 0x1238BDF8
            ringStroke.color = circle.strokeColorArgb?.toInt() ?: defaultStroke
            ringStroke.pathEffect = if (circle.dashed) dashedRingEffect else null
            val fillArgb = circle.fillColorArgb?.toInt() ?: defaultFill
            if (Color.alpha(fillArgb) > 0) {
                ringFill.color = fillArgb
                canvas.drawCircle(cx, cy, radiusPx, ringFill)
            }
            canvas.drawCircle(cx, cy, radiusPx, ringStroke)
            if (circle.label.isNotBlank()) {
                val labelY = cy - radiusPx - 4f * density
                canvas.drawText(circle.label, cx, labelY, ringLabelHalo)
                canvas.drawText(circle.label, cx, labelY, ringLabelText)
            }
            if (circle.showCenterDot) {
                val dotRadius = 5.5f * density
                canvas.drawCircle(cx, cy, dotRadius, ringCenterFill)
                canvas.drawCircle(cx, cy, dotRadius, ringCenterStroke)
            }
        }
    }

    private fun toPixels(projection: org.osmdroid.views.Projection, coord: GeoCoordinate, out: Point) {
        reusableGeo.setCoords(coord.latitude, coord.longitude)
        projection.toPixels(reusableGeo, out)
    }
}
