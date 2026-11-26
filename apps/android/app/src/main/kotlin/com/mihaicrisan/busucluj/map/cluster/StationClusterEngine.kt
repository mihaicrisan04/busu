package com.mihaicrisan.busucluj.map.cluster

/**
 * Groups stations whose markers would touch on screen, the way the bus layer
 * does, and lets every station stand alone past the same zoom as the buses. A
 * group's id names every member, so a group that gains or loses a station is a
 * new marker rather than a stale one. Twin of iOS `StationClusterEngine`.
 */
class StationClusterEngine(
    /** Ground metres per screen unit below which every station is its own marker:
     *  the bus engine's cut-off, so both layers resolve together. */
    private val soloBelowMetersPerUnit: Double,
    /** Merge distance in screen units: about a marker and a half, so stations that
     *  would overlap become one. */
    private val clusterRadius: Double = 26.0,
) {
    /**
     * @param stations the stations already culled to the area around the view.
     * @param keepingSolo a station that never joins a group: the one open.
     */
    fun <T : ClusterItem> items(
        stations: List<T>,
        projection: Projection,
        metersPerUnit: Double,
        keepingSolo: String? = null,
    ): List<ClusterNode<T>> {
        if (metersPerUnit < soloBelowMetersPerUnit) return stations.map { ClusterNode.Solo(it) }
        val points = stations
            .filter { it.id != keepingSolo }
            .sortedBy { it.id.toIntOrNull() ?: Int.MAX_VALUE }
            .mapNotNull { station -> projection.toScreen(station.lat, station.lon)?.let { station to it } }
        val nodes: MutableList<ClusterNode<T>> = ScreenClustering.groups(points, clusterRadius).map { members ->
            if (members.size == 1) {
                ClusterNode.Solo(members[0])
            } else {
                val (lat, lon) = ScreenClustering.centroid(members)
                ClusterNode.Cluster("sc-" + members.joinToString("-") { it.id }, lat, lon, members)
            }
        }.toMutableList()
        stations.firstOrNull { it.id == keepingSolo }?.let { nodes += ClusterNode.Solo(it) }
        return nodes
    }
}
