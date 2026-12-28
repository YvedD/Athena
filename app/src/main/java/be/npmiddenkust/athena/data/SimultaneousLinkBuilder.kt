package be.npmiddenkust.athena.data

import android.location.Location
import java.util.UUID

data class SimultaneousNode(
    val id: String,
    val latitude: Double,
    val longitude: Double
)

data class ComputedSimultaneousEdge(
    val fromId: String,
    val toId: String,
    val fromLatitude: Double,
    val fromLongitude: Double,
    val toLatitude: Double,
    val toLongitude: Double,
    val distanceMeters: Double
)

object SimultaneousLinkBuilder {

    /**
     * Berekent deterministisch de Minimum Spanning Tree (Kruskal) tussen alle geldige
     * simultane waarnemingen zodat uitsluitend elk dichtstbijzijnd exemplaar afzonderlijk
     * verbonden wordt ($N - 1$ kortste verbindingen, zonder spinnenweb).
     */
    fun computeNearestEdges(nodes: List<SimultaneousNode>): List<ComputedSimultaneousEdge> {
        val validNodes = nodes
            .filter { node ->
                node.id.isNotBlank() && isValidCoordinate(node.latitude, node.longitude)
            }
            .distinctBy { it.id }

        if (validNodes.size < 2) {
            return emptyList()
        }

        val count = validNodes.size
        val candidateEdges = ArrayList<CandidateEdge>(count * (count - 1) / 2)
        val distanceBuffer = FloatArray(1)

        for (i in 0 until count) {
            val a = validNodes[i]
            for (j in (i + 1) until count) {
                val b = validNodes[j]
                Location.distanceBetween(
                    a.latitude,
                    a.longitude,
                    b.latitude,
                    b.longitude,
                    distanceBuffer
                )
                val distMeters = distanceBuffer[0].toDouble()
                    .takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                val (fromIndex, toIndex, fromNode, toNode) = if (a.id <= b.id) {
                    OrderedPair(i, j, a, b)
                } else {
                    OrderedPair(j, i, b, a)
                }
                candidateEdges.add(
                    CandidateEdge(
                        fromIndex = fromIndex,
                        toIndex = toIndex,
                        fromNode = fromNode,
                        toNode = toNode,
                        distanceMeters = distMeters
                    )
                )
            }
        }

        candidateEdges.sortWith(
            compareBy<CandidateEdge>(
                { it.distanceMeters },
                { it.fromNode.id },
                { it.toNode.id }
            )
        )

        val parent = IntArray(count) { it }
        val rank = IntArray(count)

        fun find(x: Int): Int {
            var root = x
            while (parent[root] != root) {
                root = parent[root]
            }
            var cur = x
            while (parent[cur] != root) {
                val next = parent[cur]
                parent[cur] = root
                cur = next
            }
            return root
        }

        fun union(a: Int, b: Int): Boolean {
            val rootA = find(a)
            val rootB = find(b)
            if (rootA == rootB) return false
            when {
                rank[rootA] < rank[rootB] -> parent[rootA] = rootB
                rank[rootA] > rank[rootB] -> parent[rootB] = rootA
                else -> {
                    parent[rootB] = rootA
                    rank[rootA]++
                }
            }
            return true
        }

        val edges = ArrayList<ComputedSimultaneousEdge>(count - 1)
        for (candidate in candidateEdges) {
            if (union(candidate.fromIndex, candidate.toIndex)) {
                edges.add(
                    ComputedSimultaneousEdge(
                        fromId = candidate.fromNode.id,
                        toId = candidate.toNode.id,
                        fromLatitude = candidate.fromNode.latitude,
                        fromLongitude = candidate.fromNode.longitude,
                        toLatitude = candidate.toNode.latitude,
                        toLongitude = candidate.toNode.longitude,
                        distanceMeters = candidate.distanceMeters
                    )
                )
                if (edges.size == count - 1) {
                    break
                }
            }
        }
        return edges
    }

    /**
     * Bouwt Room-entiteiten voor alle kortste onderlinge simultane pijlen binnen één groep.
     */
    fun buildEntities(
        groupId: String,
        visitId: String?,
        observations: List<ObservationEntity>,
        createdAtMillis: Long = System.currentTimeMillis()
    ): List<SimultaneousLinkEntity> {
        if (groupId.isBlank()) return emptyList()
        val nodes = observations
            .filter { it.hasCoordinates && it.id.isNotBlank() && isValidCoordinate(it.latitude, it.longitude) }
            .map { obs -> SimultaneousNode(obs.id, obs.latitude, obs.longitude) }
        val edges = computeNearestEdges(nodes)
        if (edges.isEmpty()) return emptyList()

        val resolvedVisitId = visitId?.takeIf(String::isNotBlank)
            ?: observations.firstNotNullOfOrNull { it.visitId?.takeIf(String::isNotBlank) }

        return edges.map { edge ->
            SimultaneousLinkEntity().apply {
                id = UUID.randomUUID().toString()
                simultaneousGroupId = groupId
                this.visitId = resolvedVisitId
                fromObservationId = edge.fromId
                toObservationId = edge.toId
                fromLatitude = edge.fromLatitude
                fromLongitude = edge.fromLongitude
                toLatitude = edge.toLatitude
                toLongitude = edge.toLongitude
                distanceMeters = edge.distanceMeters
                linkStyle = SimultaneousLinkEntity.STYLE_GREEN_DASHED_ARROW
                this.createdAtMillis = createdAtMillis
            }
        }
    }

    private fun isValidCoordinate(latitude: Double, longitude: Double): Boolean =
        latitude.isFinite() &&
            longitude.isFinite() &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0

    private data class OrderedPair(
        val fromIndex: Int,
        val toIndex: Int,
        val fromNode: SimultaneousNode,
        val toNode: SimultaneousNode
    )

    private data class CandidateEdge(
        val fromIndex: Int,
        val toIndex: Int,
        val fromNode: SimultaneousNode,
        val toNode: SimultaneousNode,
        val distanceMeters: Double
    )
}
