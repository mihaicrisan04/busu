package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.decodePolyline
import com.mihaicrisan.busucluj.data.convex.dto.encodePolyline
import com.mihaicrisan.busucluj.data.model.Coordinate
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The cases the backend encodes and iOS decodes too. */
class EncodedPolylineTest {
    @Serializable
    private data class Valid(val name: String, val points: List<List<Double>>, val polyline: String)

    @Serializable
    private data class Malformed(val name: String, val polyline: String)

    @Serializable
    private data class Fixtures(val valid: List<Valid>, val malformed: List<Malformed>)

    private val fixtures = generateSequence(File("").absoluteFile) { it.parentFile }
        .map { File(it, "packages/backend/convex/fixtures/polylines.json") }
        .first { it.exists() }
        .let { Json.decodeFromString<Fixtures>(it.readText()) }

    @Test
    fun `whole lines come back exactly`() {
        fixtures.valid.forEach { case ->
            assertEquals(case.name, case.points.map { (lat, lon) -> Coordinate(lat, lon) }, decodePolyline(case.polyline))
        }
    }

    @Test
    fun `whole lines encode as the backend encodes them`() {
        fixtures.valid.forEach { case ->
            assertEquals(case.name, case.polyline, encodePolyline(case.points.map { (lat, lon) -> Coordinate(lat, lon) }))
        }
    }

    @Test
    fun `broken text gives no line at all`() {
        fixtures.malformed.forEach { assertNull(it.name, decodePolyline(it.polyline)) }
    }
}
