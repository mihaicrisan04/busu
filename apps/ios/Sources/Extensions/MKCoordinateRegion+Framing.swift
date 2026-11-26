import MapKit

/// Regions that frame a target in the strip a bottom sheet leaves visible.
/// `sheetCoverage` is the share of the map's height the sheet hides, and
/// `heightPerWidth` the map's shape (0 when it isn't laid out yet).
extension MKCoordinateRegion {
    /// A `span`-degree window around `target`, which sits mid-way up the strip.
    static func centered(
        on target: CLLocationCoordinate2D,
        span: CLLocationDegrees,
        sheetCoverage: Double,
        heightPerWidth: Double
    ) -> MKCoordinateRegion {
        let latitudeSpan = max(
            span,
            visibleLatitudeSpan(longitudeSpan: span, at: target.latitude, heightPerWidth: heightPerWidth)
        )
        return MKCoordinateRegion(
            center: CLLocationCoordinate2D(
                latitude: target.latitude - latitudeSpan * sheetCoverage / 2,
                longitude: target.longitude
            ),
            span: MKCoordinateSpan(latitudeDelta: latitudeSpan, longitudeDelta: span)
        )
    }

    /// The whole shape, with 1.3x breathing room, filling the strip.
    static func fitting(
        _ shape: [CLLocationCoordinate2D],
        sheetCoverage: Double,
        heightPerWidth: Double
    ) -> MKCoordinateRegion? {
        guard let minLat = shape.map(\.latitude).min(),
              let maxLat = shape.map(\.latitude).max(),
              let minLon = shape.map(\.longitude).min(),
              let maxLon = shape.map(\.longitude).max() else { return nil }

        let middleLatitude = (minLat + maxLat) / 2
        let longitudeSpan = (maxLon - minLon) * 1.3 + 0.005
        let latitudeSpan = max(
            ((maxLat - minLat) * 1.3 + 0.005) / (1 - sheetCoverage),
            visibleLatitudeSpan(longitudeSpan: longitudeSpan, at: middleLatitude, heightPerWidth: heightPerWidth)
        )
        return MKCoordinateRegion(
            center: CLLocationCoordinate2D(
                latitude: middleLatitude - latitudeSpan * sheetCoverage / 2,
                longitude: (minLon + maxLon) / 2
            ),
            span: MKCoordinateSpan(latitudeDelta: latitudeSpan, longitudeDelta: longitudeSpan)
        )
    }

    /// The latitude a map shows when `longitudeSpan` fills its width. MapKit
    /// fits both spans, so on a portrait phone the width decides and the map
    /// shows more latitude than asked for: a centre shifted by the asked span
    /// lands the target too low.
    static func visibleLatitudeSpan(
        longitudeSpan: CLLocationDegrees,
        at latitude: CLLocationDegrees,
        heightPerWidth: Double
    ) -> CLLocationDegrees {
        longitudeSpan * cos(latitude * .pi / 180) * heightPerWidth
    }
}
