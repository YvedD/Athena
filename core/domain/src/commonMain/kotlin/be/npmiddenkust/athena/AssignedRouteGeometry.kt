package be.npmiddenkust.athena

import kotlin.math.floor

data class AssignedBlockGeometry(
    val block: UtmUtil.AssignedBlock,
    val corners: List<GeoCoordinate>,
    val quadrantCorners: List<List<GeoCoordinate>>,
    val quadrantCenters: List<GeoCoordinate>
)

object AssignedRouteGeometry {
    fun fromCodes(codes: Set<String>): List<AssignedBlockGeometry> {
        require(codes.isNotEmpty()) { "Voeg eerst minstens één UTM-hok toe in Instellingen." }

        return codes.sorted().map { code ->
            val block = UtmUtil.parseAssignedBlock(code)
                ?: throw IllegalArgumentException("Ongeldige MGRS-hokcode: $code")
            val west = floor(block.easting / 1000.0) * 1000.0
            val south = floor(block.northing / 1000.0) * 1000.0
            fun point(easting: Double, northing: Double): GeoCoordinate =
                UtmUtil.utmToLatLon(block.zone, block.hemisphere, easting, northing)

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
