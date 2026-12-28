package be.npmiddenkust.athena

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class UtmHemisphere {
    NORTH,
    SOUTH
}

data class UtmCoordinate(
    val zone: Int,
    val hemisphere: UtmHemisphere,
    val easting: Double,
    val northing: Double
) {
    fun toGeoCoordinate(): GeoCoordinate = UtmUtil.utmToLatLon(this)
}

data class MgrsCoordinate(
    val zone: Int,
    val band: Char,
    val column: Char,
    val row: Char,
    val easting: Int,
    val northing: Int
) {
    override fun toString(): String {
        val eStr = easting.coerceIn(0, 99_999).toString().padStart(5, '0')
        val nStr = northing.coerceIn(0, 99_999).toString().padStart(5, '0')
        return "$zone$band$column$row$eStr$nStr"
    }
}

/**
 * Pure-Kotlin WGS84 ↔ UTM/MGRS conversie voor Belgische 1 × 1 km UTM-hokcodes (bv. `DS9876`)
 * en 500 m kwadranten (`1 = NW, 2 = NO, 3 = ZW, 4 = ZO`).
 */
object UtmUtil {
    private const val WGS84_A = 6_378_137.0
    private const val WGS84_F = 1.0 / 298.257223563
    private const val WGS84_E2 = WGS84_F * (2.0 - WGS84_F)
    private const val WGS84_EP2 = WGS84_E2 / (1.0 - WGS84_E2)
    private const val K0 = 0.9996
    private const val FALSE_EASTING = 500_000.0
    private const val FALSE_NORTHING_SOUTH = 10_000_000.0

    private const val LAT_BANDS = "CDEFGHJKLMNPQRSTUVWX"
    private val COL_SETS = arrayOf("ABCDEFGH", "JKLMNPQR", "STUVWXYZ")
    private const val ROW_LETTERS = "ABCDEFGHJKLMNPQRSTUV"

    data class AssignedBlock(
        val code: String,
        val displayCode: String,
        val zone: Int,
        val hemisphere: UtmHemisphere,
        val easting: Double,
        val northing: Double
    )

    private val localBlockPattern = Regex("[A-HJ-NP-Z]{2}\\d{4}")
    private val fullBlockPattern =
        Regex("([1-9]|[1-5]\\d|60)([C-HJ-NP-X])([A-HJ-NP-Z])([A-HJ-NP-V])(\\d{2})(\\d{2})")

    data class Cell(
        val hok: String,
        val kwadrant: String,
        val mgrs: String,
        val easting: Double,
        val northing: Double
    )

    fun cellFor(lat: Double, lon: Double): Cell? {
        val utm = latLonToUtm(lat, lon) ?: return null
        val mgrs = utmToMgrs(utm, lat) ?: return null
        return Cell(
            hok = hokFor(mgrs),
            kwadrant = quadrant(utm),
            mgrs = mgrs.toString(),
            easting = utm.easting,
            northing = utm.northing
        )
    }

    fun hokFor(m: MgrsCoordinate): String {
        val eKm = (m.easting / 1000).coerceIn(0, 99).toString().padStart(2, '0')
        val nKm = (m.northing / 1000).coerceIn(0, 99).toString().padStart(2, '0')
        return "${m.column}${m.row}$eKm$nKm"
    }

    fun hokFor(utm: UtmCoordinate): String? = utmToMgrs(utm)?.let(::hokFor)

    fun latLonToUtm(latitude: Double, longitude: Double): UtmCoordinate? {
        if (!latitude.isFinite() || !longitude.isFinite()) return null
        if (latitude < -80.0 || latitude > 84.0 || longitude < -180.0 || longitude > 180.0) {
            return null
        }

        val normLon = if (longitude == 180.0) -180.0 else longitude
        val zone = computeZone(latitude, normLon)
        val lonOrigin = (zone - 1) * 6.0 - 180.0 + 3.0

        val latRad = latitude * (PI / 180.0)
        val lonRad = normLon * (PI / 180.0)
        val lonOriginRad = lonOrigin * (PI / 180.0)

        val sinLat = sin(latRad)
        val cosLat = cos(latRad)
        val tanLat = tan(latRad)

        val n = WGS84_A / sqrt(1.0 - WGS84_E2 * sinLat * sinLat)
        val t = tanLat * tanLat
        val c = WGS84_EP2 * cosLat * cosLat
        val a = cosLat * (lonRad - lonOriginRad)

        val e4 = WGS84_E2 * WGS84_E2
        val e6 = e4 * WGS84_E2
        val m = WGS84_A * (
            (1.0 - WGS84_E2 / 4.0 - 3.0 * e4 / 64.0 - 5.0 * e6 / 256.0) * latRad -
                (3.0 * WGS84_E2 / 8.0 + 3.0 * e4 / 32.0 + 45.0 * e6 / 1024.0) * sin(2.0 * latRad) +
                (15.0 * e4 / 256.0 + 45.0 * e6 / 1024.0) * sin(4.0 * latRad) -
                (35.0 * e6 / 3072.0) * sin(6.0 * latRad)
            )

        val a2 = a * a
        val a3 = a2 * a
        val a4 = a2 * a2
        val a5 = a4 * a
        val a6 = a4 * a2

        val easting = K0 * n * (
            a + (1.0 - t + c) * a3 / 6.0 +
                (5.0 - 18.0 * t + t * t + 72.0 * c - 58.0 * WGS84_EP2) * a5 / 120.0
            ) + FALSE_EASTING

        var northing = K0 * (
            m + n * tanLat * (
                a2 / 2.0 +
                    (5.0 - t + 9.0 * c + 4.0 * c * c) * a4 / 24.0 +
                    (61.0 - 58.0 * t + t * t + 600.0 * c - 330.0 * WGS84_EP2) * a6 / 720.0
                )
            )
        val hemisphere = if (latitude >= 0.0) UtmHemisphere.NORTH else UtmHemisphere.SOUTH
        if (hemisphere == UtmHemisphere.SOUTH) {
            northing += FALSE_NORTHING_SOUTH
        }
        return UtmCoordinate(zone, hemisphere, easting, northing)
    }

    fun utmToLatLon(utm: UtmCoordinate): GeoCoordinate =
        utmToLatLon(utm.zone, utm.hemisphere, utm.easting, utm.northing)

    fun utmToLatLon(
        zone: Int,
        hemisphere: UtmHemisphere,
        easting: Double,
        northing: Double
    ): GeoCoordinate {
        val x = easting - FALSE_EASTING
        val y = if (hemisphere == UtmHemisphere.SOUTH) northing - FALSE_NORTHING_SOUTH else northing

        val e1 = (1.0 - sqrt(1.0 - WGS84_E2)) / (1.0 + sqrt(1.0 - WGS84_E2))
        val e4 = WGS84_E2 * WGS84_E2
        val e6 = e4 * WGS84_E2

        val m = y / K0
        val mu = m / (WGS84_A * (1.0 - WGS84_E2 / 4.0 - 3.0 * e4 / 64.0 - 5.0 * e6 / 256.0))

        val e1Sq = e1 * e1
        val e1Cu = e1Sq * e1
        val e1Quad = e1Sq * e1Sq

        val phi1 = mu +
            (3.0 * e1 / 2.0 - 27.0 * e1Cu / 32.0) * sin(2.0 * mu) +
            (21.0 * e1Sq / 16.0 - 55.0 * e1Quad / 32.0) * sin(4.0 * mu) +
            (151.0 * e1Cu / 96.0) * sin(6.0 * mu) +
            (1097.0 * e1Quad / 512.0) * sin(8.0 * mu)

        val sinPhi1 = sin(phi1)
        val cosPhi1 = cos(phi1)
        val tanPhi1 = tan(phi1)

        val n1 = WGS84_A / sqrt(1.0 - WGS84_E2 * sinPhi1 * sinPhi1)
        val t1 = tanPhi1 * tanPhi1
        val c1 = WGS84_EP2 * cosPhi1 * cosPhi1
        val r1 = WGS84_A * (1.0 - WGS84_E2) / (1.0 - WGS84_E2 * sinPhi1 * sinPhi1).pow(1.5)
        val d = x / (n1 * K0)

        val d2 = d * d
        val d3 = d2 * d
        val d4 = d2 * d2
        val d5 = d4 * d
        val d6 = d4 * d2

        val latRad = phi1 - (n1 * tanPhi1 / r1) * (
            d2 / 2.0 -
                (5.0 + 3.0 * t1 + 10.0 * c1 - 4.0 * c1 * c1 - 9.0 * WGS84_EP2) * d4 / 24.0 +
                (61.0 + 90.0 * t1 + 298.0 * c1 + 45.0 * t1 * t1 - 252.0 * WGS84_EP2 - 3.0 * c1 * c1) * d6 / 720.0
            )

        val lonOrigin = (zone - 1) * 6.0 - 180.0 + 3.0
        val lonRad = (
            d -
                (1.0 + 2.0 * t1 + c1) * d3 / 6.0 +
                (5.0 - 2.0 * c1 + 28.0 * t1 - 3.0 * c1 * c1 + 8.0 * WGS84_EP2 + 24.0 * t1 * t1) * d5 / 120.0
            ) / cosPhi1

        val lat = latRad * (180.0 / PI)
        val lon = lonOrigin + lonRad * (180.0 / PI)
        return GeoCoordinate(lat, lon)
    }

    fun utmToMgrs(utm: UtmCoordinate, knownLatitude: Double? = null): MgrsCoordinate? {
        val lat = knownLatitude ?: utmToLatLon(utm).latitude
        val band = latitudeBand(lat) ?: return null

        val colIndex = floor(utm.easting / 100_000.0).toInt()
        if (colIndex !in 1..8) return null
        val colSet = COL_SETS[(utm.zone - 1) % 3]
        val colChar = colSet[colIndex - 1]

        val rowOffset = if (utm.zone % 2 == 1) 0 else 5
        val row100k = floor(utm.northing / 100_000.0).toInt()
        val rowIndex = ((row100k % 20) + rowOffset + 20) % 20
        val rowChar = ROW_LETTERS[rowIndex]

        val eastingMod = floor(((utm.easting % 100_000.0) + 100_000.0) % 100_000.0).toInt()
        val northingMod = floor(((utm.northing % 100_000.0) + 100_000.0) % 100_000.0).toInt()

        return MgrsCoordinate(
            zone = utm.zone,
            band = band,
            column = colChar,
            row = rowChar,
            easting = eastingMod,
            northing = northingMod
        )
    }

    fun parseAssignedBlock(input: String): AssignedBlock? {
        val normalized = input.trim().uppercase().filterNot(Char::isWhitespace)
        val mgrsCode = when {
            localBlockPattern.matches(normalized) -> "31U$normalized"
            fullBlockPattern.matches(normalized) -> normalized
            else -> return null
        }

        val match = fullBlockPattern.matchEntire(mgrsCode) ?: return null
        val zone = match.groupValues[1].toIntOrNull() ?: return null
        if (zone !in 1..60) return null
        val band = match.groupValues[2][0]
        val colChar = match.groupValues[3][0]
        val rowChar = match.groupValues[4][0]
        val eKm = match.groupValues[5].toIntOrNull() ?: return null
        val nKm = match.groupValues[6].toIntOrNull() ?: return null

        val colSet = COL_SETS[(zone - 1) % 3]
        val colPos = colSet.indexOf(colChar)
        if (colPos < 0) return null
        val easting = (colPos + 1) * 100_000.0 + eKm * 1000.0
        if (easting !in 100_000.0..900_000.0) return null

        val rowPos = ROW_LETTERS.indexOf(rowChar)
        if (rowPos < 0) return null
        val rowOffset = if (zone % 2 == 1) 0 else 5
        val rowMod20 = (rowPos - rowOffset + 20) % 20

        val hemisphere = if (band >= 'N') UtmHemisphere.NORTH else UtmHemisphere.SOUTH
        val (bandMinLat, bandMaxLat) = latitudeBandBounds(band) ?: return null

        // Zoek de juiste 2 000 000 m noord-cyclus die binnen de opgegeven breedteband valt
        var resolvedNorthing: Double? = null
        for (cycle in 0..5) {
            val candidateNorthing = cycle * 2_000_000.0 + rowMod20 * 100_000.0 + nKm * 1000.0
            if (candidateNorthing < 0.0 || candidateNorthing >= 10_000_000.0) continue
            val center = utmToLatLon(zone, hemisphere, easting + 500.0, candidateNorthing + 500.0)
            if (center.latitude >= bandMinLat - 0.05 && center.latitude <= bandMaxLat + 0.05) {
                resolvedNorthing = candidateNorthing
                break
            }
        }
        val northing = resolvedNorthing ?: return null

        val eStr = eKm.toString().padStart(2, '0')
        val nStr = nKm.toString().padStart(2, '0')
        val displayCode = "$colChar$rowChar$eStr$nStr"
        return AssignedBlock(
            code = "$zone$band$displayCode",
            displayCode = displayCode,
            zone = zone,
            hemisphere = hemisphere,
            easting = easting,
            northing = northing
        )
    }

    private fun computeZone(latitude: Double, longitude: Double): Int {
        var zone = floor((longitude + 180.0) / 6.0).toInt() + 1
        // Noorwegen-uitzondering (zone 32V)
        if (latitude in 56.0..<64.0 && longitude in 3.0..<12.0) {
            zone = 32
        }
        // Spitsbergen-uitzonderingen (band X)
        if (latitude in 72.0..84.0) {
            zone = when {
                longitude in 0.0..<9.0 -> 31
                longitude in 9.0..<21.0 -> 33
                longitude in 21.0..<33.0 -> 35
                longitude in 33.0..<42.0 -> 37
                else -> zone
            }
        }
        return zone.coerceIn(1, 60)
    }

    private fun latitudeBand(latitude: Double): Char? {
        if (latitude < -80.0 || latitude > 84.0) return null
        val index = if (latitude >= 72.0) {
            LAT_BANDS.lastIndex
        } else {
            floor((latitude + 80.0) / 8.0).toInt().coerceIn(0, LAT_BANDS.lastIndex - 1)
        }
        return LAT_BANDS[index]
    }

    private fun latitudeBandBounds(band: Char): Pair<Double, Double>? {
        val index = LAT_BANDS.indexOf(band)
        if (index < 0) return null
        val minLat = -80.0 + index * 8.0
        val maxLat = if (band == 'X') 84.0 else minLat + 8.0
        return minLat to maxLat
    }

    private fun quadrant(utm: UtmCoordinate): String {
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
