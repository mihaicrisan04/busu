package com.mihaicrisan.busucluj.data.convex.dto

import com.mihaicrisan.busucluj.data.model.Coordinate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

private const val PRECISION = 1e6

/** The widest delta, 360 degrees, takes six characters. */
private const val MAX_SHIFT = 25

/** Text that isn't a whole polyline fails to decode, so half a line is never drawn or cached. */
object PolylineSerializer : KSerializer<List<Coordinate>> {
    override val descriptor = PrimitiveSerialDescriptor("EncodedPolyline", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder) =
        decodePolyline(decoder.decodeString()) ?: throw SerializationException("not a whole polyline")
    override fun serialize(encoder: Encoder, value: List<Coordinate>) = encoder.encodeString(encodePolyline(value))
}

/**
 * The backend's encoded polylines (`convex/polyline.ts`): Google's algorithm with
 * six decimals. fixtures/polylines.json holds the cases both sides pass. null when
 * [text] isn't a whole polyline.
 */
fun decodePolyline(text: String): List<Coordinate>? {
    val coordinates = ArrayList<Coordinate>(text.length / 4)
    var index = 0
    fun delta(): Int? {
        var bits = 0
        for (shift in 0..MAX_SHIFT step 5) {
            val chunk = (text.getOrNull(index++) ?: return null).code - 63
            if (chunk !in 0..63) return null
            bits = bits or ((chunk and 0x1f) shl shift)
            if (chunk < 0x20) return if (bits and 1 == 0) bits shr 1 else (bits shr 1).inv()
        }
        return null
    }
    var latitude = 0
    var longitude = 0
    while (index < text.length) {
        latitude += delta() ?: return null
        longitude += delta() ?: return null
        val coordinate = Coordinate(latitude / PRECISION, longitude / PRECISION)
        if (abs(coordinate.latitude) > 90 || abs(coordinate.longitude) > 180) return null
        coordinates += coordinate
    }
    return coordinates
}

/** The text [decodePolyline] reads back as [coordinates], for saving a line. */
fun encodePolyline(coordinates: List<Coordinate>): String = buildString {
    fun appendDelta(delta: Int) {
        var bits = if (delta < 0) (delta shl 1).inv() else delta shl 1
        while (bits >= 0x20) {
            append(Char((0x20 or (bits and 0x1f)) + 63))
            bits = bits shr 5
        }
        append(Char(bits + 63))
    }
    var latitude = 0
    var longitude = 0
    for (coordinate in coordinates) {
        val nextLatitude = (coordinate.latitude * PRECISION).roundToInt()
        val nextLongitude = (coordinate.longitude * PRECISION).roundToInt()
        appendDelta(nextLatitude - latitude)
        appendDelta(nextLongitude - longitude)
        latitude = nextLatitude
        longitude = nextLongitude
    }
}
