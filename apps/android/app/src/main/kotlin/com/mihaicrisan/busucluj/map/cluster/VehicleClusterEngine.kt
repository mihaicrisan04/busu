package com.mihaicrisan.busucluj.map.cluster

import kotlin.math.log2

/** Anything the map draws as a dot. Kept minimal so the engine stays map-SDK free. */
interface ClusterItem {
    val id: String
    val lat: Double
    val lon: Double
}

data class ScreenPoint(val x: Double, val y: Double)

/** Screen-space rect in the same units the [Projection] emits (dp). */
data class ScreenRect(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
) {
    val width: Double get() = right - left
    val height: Double get() = bottom - top

    fun grownBy(fraction: Double) = ScreenRect(
        left = left - width * fraction,
        top = top - height * fraction,
        right = right + width * fraction,
        bottom = bottom + height * fraction,
    )

    operator fun contains(point: ScreenPoint) =
        point.x >= left && point.x < right && point.y >= top && point.y < bottom
}

/** Projects a coordinate to screen units, or null when it cannot appear under this camera. */
fun interface Projection {
    fun toScreen(lat: Double, lon: Double): ScreenPoint?
}

/**
 * One thing the map draws: either a lone item or a grouped cluster. [id] is stable
 * across ticks — a solo keeps its item id, a cluster keeps the id of its lowest-id
 * member — so the renderer can diff and move/animate instead of churning.
 */
sealed interface ClusterNode<T : ClusterItem> {
    val id: String

    data class Solo<T : ClusterItem>(val item: T) : ClusterNode<T> {
        override val id: String get() = "v-${item.id}"
    }

    data class Cluster<T : ClusterItem>(
        override val id: String,
        val lat: Double,
        val lon: Double,
        val members: List<T>,
    ) : ClusterNode<T>
}

/**
 * Pure, view-free clustering (the canonical Google-Maps-Utils
 * `NonHierarchicalDistanceBasedAlgorithm`, in [ScreenClustering]): walk items in a fixed order and, for each
 * one not yet taken, start a cluster and absorb every other item within [clusterRadius]
 * *screen units*. Because the radius is screen-space, the same patch of screen always
 * groups the same way — dense areas collapse when zoomed out and resolve when zoomed in.
 * Unlike a grid, cluster seeds always end up more than a radius apart, so bubbles never
 * pile on top of each other.
 */
class VehicleClusterEngine(
    /** Merge distance in screen units zoomed out: ~a couple of dot-widths, so
     *  markers that would visually touch collapse. */
    private val clusterRadius: Double = 76.0,
    /** Merge distance right at the solo cut-off: about one dot-width, so buses that
     *  only nearly touch stop merging on the way in. */
    private val streetClusterRadius: Double = 44.0,
    /** Zoom levels above the cut-off over which the radius tapers from
     *  [clusterRadius] down to [streetClusterRadius]. */
    private val radiusTaperZoomLevels: Double = 2.0,
    /** How far past the viewport we still render, as a fraction of it on each edge
     *  (0.5 → a viewport-and-a-half). Keeps clusters stable across small pans. */
    private val cullMargin: Double = 0.5,
    /** Ground metres per screen unit below which nothing clusters: at street level
     *  every bus reads on its own. */
    val soloBelowMetersPerUnit: Double = SOLO_BELOW_METERS_PER_UNIT,
) {
    /**
     * @param viewport the visible screen rect.
     * @param selectedId an item that must stay a solo dot — pulled out of clustering
     *   entirely, and kept even when it would otherwise cull, so the selected bus is
     *   never hidden inside a bubble.
     * @param metersPerUnit ground metres per screen unit under the current camera;
     *   below [soloBelowMetersPerUnit] every visible item comes back solo.
     */
    fun <T : ClusterItem> clusterItems(
        items: List<T>,
        projection: Projection,
        viewport: ScreenRect,
        selectedId: String? = null,
        metersPerUnit: Double? = null,
    ): List<ClusterNode<T>> {
        if (clusterRadius <= 0 || viewport.width <= 0 || viewport.height <= 0) {
            return items.map { ClusterNode.Solo(it) }
        }

        val visible = viewport.grownBy(cullMargin)
        val selected = selectedId?.let { id -> items.firstOrNull { it.id == id } }
        // deterministic (id) order, so the same seeds win every tick and cluster
        // identity stays put — no flicker
        val points = items
            .asSequence()
            .filter { it.id != selectedId }
            .sortedBy { it.id }
            .mapNotNull { item -> projection.toScreen(item.lat, item.lon)?.let { item to it } }
            .filter { (_, point) -> point in visible }
            .toList()

        if (metersPerUnit != null && isSolo(metersPerUnit)) {
            return points.map { ClusterNode.Solo(it.first) } +
                listOfNotNull(selected?.let { ClusterNode.Solo(it) })
        }

        val radius = metersPerUnit?.let(::mergeRadius) ?: clusterRadius
        val nodes = ScreenClustering.groups(points, radius).map { members ->
            if (members.size == 1) {
                ClusterNode.Solo(members[0])
            } else {
                // members are already in id order; the lowest is unique across
                // clusters, since each item joins exactly one
                val (lat, lon) = ScreenClustering.centroid(members)
                ClusterNode.Cluster("c-${members[0].id}", lat, lon, members)
            }
        }.toMutableList()

        if (selected != null) nodes += ClusterNode.Solo(selected)
        return nodes
    }

    /** Zoomed in far enough that every item is its own marker. */
    fun isSolo(metersPerUnit: Double) = metersPerUnit < soloBelowMetersPerUnit

    /** The screen-unit merge distance at a zoom: [clusterRadius] zoomed out, easing
     *  down to [streetClusterRadius] as the map nears the solo cut-off. */
    fun mergeRadius(metersPerUnit: Double): Double {
        val levelsOut = log2(metersPerUnit / soloBelowMetersPerUnit)
        val progress = (levelsOut / radiusTaperZoomLevels).coerceIn(0.0, 1.0)
        return streetClusterRadius + (clusterRadius - streetClusterRadius) * progress
    }

    companion object {
        /** The shipping solo cut-off: ~370 m across a 411dp phone, a little wider
         *  than iOS's 0.8 m/pt (Mihai picked it on device, 2026-10-31). */
        const val SOLO_BELOW_METERS_PER_UNIT = 0.9
    }
}
