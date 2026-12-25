package be.npmiddenkust.athena

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UtmUtilTest {
    @Test
    fun parsesLocalAndFullyQualifiedOneKilometerHokCodes() {
        val local = UtmUtil.parseAssignedBlock("ds 98 76")
        val fullyQualified = UtmUtil.parseAssignedBlock("31U DS9876")

        assertNotNull(local)
        assertEquals(fullyQualified, local)
        assertEquals("31UDS9876", local?.code)
        assertEquals(0.0, local?.easting?.rem(1000.0) ?: Double.NaN, 0.0)
        assertEquals(0.0, local?.northing?.rem(1000.0) ?: Double.NaN, 0.0)
    }

    @Test
    fun rejectsCodesThatDoNotIdentifyOneKilometerHoks() {
        assertNull(UtmUtil.parseAssignedBlock("DS987"))
        assertNull(UtmUtil.parseAssignedBlock("DS987654"))
        assertNull(UtmUtil.parseAssignedBlock("not-a-hok"))
    }

    @Test
    fun buildsFourQuadrantCentersForEveryAssignedBlockAcrossMgrsColumnChange() {
        val codes = setOf(
            "31UDS9875", "31UDS9876", "31UDS9975", "31UDS9976", "31UDS9977",
            "31UES0077", "31UES0078", "31UES0079", "31UES0177", "31UES0178",
            "31UES0179"
        )

        val geometry = AssignedRouteGeometry.fromCodes(codes)

        assertEquals(11, geometry.size)
        assertEquals(44, geometry.sumOf { it.quadrantCenters.size })
        assertEquals(4, geometry.first { it.block.code == "31UDS9875" }.corners.size)
        assertEquals(4, geometry.first { it.block.code == "31UES0077" }.quadrantCenters.size)
        assertEquals(4, geometry.first { it.block.code == "31UES0077" }.quadrantCorners.size)
        assertEquals(
            listOf(4, 4, 4, 4),
            geometry.first { it.block.code == "31UES0077" }.quadrantCorners.map { it.size }
        )
    }
}
