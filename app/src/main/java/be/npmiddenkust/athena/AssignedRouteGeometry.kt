package be.npmiddenkust.athena

import mil.nga.mgrs.MGRS
import mil.nga.mgrs.utm.UTM
import org.osmdroid.util.GeoPoint
import kotlin.math.floor

internal data class AssignedBlockGeometry(
    val block: UtmUtil.AssignedBlock,
    val corners: List<GeoPoint>,
    val quadrantCorners: List<List<GeoPoint>>,
    val quadrantCenters: List<GeoPoint>
)

internal object AssignedRouteGeometry {
    fun fromCodes(codes: Set<String>): List<AssignedBlockGeometry> {
        require(codes.isNotEmpty()) { "Voeg eerst minstens één UTM-hok toe in Instellingen." }

        return codes.sorted().map { code ->
            val block = UtmUtil.parseAssignedBlock(code)
                ?: throw IllegalArgumentException("Ongeldige MGRS-hokcode: $code")
            val mgrs = MGRS.parse(block.code)
            require(mgrs.accuracy() == 2) {
                "MGRS-code ${block.code} moet een hok van 1 km × 1 km aangeven."
            }
            val utm = mgrs.toUTM()
            val west = floor(utm.easting / 1000.0) * 1000.0
            val south = floor(utm.northing / 1000.0) * 1000.0
            fun point(easting: Double, northing: Double): GeoPoint {
                val location = UTM(block.zone, block.hemisphere, easting, northing).toPoint()
                return GeoPoint(location.latitude, location.longitude)
            }

            AssignedBlockGeometry(
                block = block,
                corners = listOf(
                    point(west, south),
                    point(west + 1000.0, south),
                    point(west + 1000.0, south + 1000.0),
                    point(west, south + 1000.0)
                ),
                quadrantCorners = listOf(
                    listOf(
                        point(west, south + 500.0),
                        point(west + 500.0, south + 500.0),
                        point(west + 500.0, south + 1000.0),
                        point(west, south + 1000.0)
                    ),
                    listOf(
                        point(west + 500.0, south + 500.0),
                        point(west + 1000.0, south + 500.0),
                        point(west + 1000.0, south + 1000.0),
                        point(west + 500.0, south + 1000.0)
                    ),
                    listOf(
                        point(west, south),
                        point(west + 500.0, south),
                        point(west + 500.0, south + 500.0),
                        point(west, south + 500.0)
                    ),
                    listOf(
                        point(west + 500.0, south),
                        point(west + 1000.0, south),
                        point(west + 1000.0, south + 500.0),
                        point(west + 500.0, south + 500.0)
                    )
                ),
                quadrantCenters = listOf(
                    point(west + 250.0, south + 750.0),
                    point(west + 750.0, south + 750.0),
                    point(west + 250.0, south + 250.0),
                    point(west + 750.0, south + 250.0)
                )
            )
        }.distinctBy { it.block.code }
    }
}
