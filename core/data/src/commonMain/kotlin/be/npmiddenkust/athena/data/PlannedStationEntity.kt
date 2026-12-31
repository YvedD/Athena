package be.npmiddenkust.athena.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Vooraf verkend of op kaart voorbereid afspeelpunt voor toekomstig veldwerk.
 * Strikt gescheiden van [StationVisitEntity] en telrondes (geen ronde 1/2/3 gekoppeld).
 * Per `(utmCode, quadrant)` is hoogstens één actief afspeelpunt toegestaan.
 */
@Entity(
    tableName = "planned_stations",
    indices = [
        Index(value = ["utmCode", "quadrant"], unique = true)
    ]
)
class PlannedStationEntity(
    @PrimaryKey
    var id: String = "",
    var utmCode: String = "",
    var quadrant: String = "",
    var latitude: Double = 0.0,
    var longitude: Double = 0.0,
    var mgrs: String = "",
    var source: String = SOURCE_FIELD_GPS,
    var gpsAccuracyMeters: Float = -1f,
    var displacementFromGpsMeters: Double = 0.0,
    var createdAtMillis: Long = 0L,
    var updatedAtMillis: Long = 0L,
) {
    val isFieldVerified: Boolean
        get() = source == SOURCE_FIELD_GPS || source == SOURCE_FIELD_ADJUSTED

    companion object {
        const val SOURCE_FIELD_GPS: String = "FIELD_GPS"
        const val SOURCE_FIELD_ADJUSTED: String = "FIELD_ADJUSTED"
        const val SOURCE_MAP_PLANNED: String = "MAP_PLANNED"
    }
}
