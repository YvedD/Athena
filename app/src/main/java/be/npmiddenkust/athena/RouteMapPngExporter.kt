package be.npmiddenkust.athena

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.math.sqrt

/**
 * Android-specifieke helper om de door [be.npmiddenkust.athena.map.AthenaMapSurface]
 * (MapLibre GPU-surface + Compose-overlays) gerenderde kaart in hoge resolutie (tot 6 MP)
 * naar een PNG-bestand met Glassmorph-bijschriftbalk te exporteren.
 */
internal object RouteMapPngExporter {

    suspend fun captureHighResolutionMap(window: Window, caption: String): Bitmap? =
        withContext(Dispatchers.Main.immediate) {
            val rootView = window.decorView
            if (rootView.width <= 0 || rootView.height <= 0) return@withContext null

            val rawBitmap = captureWindowViaPixelCopy(window, rootView.width, rootView.height)
                ?: captureViewFallback(rootView)
                ?: return@withContext null

            val pixelLimit = 6_000_000.0
            val sourcePixels = rawBitmap.width.toDouble() * rawBitmap.height
            val scale = minOf(2.0, sqrt(pixelLimit / sourcePixels)).coerceAtLeast(1.0)
            val outWidth = (rawBitmap.width * scale).toInt()
            val outHeight = (rawBitmap.height * scale).toInt()

            val outputBitmap = if (outWidth != rawBitmap.width || outHeight != rawBitmap.height) {
                Bitmap.createScaledBitmap(rawBitmap, outWidth, outHeight, true).also {
                    rawBitmap.recycle()
                }
            } else {
                rawBitmap
            }

            val canvas = Canvas(outputBitmap)
            val density = rootView.resources.displayMetrics.density * scale.toFloat()
            val captionHeight = 28f * density
            val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(214, 18, 26, 36)
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(34, 124, 175)
                style = Paint.Style.STROKE
                strokeWidth = 1.2f * density
            }
            val topY = outputBitmap.height - captionHeight
            canvas.drawRect(
                0f,
                topY,
                outputBitmap.width.toFloat(),
                outputBitmap.height.toFloat(),
                backgroundPaint,
            )
            canvas.drawLine(0f, topY, outputBitmap.width.toFloat(), topY, borderPaint)

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 12f * density
                isFakeBoldText = true
            }
            canvas.drawText(
                caption,
                12f * density,
                outputBitmap.height - 9f * density,
                textPaint,
            )
            outputBitmap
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

    private suspend fun captureWindowViaPixelCopy(
        window: Window,
        width: Int,
        height: Int,
    ): Bitmap? = suspendCancellableCoroutine { cont ->
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(
                window,
                bitmap,
                { copyResult ->
                    if (!cont.isActive) {
                        bitmap.recycle()
                        return@request
                    }
                    if (copyResult == PixelCopy.SUCCESS) {
                        cont.resume(bitmap)
                    } else {
                        bitmap.recycle()
                        cont.resume(null)
                    }
                },
                Handler(Looper.getMainLooper()),
            )
        } catch (_: IllegalArgumentException) {
            bitmap.recycle()
            if (cont.isActive) cont.resume(null)
        }
    }

    private fun captureViewFallback(rootView: android.view.View): Bitmap? =
        runCatching {
            val bitmap = Bitmap.createBitmap(rootView.width, rootView.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            rootView.draw(canvas)
            bitmap
        }.getOrNull()
}
