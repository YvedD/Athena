package be.npmiddenkust.athena

import org.junit.Assert.assertEquals
import org.junit.Test

class OsrmBikeRouteServiceTest {
    @Test
    fun convertsGeoJsonLongitudeLatitudeIntoOsmDroidLatitudeLongitude() {
        val point = geoJsonPoint(longitude = 4.5, latitude = 51.25)

        assertEquals(51.25, point.latitude, 0.000001)
        assertEquals(4.5, point.longitude, 0.000001)
    }

}
