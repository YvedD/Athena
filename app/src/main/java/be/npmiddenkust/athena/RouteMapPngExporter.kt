package be.npmiddenkust.athena

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.views.MapView
import java.io.IOException
import kotlin.math.sqrt

/**
 * Android-specifieke helper om de door [be.npmiddenkust.athena.map.AthenaMapSurface]
 * gerenderde kaart in hoge resolutie (tot 6 MP) naar een PNG-bestand met bijschrift te exporteren.
 */
internal object RouteMapPngExporter {

    fun captureHighResolutionMap(rootView: View, caption: String): Bitmap? {
        val mapView = findMapView(rootView) ?: return null
        if (mapView.width <= 0 || mapView.height <= 0) return null

        val pixelLimit = 6_000_000.0
        val sourcePixels = mapView.width.toDouble() * mapView.height
        val scale = minOf(2.0, sqrt(pixelLimit / sourcePixels)).coerceAtLeast(1.0)
        val width = (mapView.width * scale).toInt()
        val height = (mapView.height * scale).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale.toFloat(), scale.toFloat())
        mapView.draw(canvas)

        val density = mapView.resources.displayMetrics.density
        val captionHeight = 24f * density
        val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 8, 14, 20)
            style = Paint.Style.FILL
        }
        canvas.drawRect(
            0f,
            mapView.height - captionHeight,
            mapView.width.toFloat(),
            mapView.height.toFloat(),
            backgroundPaint,
        )
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 12f * density
        }
        canvas.drawText(
            caption,
            10f * density,
            mapView.height - 8f * density,
            textPaint,
        )
        return bitmap
    }

    suspend fun writeBitmapToUri(context: Context, uri: Uri, bitmap: Bitmap) {
        withContext(Dispatchers.IO) {
            val output = context.contentResolver.openOutputStream(uri)
                ?: throw IOException("Het PNG-bestand kon niet worden geopend.")
            output.use {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) {
                    throw IOException("De kaart kon niet als PNG worden gecodeerd.")
                }
            }
        }
    }

    private fun findMapView(view: View): MapView? {
        if (view is MapView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findMapView(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }
}
