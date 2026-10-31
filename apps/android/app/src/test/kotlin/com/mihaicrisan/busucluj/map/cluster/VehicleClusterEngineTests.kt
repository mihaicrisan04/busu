package com.mihaicrisan.busucluj.map.cluster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

private const val ORIGIN_LAT = 46.77
private const val ORIGIN_LON = 23.59
private const val SCALE = 1000.0

private data class Dot(
    override val id: String,
    override val lat: Double,
    override val lon: Double,
) : ClusterItem

/** Builds a dot that lands on exactly ([x], [y]) under [projection]. */
private fun dot(id: String, x: Double, y: Double) =
    Dot(id, ORIGIN_LAT - y / SCALE, ORIGIN_LON + x / SCALE)

private val projection = Projection { lat, lon ->
    ScreenPoint((lon - ORIGIN_LON) * SCALE, (ORIGIN_LAT - lat) * SCALE)
}

private const val METERS_PER_DEGREE = 111_320.0
private val metersPerLonDegree = METERS_PER_DEGREE * cos(Math.toRadians(ORIGIN_LAT))

/** A bus [east] and [north] metres off the origin. */
private fun bus(id: String, east: Double = 0.0, north: Double = 0.0) =
    Dot(id, ORIGIN_LAT + north / METERS_PER_DEGREE, ORIGIN_LON + east / metersPerLonDegree)

/** A camera showing [metersPerUnit] of ground per dp, origin mid-screen. */
private fun groundProjection(metersPerUnit: Double) = Projection { lat, lon ->
    ScreenPoint(
        200.0 + (lon - ORIGIN_LON) * metersPerLonDegree / metersPerUnit,
        400.0 + (ORIGIN_LAT - lat) * METERS_PER_DEGREE / metersPerUnit,
    )
}

class VehicleClusterEngineTests {
    private val engine = VehicleClusterEngine()
    private val viewport = ScreenRect(0.0, 0.0, 400.0, 800.0)

    private fun cluster(items: List<Dot>, selectedId: String? = null) =
        engine.clusterItems(items, projection, viewport, selectedId)

    private fun ids(items: List<Dot>, selectedId: String? = null) =
        cluster(items, selectedId).map { it.id }

    /** Lays [items] out on the 400 dp wide viewport showing [metersAcross] of ground. */
    private fun groundIds(
        items: List<Dot>,
        metersAcross: Double,
        engine: VehicleClusterEngine = this.engine,
    ): List<String> {
        val metersPerUnit = metersAcross / viewport.width
        return engine.clusterItems(items, groundProjection(metersPerUnit), viewport, metersPerUnit = metersPerUnit)
            .map { it.id }
    }

    private fun memberIds(node: ClusterNode<Dot>) =
        (node as ClusterNode.Cluster).members.map { it.id }

    @Test
    fun emptyInputProducesNothing() {
        assertEquals(emptyList<ClusterNode<Dot>>(), cluster(emptyList()))
    }

    @Test
    fun absorbsNearbyItems() {
        val nodes = cluster(listOf(dot("a", 100.0, 100.0), dot("b", 140.0, 140.0)))
        assertEquals(listOf("c-a"), nodes.map { it.id })
        assertEquals(listOf("a", "b"), memberIds(nodes[0]))
    }

    @Test
    fun leavesDistantItemsAlone() {
        assertEquals(
            listOf("v-a", "v-b"),
            ids(listOf(dot("a", 100.0, 100.0), dot("b", 300.0, 300.0))),
        )
    }

    @Test
    fun radiusBoundary() {
        assertEquals(
            listOf("c-a"),
            ids(listOf(dot("a", 100.0, 100.0), dot("b", 175.9, 100.0))),
        )
        assertEquals(
            listOf("v-a", "v-b"),
            ids(listOf(dot("a", 100.0, 100.0), dot("b", 176.1, 100.0))),
        )
    }

    @Test
    fun clusterKeepsLowestMemberId() {
        val nodes = cluster(
            listOf(dot("c", 100.0, 100.0), dot("a", 110.0, 110.0), dot("b", 120.0, 120.0)),
        )
        assertEquals(listOf("c-a"), nodes.map { it.id })
        assertEquals(listOf("a", "b", "c"), memberIds(nodes[0]))
    }

    @Test
    fun clusterIdSurvivesMovementAcrossTicks() {
        val tick1 = cluster(listOf(dot("a", 100.0, 100.0), dot("b", 130.0, 130.0)))
        val tick2 = cluster(listOf(dot("a", 104.0, 97.0), dot("b", 128.0, 133.0)))
        assertEquals(tick1.map { it.id }, tick2.map { it.id })

        // a newcomer with a higher id joins without renaming the cluster
        val tick3 = cluster(
            listOf(dot("a", 104.0, 97.0), dot("b", 128.0, 133.0), dot("z", 120.0, 120.0)),
        )
        assertEquals(listOf("c-a"), tick3.map { it.id })
        assertEquals(listOf("a", "b", "z"), memberIds(tick3[0]))
    }

    @Test
    fun inputOrderDoesNotChangeTheLayout() {
        val items = listOf(
            dot("b", 100.0, 100.0),
            dot("d", 320.0, 400.0),
            dot("a", 130.0, 120.0),
            dot("c", 350.0, 430.0),
        )
        val expected = cluster(items.sortedBy { it.id })
        assertEquals(expected, cluster(items.reversed()))
        assertEquals(expected, cluster(items.shuffled()))
        assertEquals(listOf("c-a", "c-c"), expected.map { it.id })
    }

    @Test
    fun seedsStayMoreThanARadiusApart() {
        // b is within reach of a, c is within reach of b but not of the seed a
        val nodes = cluster(
            listOf(dot("a", 0.0, 100.0), dot("b", 70.0, 100.0), dot("c", 140.0, 100.0)),
        )
        assertEquals(listOf("c-a", "v-c"), nodes.map { it.id })
        assertEquals(listOf("a", "b"), memberIds(nodes[0]))
    }

    @Test
    fun selectedItemNeverClusters() {
        val nodes = cluster(
            listOf(dot("a", 100.0, 100.0), dot("b", 110.0, 110.0), dot("c", 120.0, 120.0)),
            selectedId = "b",
        )
        assertEquals(listOf("c-a", "v-b"), nodes.map { it.id })
        assertEquals(listOf("a", "c"), memberIds(nodes[0]))
    }

    @Test
    fun selectedItemSurvivesCulling() {
        val nodes = cluster(
            listOf(dot("a", 100.0, 100.0), dot("b", 5000.0, 5000.0)),
            selectedId = "b",
        )
        assertEquals(listOf("v-a", "v-b"), nodes.map { it.id })
    }

    @Test
    fun keepsItemsInsideTheGrownViewport() {
        // viewport is 400x800, so the cull rect spans -200..600 by -400..1200
        assertEquals(
            listOf("v-a", "v-b", "v-c"),
            ids(listOf(dot("a", 200.0, 400.0), dot("b", 500.0, 400.0), dot("c", -150.0, 1100.0))),
        )
    }

    @Test
    fun dropsItemsBeyondTheGrownViewport() {
        assertEquals(
            listOf("v-a"),
            ids(listOf(dot("a", 200.0, 400.0), dot("b", 700.0, 400.0), dot("c", 200.0, 1300.0))),
        )
    }

    @Test
    fun degenerateViewportSkipsClustering() {
        val items = listOf(dot("a", 100.0, 100.0), dot("b", 110.0, 110.0), dot("z", 9000.0, 9000.0))
        val nodes = engine.clusterItems(items, projection, ScreenRect(0.0, 0.0, 0.0, 800.0))
        assertEquals(listOf("v-a", "v-b", "v-z"), nodes.map { it.id })
    }

    @Test
    fun clusterSitsAtTheCentreOfItsMembers() {
        val nodes = cluster(listOf(dot("a", 100.0, 100.0), dot("b", 100.0, 140.0)))
        val centre = nodes[0] as ClusterNode.Cluster
        val point = requireNotNull(projection.toScreen(centre.lat, centre.lon))
        assertEquals(100.0, point.x, 1e-6)
        // averaging happens in Mercator, so the centre drifts a hair poleward
        assertEquals(120.0, point.y, 0.05)
    }

    @Test
    fun clusterRadiusIsScreenSpaceSoZoomChangesGrouping() {
        val items = listOf(dot("a", 0.0, 0.0), dot("b", 200.0, 0.0))
        val zoomedOut = Projection { lat, lon ->
            val point = requireNotNull(projection.toScreen(lat, lon))
            ScreenPoint(point.x / 4, point.y / 4)
        }
        assertEquals(listOf("v-a", "v-b"), cluster(items).map { it.id })
        assertEquals(
            listOf("c-a"),
            engine.clusterItems(items, zoomedOut, viewport).map { it.id },
        )
    }

    @Test
    fun customRadiusIsHonoured() {
        val items = listOf(dot("a", 100.0, 100.0), dot("b", 200.0, 100.0))
        assertEquals(listOf("v-a", "v-b"), cluster(items).map { it.id })
        assertEquals(
            listOf("c-a"),
            VehicleClusterEngine(clusterRadius = 150.0)
                .clusterItems(items, projection, viewport).map { it.id },
        )
    }

    @Test
    fun culledItemsNeverJoinAVisibleCluster() {
        val nodes = cluster(listOf(dot("a", 590.0, 100.0), dot("b", 630.0, 100.0)))
        assertEquals(listOf("v-a"), nodes.map { it.id })
        assertTrue(nodes[0] is ClusterNode.Solo)
    }

    @Test
    fun streetLevelKeepsEveryItemSolo() {
        val items = listOf(dot("a", 100.0, 100.0), dot("b", 100.0, 100.0), dot("s", 100.0, 100.0))
        assertEquals(
            listOf("v-a", "v-b", "v-s"),
            engine.clusterItems(items, projection, viewport, selectedId = "s", metersPerUnit = 0.2)
                .map { it.id },
        )
    }

    @Test
    fun aboveStreetLevelStillClusters() {
        val items = listOf(dot("a", 100.0, 100.0), dot("b", 100.0, 100.0))
        assertEquals(
            listOf("c-a"),
            engine.clusterItems(items, projection, viewport, metersPerUnit = 2.0).map { it.id },
        )
    }

    @Test
    fun busesAtYourStopStaySoloAtTheLocateZoom() {
        assertEquals(listOf("v-a", "v-b"), groundIds(listOf(bus("a"), bus("b", east = 40.0)), 250.0))
    }

    @Test
    fun coLocatedBusesStaySoloPastTheCutOff() {
        assertEquals(
            listOf("v-a", "v-b", "v-c"),
            groundIds(listOf(bus("a"), bus("b"), bus("c", north = 5.0)), 300.0),
        )
    }

    @Test
    fun aTerminusCollapsesZoomedOut() {
        val terminus = (0 until 10).map { bus("t$it", east = it % 5 * 8.0, north = it / 5 * 8.0) }
        assertEquals(listOf("c-t0"), groundIds(terminus, 2600.0))
    }

    @Test
    fun nearlyTouchingBusesSplitBeforeTheCutOff() {
        // ~1 m/dp: the old flat 76 dp radius merged these, the taper does not
        assertEquals(listOf("v-a", "v-b"), groundIds(listOf(bus("a"), bus("b", east = 60.0)), 400.0))
    }

    @Test
    fun aRaisedCutOffKeepsBusesSoloFurtherOut() {
        // ~1 m/dp: past the shipping cut-off, inside a raised one
        val pair = listOf(bus("a"), bus("b", east = 20.0))
        assertEquals(listOf("c-a"), groundIds(pair, 400.0))
        assertEquals(listOf("v-a", "v-b"), groundIds(pair, 400.0, VehicleClusterEngine(soloBelowMetersPerUnit = 1.2)))
    }

    @Test
    fun unprojectableItemsDoNotEnterClustersOrTheSoloTransition() {
        val items = listOf(dot("visible", 200.0, 400.0), dot("hidden", 900.0, 400.0), dot("selected", 9000.0, 400.0))
        val rejected = Projection { _, _ -> null }
        val partial = Projection { lat, lon -> projection.toScreen(lat, lon)?.takeIf { it in viewport } }
        val cutOff = VehicleClusterEngine.SOLO_BELOW_METERS_PER_UNIT
        for (metersPerUnit in listOf(cutOff - 0.01, cutOff + 0.01)) {
            assertEquals(listOf("v-visible", "v-selected"), engine.clusterItems(items, partial, viewport, "selected", metersPerUnit).map { it.id })
            assertEquals(emptyList<ClusterNode<Dot>>(), engine.clusterItems(items, rejected, viewport, metersPerUnit = metersPerUnit))
            assertEquals(listOf("v-selected"), engine.clusterItems(items, rejected, viewport, "selected", metersPerUnit).map { it.id })
        }
    }

    @Test
    fun isSoloBelowTheCutOff() {
        val cutOff = VehicleClusterEngine.SOLO_BELOW_METERS_PER_UNIT
        assertTrue(engine.isSolo(cutOff - 0.01))
        assertFalse(engine.isSolo(cutOff))
    }

    @Test
    fun radiusTapersTowardsTheCutOff() {
        val cutOff = VehicleClusterEngine.SOLO_BELOW_METERS_PER_UNIT
        assertEquals(44.0, engine.mergeRadius(cutOff), 1e-9)
        assertEquals(60.0, engine.mergeRadius(cutOff * 2), 1e-9)
        assertEquals(76.0, engine.mergeRadius(cutOff * 4), 1e-9)
        assertEquals(76.0, engine.mergeRadius(80.0), 1e-9)
        assertEquals(44.0, engine.mergeRadius(0.3), 1e-9)
    }
}
