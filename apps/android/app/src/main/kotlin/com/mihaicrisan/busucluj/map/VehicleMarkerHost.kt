package com.mihaicrisan.busucluj.map

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.map.cluster.ClusterItem
import com.mihaicrisan.busucluj.map.cluster.ClusterNode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

const val GLIDE_MILLIS = 300
private const val CLUSTER_APPEAR_MILLIS = 260
private const val CLUSTER_DISAPPEAR_MILLIS = 220
private const val CLUSTER_ENTRY_SCALE = 0.5f

/** A live vehicle as the (map-agnostic) cluster engine sees it. */
data class VehicleItem(val vehicle: Vehicle) : ClusterItem {
    override val id: String get() = vehicle.id
    override val lat: Double get() = vehicle.latitude
    override val lon: Double get() = vehicle.longitude
}

private val ClusterNode<VehicleItem>.coordinate: Coordinate
    get() = when (this) {
        is ClusterNode.Solo -> Coordinate(item.lat, item.lon)
        is ClusterNode.Cluster -> Coordinate(lat, lon)
    }

/**
 * One thing on the map: a solo bus dot or a cluster bubble. Its position is never
 * bound straight to the data — it is always the interpolation between where the
 * marker was and where it is going, driven by [travel]. Reading [position] inside
 * composition is what turns a data tick into a 300 ms glide.
 */
@Stable
class VehicleMarker internal constructor(
    val id: String,
    val isCluster: Boolean,
    spawn: Coordinate,
) {
    var vehicle by mutableStateOf<Vehicle?>(null)
        internal set
    var members by mutableStateOf<List<Vehicle>>(emptyList())
        internal set

    private var origin by mutableStateOf(spawn)
    private var destination by mutableStateOf(spawn)
    private val travel = Animatable(1f)

    internal val alpha = Animatable(if (isCluster) 0f else 1f)
    internal val scale = Animatable(if (isCluster) CLUSTER_ENTRY_SCALE else 1f)
    internal var exit: Job? = null

    val position: Coordinate get() = lerp(origin, destination, travel.value)

    val opacity: Float get() = alpha.value

    val bubbleScale: Float get() = scale.value

    internal suspend fun glideTo(target: Coordinate) {
        if (target == destination && !travel.isRunning) return
        origin = position
        destination = target
        travel.snapTo(0f)
        travel.animateTo(1f, tween(GLIDE_MILLIS))
    }

    internal suspend fun playEntrance() {
        if (isCluster) {
            alpha.animateTo(1f, tween(CLUSTER_APPEAR_MILLIS))
        } else {
            alpha.snapTo(0f)
            alpha.animateTo(1f, tween(GLIDE_MILLIS))
        }
    }

    internal suspend fun popIn() {
        scale.animateTo(1f, tween(CLUSTER_APPEAR_MILLIS))
    }

    internal suspend fun playExit() {
        val duration = if (isCluster) CLUSTER_DISAPPEAR_MILLIS else GLIDE_MILLIS
        alpha.animateTo(0f, tween(duration))
    }

    internal suspend fun playShrink() {
        scale.animateTo(CLUSTER_ENTRY_SCALE, tween(CLUSTER_DISAPPEAR_MILLIS))
    }

    internal suspend fun cancelExit() {
        alpha.animateTo(1f, tween(CLUSTER_DISAPPEAR_MILLIS))
    }
}

/**
 * Keeps what is drawn in step with what the cluster engine emits, the way iOS's
 * `Coordinator.apply` does: markers that survive a tick move, a dot swallowed by
 * a cluster slides into that cluster's centroid while fading, a dot breaking off
 * one is born at the bubble it left and slides out, and bubbles pop in and out.
 * Nothing is ever removed and re-added in place — that is what would make the
 * map flicker instead of flow.
 */
@Stable
class VehicleMarkerHost(private val scope: CoroutineScope) {
    private val markersById = mutableStateMapOf<String, VehicleMarker>()

    /** Which marker each vehicle belonged to last tick — the spawn point for a
     *  dot that has just broken out of a cluster. */
    private var ownerOfVehicle: Map<String, String> = emptyMap()

    val markers: List<VehicleMarker> get() = markersById.values.toList()

    fun apply(nodes: List<ClusterNode<VehicleItem>>) {
        val destinations = HashMap<String, Coordinate>()
        val owners = HashMap<String, String>()
        nodes.forEach { node ->
            val where = node.coordinate
            when (node) {
                is ClusterNode.Solo -> {
                    destinations[node.item.id] = where
                    owners[node.item.id] = node.id
                }
                is ClusterNode.Cluster -> node.members.forEach {
                    destinations[it.id] = where
                    owners[it.id] = node.id
                }
            }
        }

        val present = HashSet<String>(nodes.size)
        nodes.forEach { node ->
            present += node.id
            val existing = markersById[node.id]
            if (existing != null) reuse(existing, node) else spawn(node)
        }

        markersById.keys.filterNot { it in present }.forEach { id ->
            retire(markersById.getValue(id), destinations)
        }

        ownerOfVehicle = owners
    }

    private fun reuse(marker: VehicleMarker, node: ClusterNode<VehicleItem>) {
        marker.bind(node)
        val wasLeaving = marker.exit != null
        marker.exit?.cancel()
        marker.exit = null
        if (wasLeaving) {
            scope.launch { marker.cancelExit() }
            if (marker.isCluster) scope.launch { marker.popIn() }
        }
        scope.launch { marker.glideTo(node.coordinate) }
    }

    private fun spawn(node: ClusterNode<VehicleItem>) {
        val landing = node.coordinate
        val marker = VehicleMarker(node.id, node is ClusterNode.Cluster, spawnPoint(node, landing))
        marker.bind(node)
        markersById[node.id] = marker
        scope.launch { marker.playEntrance() }
        if (marker.isCluster) scope.launch { marker.popIn() }
        scope.launch { marker.glideTo(landing) }
    }

    /** A solo that just left a cluster starts life where that bubble sits, so it
     *  slides out of it; everything else simply appears where it belongs. */
    private fun spawnPoint(node: ClusterNode<VehicleItem>, landing: Coordinate): Coordinate {
        if (node !is ClusterNode.Solo) return landing
        val previous = ownerOfVehicle[node.item.id] ?: return landing
        return markersById[previous]?.takeIf { it.isCluster }?.position ?: landing
    }

    private fun retire(marker: VehicleMarker, destinations: Map<String, Coordinate>) {
        if (marker.exit != null) return
        val merged = marker.vehicle?.id?.let { destinations[it] }
        if (merged != null) scope.launch { marker.glideTo(merged) }
        if (marker.isCluster) scope.launch { marker.playShrink() }
        marker.exit = scope.launch {
            marker.playExit()
            if (markersById[marker.id] === marker) markersById.remove(marker.id)
        }
    }

    fun clear() {
        markersById.values.forEach { it.exit?.cancel() }
        markersById.clear()
        ownerOfVehicle = emptyMap()
    }
}

private fun VehicleMarker.bind(node: ClusterNode<VehicleItem>) {
    when (node) {
        is ClusterNode.Solo -> vehicle = node.item.vehicle
        is ClusterNode.Cluster -> members = node.members.map { it.vehicle }
    }
}
