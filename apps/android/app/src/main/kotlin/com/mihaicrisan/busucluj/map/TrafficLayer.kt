package com.mihaicrisan.busucluj.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.mapbox.maps.extension.compose.MapboxMapComposable
import com.mapbox.maps.extension.compose.style.ColorValue
import com.mapbox.maps.extension.compose.style.DoubleValue
import com.mapbox.maps.extension.compose.style.StringValue
import com.mapbox.maps.extension.compose.style.layers.generated.LineCapValue
import com.mapbox.maps.extension.compose.style.layers.generated.LineJoinValue
import com.mapbox.maps.extension.compose.style.layers.generated.LineLayer
import com.mapbox.maps.extension.compose.style.layers.generated.LineLayerState
import com.mapbox.maps.extension.compose.style.sources.generated.rememberVectorSourceState
import com.mapbox.maps.extension.style.expressions.generated.Expression

/** Mapbox's live traffic over the classic style: slow roads orange, jammed ones
 *  red, free-flowing ones left as they are, as Apple Maps draws traffic on iOS. */
@Composable
@MapboxMapComposable
internal fun TrafficLayer() {
    val source = rememberVectorSourceState(sourceId = "busu-traffic") { url = StringValue(TRAFFIC_TILESET) }
    val line = remember {
        LineLayerState().apply {
            sourceLayer = StringValue("traffic")
            lineColor = ColorValue(
                Expression.match {
                    get("congestion")
                    literal("moderate")
                    color(TrafficColors.MODERATE)
                    literal("heavy")
                    color(TrafficColors.HEAVY)
                    literal("severe")
                    color(TrafficColors.SEVERE)
                    color(android.graphics.Color.TRANSPARENT)
                },
            )
            lineWidth = DoubleValue(
                Expression.interpolate {
                    exponential { literal(1.5) }
                    zoom()
                    stop {
                        literal(11.0)
                        literal(1.5)
                    }
                    stop {
                        literal(14.0)
                        literal(3.0)
                    }
                    stop {
                        literal(18.0)
                        literal(8.0)
                    }
                },
            )
            lineCap = LineCapValue.ROUND
            lineJoin = LineJoinValue.ROUND
        }
    }
    LineLayer(sourceState = source, layerId = "busu-traffic-layer", lineLayerState = line)
}

/** Apple's system orange and red, so traffic reads the same on both apps. */
private object TrafficColors {
    const val MODERATE = 0xFFFF9500.toInt()
    const val HEAVY = 0xFFFF3B30.toInt()
    const val SEVERE = 0xFFB3261E.toInt()
}

private const val TRAFFIC_TILESET = "mapbox://mapbox.mapbox-traffic-v1"
