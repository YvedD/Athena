package be.npmiddenkust.athena.map

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import be.npmiddenkust.athena.GeoCoordinate
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import kotlin.math.hypot

/**
 * Tekent routes, peilingspijlen (standplaats → exemplaar) en groene gestippelde
 * simultaanpijlen (`◄- - - -►`) op een Android OSMDroid [MapView].
 */
internal class OsmPolylinesOverlay : Overlay() {
    private var scene: AthenaMapScene = AthenaMapScene()
    private var cachedDensity: Float = -1f

    private val p0 = Point()
    private val p1 = Point()
    private val reusableGeo = GeoPoint(0.0, 0.0)
    private val path = Path()
    private val arrowPath = Path()

    private val routeCasingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val routeLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bearingCasingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val bearingLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val bearingArrowOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val bearingArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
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

    private var routeDashedEffect: DashPathEffect? = null
    private val routeArrowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val routeArrowOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val ghostLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val ghostFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ghostStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val shiftBadgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shiftBadgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val shiftBadgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    fun updateScene(newScene: AthenaMapScene) {
        scene = newScene
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || !isEnabled) return
        val polylines = scene.polylines
        if (polylines.isEmpty()) return
        val density = mapView.context.resources.displayMetrics.density
        if (density != cachedDensity) {
            cachedDensity = density
            bearingCasingPaint.strokeWidth = 4.6f * density
            bearingLinePaint.strokeWidth = 2.8f * density
            bearingArrowOutlinePaint.strokeWidth = 1.8f * density
            simCasingPaint.strokeWidth = 5.4f * density
            simDashedPaint.strokeWidth = 3f * density
            simDashedPaint.pathEffect = DashPathEffect(floatArrayOf(9f * density, 6f * density), 0f)
            simArrowOutlinePaint.strokeWidth = 2.2f * density
            routeDashedEffect = DashPathEffect(floatArrayOf(10f * density, 7f * density), 0f)
            routeArrowOutlinePaint.strokeWidth = 1.5f * density
            ghostLinePaint.strokeWidth = 2.6f * density
            ghostLinePaint.pathEffect = DashPathEffect(floatArrayOf(8f * density, 7f * density), 0f)
            ghostStrokePaint.strokeWidth = 2f * density
            ghostStrokePaint.pathEffect = DashPathEffect(floatArrayOf(5f * density, 4f * density), 0f)
            shiftBadgeBorderPaint.strokeWidth = 1.6f * density
            shiftBadgeTextPaint.textSize = 11.5f * density
        }

        val projection = mapView.projection
        val isRed = scene.layer.isRedLight
        for (line in polylines) {
            if (line.points.size < 2) continue
            when (line.kind) {
                MapPolylineKind.ROUTE -> drawRoute(canvas, projection, line, density, isRed)
                MapPolylineKind.BEARING_ARROW -> drawBearingArrow(canvas, projection, line, density, isRed)
                MapPolylineKind.SIMULTANEOUS_LINK -> drawSimultaneousArrow(canvas, projection, line, density, isRed)
                MapPolylineKind.GHOST_SHIFT -> drawGhostShift(canvas, projection, line, density, isRed)
            }
        }
    }

    private fun drawRoute(
        canvas: Canvas,
        projection: org.osmdroid.views.Projection,
        line: MapPolylineModel,
        density: Float,
        isRed: Boolean
    ) {
        path.reset()
        for (i in line.points.indices) {
            toPixels(projection, line.points[i], p0)
            if (i == 0) path.moveTo(p0.x.toFloat(), p0.y.toFloat())
            else path.lineTo(p0.x.toFloat(), p0.y.toFloat())
        }
        val strokePx = line.strokeWidthDp * density
        val dashEffect = if (line.dashed) routeDashedEffect else null
        routeCasingPaint.color = line.casingColorArgb?.toInt()
            ?: if (isRed) 0xCC0A0000.toInt() else 0xCC0D1110.toInt()
        routeCasingPaint.strokeWidth = strokePx + 2.4f * density
        routeCasingPaint.pathEffect = dashEffect
        routeLinePaint.color = line.colorArgb?.toInt()
            ?: if (isRed) 0xE6D94B2B.toInt() else 0xFF9103A9.toInt()
        routeLinePaint.strokeWidth = strokePx
        routeLinePaint.pathEffect = dashEffect
        canvas.drawPath(path, routeCasingPaint)
        canvas.drawPath(path, routeLinePaint)

        if (line.showDirectionArrows && line.points.size >= 2) {
            drawRouteDirectionArrows(canvas, projection, line.points, density, isRed)
        }
    }

    private fun drawRouteDirectionArrows(
        canvas: Canvas,
        projection: org.osmdroid.views.Projection,
        points: List<GeoCoordinate>,
        density: Float,
        isRed: Boolean
    ) {
        val spacing = 110f * density
        val arrowLength = 14f * density
        val arrowHalfWidth = 6f * density
        routeArrowFillPaint.color = if (isRed) 0xFFF5C6B8.toInt() else android.graphics.Color.WHITE
        routeArrowOutlinePaint.color = if (isRed) 0xFF3A0A06.toInt() else 0xFF003C5A.toInt()

        var distanceToNextArrow = spacing
        for (index in 0 until points.lastIndex) {
            toPixels(projection, points[index], p0)
            toPixels(projection, points[index + 1], p1)
            val startX = p0.x.toFloat()
            val startY = p0.y.toFloat()
            val deltaX = (p1.x - p0.x).toFloat()
            val deltaY = (p1.y - p0.y).toFloat()
            val segmentLength = hypot(deltaX.toDouble(), deltaY.toDouble()).toFloat()
            if (segmentLength <= 0f) continue

            val dirX = deltaX / segmentLength
            val dirY = deltaY / segmentLength
            var distOnSegment = 0f
            while (distOnSegment + distanceToNextArrow <= segmentLength) {
                distOnSegment += distanceToNextArrow
                val cx = startX + dirX * distOnSegment
                val cy = startY + dirY * distOnSegment
                val tipX = cx + dirX * arrowLength / 2f
                val tipY = cy + dirY * arrowLength / 2f
                val baseX = cx - dirX * arrowLength / 2f
                val baseY = cy - dirY * arrowLength / 2f
                val perpX = -dirY
                val perpY = dirX
                arrowPath.reset()
                arrowPath.moveTo(tipX, tipY)
                arrowPath.lineTo(baseX + perpX * arrowHalfWidth, baseY + perpY * arrowHalfWidth)
                arrowPath.lineTo(baseX - perpX * arrowHalfWidth, baseY - perpY * arrowHalfWidth)
                arrowPath.close()
                canvas.drawPath(arrowPath, routeArrowFillPaint)
                canvas.drawPath(arrowPath, routeArrowOutlinePaint)
                distanceToNextArrow = spacing
            }
            distanceToNextArrow -= segmentLength - distOnSegment
        }
    }

    private fun drawBearingArrow(
        canvas: Canvas,
        projection: org.osmdroid.views.Projection,
        line: MapPolylineModel,
        density: Float,
        isRed: Boolean
    ) {
        toPixels(projection, line.points.first(), p0)
        toPixels(projection, line.points.last(), p1)
        val sx = p0.x.toFloat()
        val sy = p0.y.toFloat()
        val ex = p1.x.toFloat()
        val ey = p1.y.toFloat()
        val dx = ex - sx
        val dy = ey - sy
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 2f) return

        val casingColor = if (isRed) 0xB30A0000.toInt() else 0xB30D1110.toInt()
        val color = line.colorArgb?.toInt()
            ?: if (isRed) 0xE6C85A17.toInt() else 0xFFFFC107.toInt()
        bearingCasingPaint.color = casingColor
        bearingLinePaint.color = color
        bearingArrowOutlinePaint.color = casingColor
        bearingArrowPaint.color = color

        val ux = dx / len
        val uy = dy / len
        val retract = 11f * density
        val headLen = 10f * density
        val halfWidth = 5f * density
        val tipX = if (len > retract + headLen) ex - ux * retract else ex
        val tipY = if (len > retract + headLen) ey - uy * retract else ey

        canvas.drawLine(sx, sy, tipX, tipY, bearingCasingPaint)
        canvas.drawLine(sx, sy, tipX, tipY, bearingLinePaint)
        if (len > headLen * 1.4f) {
            val baseX = tipX - ux * headLen
            val baseY = tipY - uy * headLen
            val sideX = -uy * halfWidth
            val sideY = ux * halfWidth
            arrowPath.reset()
            arrowPath.moveTo(tipX, tipY)
            arrowPath.lineTo(baseX + sideX, baseY + sideY)
            arrowPath.lineTo(baseX - sideX, baseY - sideY)
            arrowPath.close()
            canvas.drawPath(arrowPath, bearingArrowOutlinePaint)
            canvas.drawPath(arrowPath, bearingArrowPaint)
        }
    }

    private fun drawSimultaneousArrow(
        canvas: Canvas,
        projection: org.osmdroid.views.Projection,
        line: MapPolylineModel,
        density: Float,
        isRed: Boolean
    ) {
        toPixels(projection, line.points.first(), p0)
        toPixels(projection, line.points.last(), p1)
        val sx = p0.x.toFloat()
        val sy = p0.y.toFloat()
        val ex = p1.x.toFloat()
        val ey = p1.y.toFloat()
        val dx = ex - sx
        val dy = ey - sy
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 2f) return

        val casingColor = if (isRed) 0xCC0A0000.toInt() else 0xCC0D1110.toInt()
        val simColor = line.colorArgb?.toInt()
            ?: if (isRed) 0xD98C3B1E.toInt() else 0xFF22C55E.toInt()
        simCasingPaint.color = casingColor
        simDashedPaint.color = simColor
        simArrowOutlinePaint.color = casingColor
        simArrowFillPaint.color = simColor

        val retract = 14f * density
        val headLen = 10.5f * density
        val halfWidth = 5.4f * density

        if (len > retract * 2f + 4f * density) {
            val ux = dx / len
            val uy = dy / len
            val tipAX = sx + ux * retract
            val tipAY = sy + uy * retract
            val tipBX = ex - ux * retract
            val tipBY = ey - uy * retract
            val inset = if (len > (retract + headLen) * 2f) headLen * 0.7f else 0f
            val lsx = tipAX + ux * inset
            val lsy = tipAY + uy * inset
            val lex = tipBX - ux * inset
            val ley = tipBY - uy * inset

            canvas.drawLine(lsx, lsy, lex, ley, simCasingPaint)
            canvas.drawLine(lsx, lsy, lex, ley, simDashedPaint)
            drawSimHead(canvas, tipAX, tipAY, -ux, -uy, headLen, halfWidth)
            drawSimHead(canvas, tipBX, tipBY, ux, uy, headLen, halfWidth)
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
        headLen: Float,
        halfWidth: Float
    ) {
        val baseX = tipX - dirX * headLen
        val baseY = tipY - dirY * headLen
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
        line: MapPolylineModel,
        density: Float,
        isRed: Boolean
    ) {
        toPixels(projection, line.points.first(), p0)
        toPixels(projection, line.points.last(), p1)
        val ox = p0.x.toFloat()
        val oy = p0.y.toFloat()
        val cx = p1.x.toFloat()
        val cy = p1.y.toFloat()

        val accentColor = line.colorArgb?.toInt()
            ?: if (isRed) 0xFFD94B2B.toInt() else 0xFF38BDF8.toInt()
        ghostLinePaint.color = if (isRed) 0xCCCF4F2C.toInt() else 0xCCF5F8FA.toInt()
        ghostFillPaint.color = if (isRed) 0x554D0000 else 0x66121A24
        ghostStrokePaint.color = if (isRed) 0xCCB84A24.toInt() else 0xCCB0BEC5.toInt()

        canvas.drawLine(ox, oy, cx, cy, ghostLinePaint)

        val ghostRadius = 7.5f * density
        canvas.drawCircle(ox, oy, ghostRadius, ghostFillPaint)
        canvas.drawCircle(ox, oy, ghostRadius, ghostStrokePaint)

        if (line.label.isNotBlank()) {
            val distPx = hypot((cx - ox).toDouble(), (cy - oy).toDouble())
            if (distPx >= 26.0 * density) {
                val midX = (ox + cx) / 2f
                val midY = (oy + cy) / 2f - 10f * density
                val padH = 6.5f * density
                val height = 19f * density
                val radius = height / 2f
                val textWidth = shiftBadgeTextPaint.measureText(line.label)
                val halfW = maxOf(radius, textWidth / 2f + padH)
                val halfH = height / 2f

                shiftBadgeBgPaint.color = if (isRed) 0xE61A0505.toInt() else 0xE6121A24.toInt()
                shiftBadgeBorderPaint.color = accentColor
                shiftBadgeTextPaint.color = if (isRed) 0xFFF5C6B8.toInt() else Color.WHITE

                canvas.drawRoundRect(midX - halfW, midY - halfH, midX + halfW, midY + halfH, radius, radius, shiftBadgeBgPaint)
                canvas.drawRoundRect(midX - halfW, midY - halfH, midX + halfW, midY + halfH, radius, radius, shiftBadgeBorderPaint)
                val yOffset = (shiftBadgeTextPaint.descent() + shiftBadgeTextPaint.ascent()) / 2f
                canvas.drawText(line.label, midX, midY - yOffset, shiftBadgeTextPaint)
            }
        }
    }

    private fun toPixels(projection: org.osmdroid.views.Projection, coord: GeoCoordinate, out: Point) {
        reusableGeo.setCoords(coord.latitude, coord.longitude)
        projection.toPixels(reusableGeo, out)
    }
}
