package be.npmiddenkust.athena.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import be.npmiddenkust.athena.GeoCoordinate
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import kotlin.math.hypot

/**
 * Tekent alle kaartmarkers (waarnemingen met code/aantal-badge, groene `✓`-standplaatsen,
 * onbezochte standplaatsen, thuis-marker en de verrekijker+pijl-marker met kompasrichting)
 * en verzorgt ruime hit-testing (≥ 48dp tikdoel).
 */
internal class OsmMarkersAndArrowsOverlay : Overlay() {
    private var scene: AthenaMapScene = AthenaMapScene()
    private var observerIconBitmap: Bitmap? = null
    private var cachedDensity: Float = -1f

    private val p0 = Point()
    private val reusableGeo = GeoPoint(0.0, 0.0)
    private val arrowPath = Path()
    private val checkPath = Path()
    private val iconRect = RectF()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val checkStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val countTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val homeLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        isFakeBoldText = true
        setShadowLayer(3f, 1f, 1f, Color.BLACK)
    }
    private val headingIconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val headingArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        strokeCap = Paint.Cap.ROUND
    }

    fun updateScene(newScene: AthenaMapScene, observerBitmap: Bitmap?) {
        scene = newScene
        observerIconBitmap = observerBitmap
    }

    fun hitTestMarker(screenX: Float, screenY: Float, mapView: MapView): MapMarkerModel? {
        val density = mapView.context.resources.displayMetrics.density
        val maxDistancePx = 24f * density
        val projection = mapView.projection
        var bestMarker: MapMarkerModel? = null
        var bestDist = maxDistancePx
        val markers = scene.markers
        for (i in markers.lastIndex downTo 0) {
            val marker = markers[i]
            if (!marker.clickable) continue
            toPixels(projection, marker.position, p0)
            val dist = hypot((p0.x - screenX).toDouble(), (p0.y - screenY).toDouble()).toFloat()
            if (dist <= bestDist) {
                bestDist = dist
                bestMarker = marker
            }
        }
        return bestMarker
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || !isEnabled) return
        val markers = scene.markers
        if (markers.isEmpty()) return
        val density = mapView.context.resources.displayMetrics.density
        if (density != cachedDensity) {
            cachedDensity = density
            checkStrokePaint.strokeWidth = 2f * density
            badgeBorderPaint.strokeWidth = 1.3f * density
            badgeTextPaint.textSize = 11f * density
            countTextPaint.textSize = 11f * density
            homeLabelPaint.textSize = 13f * density
            headingArrowPaint.strokeWidth = 3f * density
        }

        val projection = mapView.projection
        val isRed = scene.layer.isRedLight
        val isLight = scene.layer.isLightBackground

        for (marker in markers) {
            toPixels(projection, marker.position, p0)
            val cx = p0.x.toFloat()
            val cy = p0.y.toFloat()
            when (marker.kind) {
                MapMarkerKind.UNVISITED_STATION -> drawDotMarker(
                    canvas, cx, cy,
                    radius = (if (marker.isSelected) 6f else 4.5f) * density,
                    fill = marker.colorArgb?.toInt() ?: if (isRed) 0xE6B81D18.toInt() else 0xFF0078D2.toInt(),
                    outline = if (isRed) 0xFFF5C6B8.toInt() else Color.WHITE,
                    strokeWidth = 1.5f * density
                )
                MapMarkerKind.VISITED_STATION -> drawVisitedStation(canvas, cx, cy, marker, density, isRed)
                MapMarkerKind.HOME -> drawHomeMarker(canvas, cx, cy, marker, density, isRed)
                MapMarkerKind.OBSERVATION -> drawObservationMarker(canvas, cx, cy, marker, density, isRed)
                MapMarkerKind.OBSERVER_HEADING -> drawObserverHeading(
                    canvas, mapView, cx, cy, marker, density, isRed, isLight
                )
                MapMarkerKind.NAVIGATION_TARGET, MapMarkerKind.STANDARD -> {
                    val defaultFill = if (marker.kind == MapMarkerKind.NAVIGATION_TARGET) {
                        if (isRed) 0xE6B81D18.toInt() else 0xFF38BDF8.toInt()
                    } else {
                        if (isRed) 0xFFD94B2B.toInt() else 0xFF38BDF8.toInt()
                    }
                    drawDotMarker(
                        canvas, cx, cy,
                        radius = (if (marker.isSelected) 9f else 7f) * density,
                        fill = marker.colorArgb?.toInt() ?: defaultFill,
                        outline = if (isRed) 0xFFF5C6B8.toInt() else Color.WHITE,
                        strokeWidth = 2f * density
                    )
                    if (marker.badgeCode.isNotBlank()) {
                        drawBadge(canvas, cx, cy, marker.badgeCode, marker.isSimultaneous, density, isRed)
                    }
                }
            }
        }
    }

    private fun drawDotMarker(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        fill: Int,
        outline: Int,
        strokeWidth: Float
    ) {
        fillPaint.color = fill
        strokePaint.color = outline
        strokePaint.strokeWidth = strokeWidth
        canvas.drawCircle(cx, cy, radius, fillPaint)
        canvas.drawCircle(cx, cy, radius, strokePaint)
    }

    private fun drawVisitedStation(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        marker: MapMarkerModel,
        density: Float,
        isRed: Boolean
    ) {
        if (marker.isSelected) {
            val accent = marker.badgeBorderColorArgb?.toInt()
                ?: if (isRed) 0xFFD94B2B.toInt() else 0xFF38BDF8.toInt()
            fillPaint.color = Color.argb(64, Color.red(accent), Color.green(accent), Color.blue(accent))
            strokePaint.color = accent
            strokePaint.strokeWidth = 2.5f * density
            canvas.drawCircle(cx, cy, 19f * density, fillPaint)
            canvas.drawCircle(cx, cy, 19f * density, strokePaint)
        }
        val radius = (if (marker.isSelected) 10.5f else 8f) * density
        val fill = marker.colorArgb?.toInt()
            ?: if (isRed) 0xFFD94B2B.toInt() else 0xFF43A047.toInt()
        val outline = if (isRed) 0xFFF5C6B8.toInt() else Color.WHITE
        drawDotMarker(canvas, cx, cy, radius, fill, outline, 1.8f * density)

        checkStrokePaint.color = outline
        checkPath.reset()
        checkPath.moveTo(cx - 3.6f * density, cy + 0.2f * density)
        checkPath.lineTo(cx - 0.9f * density, cy + 3.1f * density)
        checkPath.lineTo(cx + 4.2f * density, cy - 2.9f * density)
        canvas.drawPath(checkPath, checkStrokePaint)

        if (marker.title.isNotBlank()) {
            val border = marker.badgeBorderColorArgb?.toInt()
                ?: if (isRed) 0xFFD94B2B.toInt() else 0xFF80D97A.toInt()
            drawBadgeAt(canvas, cx, cy + 23f * density, marker.title, border, density, isRed)
        }
    }

    private fun drawHomeMarker(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        marker: MapMarkerModel,
        density: Float,
        isRed: Boolean
    ) {
        if (marker.isSelected) {
            val radius = 15f * density
            fillPaint.color = if (isRed) 0x41D94B2B else 0x4B80D97A
            canvas.drawCircle(cx, cy, radius * 1.65f, fillPaint)

            val pinFill = marker.colorArgb?.toInt()
                ?: if (isRed) 0xFFD94B2B.toInt() else 0xFF10823E.toInt()
            val pinOutline = if (isRed) 0xCC5E1A12.toInt() else Color.WHITE
            drawDotMarker(canvas, cx, cy, radius, pinFill, pinOutline, 2.5f * density)

            val s = 6.5f * density
            arrowPath.reset()
            arrowPath.moveTo(cx, cy - s)
            arrowPath.lineTo(cx + s, cy - 0.1f * s)
            arrowPath.lineTo(cx + 0.72f * s, cy - 0.1f * s)
            arrowPath.lineTo(cx + 0.72f * s, cy + 0.85f * s)
            arrowPath.lineTo(cx - 0.72f * s, cy + 0.85f * s)
            arrowPath.lineTo(cx - 0.72f * s, cy - 0.1f * s)
            arrowPath.lineTo(cx - s, cy - 0.1f * s)
            arrowPath.close()
            fillPaint.color = if (isRed) 0xFFF5C6B8.toInt() else Color.WHITE
            canvas.drawPath(arrowPath, fillPaint)
            return
        }

        drawDotMarker(
            canvas, cx, cy, 7f * density,
            fill = marker.colorArgb?.toInt() ?: if (isRed) 0xE6C85A17.toInt() else 0xFFFFA94D.toInt(),
            outline = if (isRed) 0xFFF5C6B8.toInt() else Color.WHITE,
            strokeWidth = 2f * density
        )
        val label = marker.title.ifBlank { "Thuis" }
        homeLabelPaint.color = if (isRed) 0xFFF5C6B8.toInt() else Color.WHITE
        canvas.drawText(label, cx + 10f * density, cy - 8f * density, homeLabelPaint)
    }

    private fun drawObservationMarker(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        marker: MapMarkerModel,
        density: Float,
        isRed: Boolean
    ) {
        val hasMultiCount = marker.count > 1
        val radius = when {
            hasMultiCount -> 10.5f * density
            marker.isSelected -> 10f * density
            else -> 8f * density
        }
        if (marker.isSelected) {
            val accent = marker.badgeBorderColorArgb?.toInt()
                ?: if (isRed) 0xFFD94B2B.toInt() else 0xFF38BDF8.toInt()
            fillPaint.color = Color.argb(72, Color.red(accent), Color.green(accent), Color.blue(accent))
            strokePaint.color = accent
            strokePaint.strokeWidth = 2.6f * density
            val glowR = (if (hasMultiCount) 19f else 18f) * density
            canvas.drawCircle(cx, cy, glowR, fillPaint)
            canvas.drawCircle(cx, cy, glowR, strokePaint)
        }
        fillPaint.color = if (isRed) 0xCC0A0000.toInt() else 0xCC080E14.toInt()
        canvas.drawCircle(cx, cy, radius + 2.2f * density, fillPaint)

        fillPaint.color = marker.colorArgb?.toInt()
            ?: if (isRed) 0xFFD94B2B.toInt() else 0xFFE53935.toInt()
        strokePaint.color = if (isRed) 0xFFF5C6B8.toInt() else Color.WHITE
        strokePaint.strokeWidth = 2.2f * density
        canvas.drawCircle(cx, cy, radius, fillPaint)
        canvas.drawCircle(cx, cy, radius, strokePaint)

        if (hasMultiCount) {
            countTextPaint.color = if (isRed) 0xFFF5C6B8.toInt() else Color.WHITE
            val countYOffset = (countTextPaint.descent() + countTextPaint.ascent()) / 2f
            canvas.drawText(marker.count.toString(), cx, cy - countYOffset, countTextPaint)
        }

        if (marker.badgeCode.isNotBlank()) {
            val border = marker.badgeBorderColorArgb?.toInt() ?: when {
                marker.isSimultaneous -> if (isRed) 0xD98C3B1E.toInt() else 0xFF22C55E.toInt()
                isRed -> 0xFFD94B2B.toInt()
                else -> 0xFF38BDF8.toInt()
            }
            drawBadgeAt(canvas, cx + 16f * density, cy - 16f * density, marker.badgeCode, border, density, isRed)
        }
    }

    private fun drawBadge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        text: String,
        isSimultaneous: Boolean,
        density: Float,
        isRed: Boolean
    ) {
        val borderColor = when {
            isSimultaneous -> if (isRed) 0xD98C3B1E.toInt() else 0xFF22C55E.toInt()
            isRed -> 0xFFD94B2B.toInt()
            else -> 0xFF38BDF8.toInt()
        }
        drawBadgeAt(canvas, cx + 16f * density, cy - 16f * density, text, borderColor, density, isRed)
    }

    private fun drawBadgeAt(
        canvas: Canvas,
        bx: Float,
        by: Float,
        text: String,
        borderColor: Int,
        density: Float,
        isRed: Boolean
    ) {
        val padH = 6f * density
        val badgeH = 18f * density
        val radius = 9f * density
        val tw = badgeTextPaint.measureText(text)
        val halfW = maxOf(radius, tw / 2f + padH)
        val halfH = badgeH / 2f
        val yOffset = (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f

        badgeBgPaint.color = if (isRed) 0xE61A0505.toInt() else 0xE6121A24.toInt()
        badgeBorderPaint.color = borderColor
        badgeTextPaint.color = if (isRed) 0xFFF5C6B8.toInt() else Color.WHITE

        canvas.drawRoundRect(bx - halfW, by - halfH, bx + halfW, by + halfH, radius, radius, badgeBgPaint)
        canvas.drawRoundRect(bx - halfW, by - halfH, bx + halfW, by + halfH, radius, radius, badgeBorderPaint)
        canvas.drawText(text, bx, by - yOffset, badgeTextPaint)
    }

    private fun drawObserverHeading(
        canvas: Canvas,
        mapView: MapView,
        cx: Float,
        cy: Float,
        marker: MapMarkerModel,
        density: Float,
        isRed: Boolean,
        isLight: Boolean
    ) {
        headingArrowPaint.color = marker.colorArgb?.toInt()
            ?: if (isRed) 0xFFD94B2B.toInt() else Color.RED

        canvas.save()
        canvas.rotate(-mapView.mapOrientation, cx, cy)
        observerIconBitmap?.let { bmp ->
            headingIconPaint.colorFilter = when {
                isRed -> PorterDuffColorFilter(0xE6D95A2B.toInt(), PorterDuff.Mode.SRC_IN)
                !isLight -> PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
                else -> null
            }
            val half = 16f * density
            iconRect.set(cx - half, cy - half, cx + half, cy + half)
            canvas.drawBitmap(bmp, null, iconRect, headingIconPaint)
        }
        canvas.restore()

        canvas.save()
        val arrowRotation = marker.headingDegrees ?: -mapView.mapOrientation
        canvas.rotate(arrowRotation, cx, cy)
        arrowPath.reset()
        arrowPath.moveTo(cx, cy - 48f * density)
        arrowPath.lineTo(cx + 7f * density, cy - 26f * density)
        arrowPath.lineTo(cx, cy - 31f * density)
        arrowPath.lineTo(cx - 7f * density, cy - 26f * density)
        arrowPath.close()
        canvas.drawPath(arrowPath, headingArrowPaint)
        canvas.drawLine(cx, cy - 26f * density, cx, cy + 38f * density, headingArrowPaint)
        canvas.restore()
    }

    private fun toPixels(projection: org.osmdroid.views.Projection, coord: GeoCoordinate, out: Point) {
        reusableGeo.setCoords(coord.latitude, coord.longitude)
        projection.toPixels(reusableGeo, out)
    }
}
