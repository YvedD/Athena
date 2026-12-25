package be.npmiddenkust.athena

import mil.nga.grid.features.Point
import mil.nga.grid.Hemisphere
import mil.nga.mgrs.MGRS
import mil.nga.mgrs.utm.UTM
import java.text.ParseException
import java.util.Locale
import kotlin.math.floor

/** Belgische UTM-hokcode (bv. DS9876) en kwadrant (1 = NW, 2 = NO, 3 = ZW, 4 = ZO) van 500 m. */
object UtmUtil {
    data class AssignedBlock(
        val code: String,
        val displayCode: String,
        val zone: Int,
        val hemisphere: Hemisphere,
        val easting: Double,
        val northing: Double
    )

    private val localBlockPattern = Regex("[A-HJ-NP-Z]{2}\\d{4}")
    private val fullBlockPattern =
        Regex("(?:[1-9]|[1-5]\\d|60)[C-HJ-NP-X][A-HJ-NP-Z]{2}\\d{4}")

    data class Cell(
        val hok: String,
        val kwadrant: String,
        val mgrs: String,
        val easting: Double,
        val northing: Double
    )

    fun cellFor(lat: Double, lon: Double): Cell? = try {
        val utm = UTM.from(Point.point(lon, lat))
        val mgrs = utm.toMGRS()
        Cell(
            hokFor(mgrs),
            quadrant(utm),
            mgrs.toString(),
            utm.easting,
            utm.northing
        )
    } catch (_: Exception) {
        null
    }

    fun hokFor(m: MGRS): String {
        val eKm = (m.easting / 1000L).toInt()
        val nKm = (m.northing / 1000L).toInt()
        return String.format(Locale.US, "%c%c%02d%02d", m.column, m.row, eKm, nKm)
    }

    fun parseAssignedBlock(input: String): AssignedBlock? {
        val normalized = input.trim().uppercase(Locale.ROOT).filterNot(Char::isWhitespace)
        val mgrsCode = when {
            localBlockPattern.matches(normalized) -> "31U$normalized"
            fullBlockPattern.matches(normalized) -> normalized
            else -> return null
        }

        return try {
            val mgrs = MGRS.parse(mgrsCode)
            if (mgrs.accuracy() != 2) return null
            val utm = mgrs.toUTM()
            if (utm.easting !in 100_000.0..900_000.0 ||
                utm.northing < 0.0 || utm.northing >= 10_000_000.0
            ) {
                return null
            }
            val eastingKm = (mgrs.easting / 1000L).toInt().toString().padStart(2, '0')
            val northingKm = (mgrs.northing / 1000L).toInt().toString().padStart(2, '0')
            val displayCode = "${mgrs.column}${mgrs.row}$eastingKm$northingKm"
            AssignedBlock(
                code = "${mgrs.zone}${mgrs.band}$displayCode",
                displayCode = displayCode,
                zone = mgrs.zone,
                hemisphere = mgrs.hemisphere,
                easting = floor(utm.easting / 1000.0) * 1000.0,
                northing = floor(utm.northing / 1000.0) * 1000.0
            )
        } catch (_: ParseException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun quadrant(utm: UTM): String {
        val modE = ((utm.easting % 1000.0) + 1000.0) % 1000.0
        val modN = ((utm.northing % 1000.0) + 1000.0) % 1000.0
        val west = modE < 500.0
        val north = modN >= 500.0
        return when {
            north && west -> "1"
            north && !west -> "2"
            !north && west -> "3"
            else -> "4"
        }
    }

    /** Maanstand (Volle/Halve/Nieuwe maan) voor een tijdstip. */
    fun moonPhase(timeMillis: Long): String {
        val synodic = 29.530588853
        val refNewMoon = 947182440000L // 2000-01-06 18:14 UTC
        val days = (timeMillis - refNewMoon) / 86_400_000.0
        val p = (days / synodic) - floor(days / synodic)
        return when {
            p < 0.125 || p >= 0.875 -> "Nieuwe maan"
            p in 0.375..0.625 -> "Volle maan"
            else -> "Halve maan"
        }
    }
}
