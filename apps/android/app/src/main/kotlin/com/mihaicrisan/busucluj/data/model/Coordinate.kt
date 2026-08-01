package com.mihaicrisan.busucluj.data.model

/** Map-library-agnostic lat/lon pair — the data layer never depends on Mapbox. */
data class Coordinate(val latitude: Double, val longitude: Double)
