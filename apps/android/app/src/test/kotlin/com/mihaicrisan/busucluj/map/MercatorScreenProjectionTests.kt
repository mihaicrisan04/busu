package com.mihaicrisan.busucluj.map

import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.map.cluster.ClusterItem
import com.mihaicrisan.busucluj.map.cluster.ClusterNode
import com.mihaicrisan.busucluj.map.cluster.ScreenRect
import com.mihaicrisan.busucluj.map.cluster.VehicleClusterEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

class MercatorScreenProjectionTests {
    private val viewport = ScreenRect(0.0, 0.0, 400.0, 800.0)
    private val calibration = ScreenRect(100.0, 400.0, 300.0, 600.0)

    private fun ground(
        x: Double,
        y: Double,
        bearing: Double = 0.0,
        perspective: Double = 0.0,
        longitude: Double = 23.6,
    ): Coordinate {
        val u = (x - 200.0) / 400
        val v = (y - 400.0) / 400
        val w = 1.0 + perspective * v
        val radians = Math.toRadians(bearing)
        val east = (u * cos(radians) - v * sin(radians)) / w * 0.0001
        val south = (u * sin(radians) + v * cos(radians)) / w * 0.0001
        val lat = Math.toDegrees(2 * atan(exp((0.5 - mercatorY(46.77) - south) * 2 * PI)) - PI / 2)
        val lon = (longitude + east * 360 + 540) % 360 - 180
        return Coordinate(lat, lon)
    }

    private fun projection(bearing: Double = 0.0, perspective: Double = 0.0, longitude: Double = 23.6) =
        requireNotNull(MercatorScreenProjection.fromGroundCorners(
            listOf(
                ground(calibration.left, calibration.top, bearing, perspective, longitude),
                ground(calibration.right, calibration.top, bearing, perspective, longitude),
                ground(calibration.right, calibration.bottom, bearing, perspective, longitude),
                ground(calibration.left, calibration.bottom, bearing, perspective, longitude),
            ),
            calibration,
        ))

    @Test
    fun `projection extrapolates true screen positions on every side of the viewport`() {
        val projection = projection()
        for (x in listOf(-800.0, -100.0, 0.0, 200.0, 400.0, 550.0, 1600.0)) {
            for (y in listOf(-600.0, 0.0, 400.0, 800.0, 1000.0, 2000.0)) {
                val coordinate = ground(x, y)
                val actual = requireNotNull(projection.toScreen(coordinate.latitude, coordinate.longitude))
                assertEquals(x, actual.x, 0.0001)
                assertEquals(y, actual.y, 0.0001)
            }
        }
    }

    @Test
    fun `bearing and perspective preserve screen distances and the offscreen buffer`() {
        for (bearing in listOf(0.0, 37.0, 90.0, 180.0, 270.0)) {
            for (perspective in listOf(0.0, 0.2, 0.7)) {
                val projection = projection(bearing, perspective)
                for ((x, y) in listOf(-80.0 to -100.0, 20.0 to 30.0, 200.0 to 400.0, 500.0 to 900.0)) {
                    val coordinate = ground(x, y, bearing, perspective)
                    val actual = requireNotNull(projection.toScreen(coordinate.latitude, coordinate.longitude))
                    assertEquals("x at $bearing / $perspective", x, actual.x, 0.0001)
                    assertEquals("y at $bearing / $perspective", y, actual.y, 0.0001)
                }
            }
        }
    }

    @Test
    fun `crossing the antimeridian keeps nearby coordinates nearby`() {
        val projection = projection(longitude = 179.999)
        for (x in listOf(-100.0, 200.0, 500.0)) {
            val coordinate = ground(x, 400.0, longitude = 179.999)
            val actual = requireNotNull(projection.toScreen(coordinate.latitude, coordinate.longitude))
            assertEquals(x, actual.x, 0.0001)
        }
    }

    @Test
    fun `unwrapped SDK longitudes use the nearest world copy`() {
        val corners = listOf(
            ground(calibration.left, calibration.top), ground(calibration.right, calibration.top),
            ground(calibration.right, calibration.bottom), ground(calibration.left, calibration.bottom),
        ).map { it.copy(longitude = it.longitude + 1080.0) }
        val projection = requireNotNull(MercatorScreenProjection.fromGroundCorners(corners, calibration))
        val coordinate = ground(220.0, 450.0)
        val point = requireNotNull(projection.toScreen(coordinate.latitude, coordinate.longitude))
        assertEquals(220.0, point.x, 0.0001)
        assertEquals(450.0, point.y, 0.0001)
    }

    private data class Bus(override val id: String, val coordinate: Coordinate) : ClusterItem {
        override val lat get() = coordinate.latitude
        override val lon get() = coordinate.longitude
    }

    @Test
    fun `actual cluster seam keeps buffered buses and drops distant buses while selection stays solo`() {
        val engine = VehicleClusterEngine()
        val projection = projection(bearing = 37.0, perspective = 0.2)
        fun bus(id: String, x: Double, y: Double) = Bus(id, ground(x, y, 37.0, 0.2))
        val items = listOf(
            bus("visible", 200.0, 400.0), bus("same-stop", 201.0, 401.0),
            bus("left-buffer", -100.0, 400.0), bus("bottom-buffer", 200.0, 1000.0),
            bus("far-left", -500.0, 400.0), bus("far-right", 900.0, 400.0),
            bus("far-top", 200.0, -600.0), bus("far-bottom", 200.0, 1600.0),
            bus("selected", 2000.0, 400.0),
        )
        val solo = engine.clusterItems(items, projection, viewport, "selected", metersPerUnit = VehicleClusterEngine.SOLO_BELOW_METERS_PER_UNIT - 0.01)
        assertEquals(setOf("v-visible", "v-same-stop", "v-left-buffer", "v-bottom-buffer", "v-selected"), solo.map { it.id }.toSet())
        assertTrue(solo.all { it is ClusterNode.Solo })
        val clustered = engine.clusterItems(items, projection, viewport, "selected", metersPerUnit = VehicleClusterEngine.SOLO_BELOW_METERS_PER_UNIT + 0.01)
        assertTrue(clustered.any { it is ClusterNode.Cluster && it.members.map { item -> item.id }.toSet() == setOf("visible", "same-stop") })
        assertTrue(clustered.any { it.id == "v-selected" && it is ClusterNode.Solo })
        assertEquals(clustered, engine.clusterItems(items.reversed(), projection, viewport, "selected", metersPerUnit = VehicleClusterEngine.SOLO_BELOW_METERS_PER_UNIT + 0.01))
    }

    @Test
    fun `degenerate and nonfinite calibration does not produce a misleading projection`() {
        assertNull(MercatorScreenProjection.fromGroundCorners(emptyList(), calibration))
        assertNull(MercatorScreenProjection.fromGroundCorners(List(3) { Coordinate(46.77, 23.6) }, calibration))
        assertNull(MercatorScreenProjection.fromGroundCorners(List(4) { Coordinate(46.77, 23.6) }, calibration))
        assertNull(MercatorScreenProjection.fromGroundCorners(List(4) { Coordinate(Double.NaN, 23.6) }, calibration))
        assertNull(MercatorScreenProjection.fromGroundCorners(List(4) { ground(it * 20.0, 400.0) }, calibration))
    }

    @Test
    fun `points behind the camera cannot wrap back into the cull rectangle`() {
        val projection = projection(perspective = 0.7)
        val behind = ground(200.0, -400.0, perspective = 0.7)
        val actual = projection.toScreen(behind.latitude, behind.longitude)
        assertNull(actual)
    }
}
