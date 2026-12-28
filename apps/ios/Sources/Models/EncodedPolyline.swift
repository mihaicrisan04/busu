import CoreLocation

/// The backend's encoded polylines (`convex/polyline.ts`): Google's algorithm
/// with six decimals. fixtures/polylines.json holds the cases both sides pass.
/// Text that isn't a whole polyline fails to decode, so half a line is never
/// drawn or cached.
struct EncodedPolyline: Codable, Equatable {
    private static let precision = 1e6

    private let text: String
    let coordinates: [CLLocationCoordinate2D]

    init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        text = try container.decode(String.self)
        guard let coordinates = Self.decode(text) else {
            throw DecodingError.dataCorruptedError(in: container, debugDescription: "not a whole polyline")
        }
        self.coordinates = coordinates
    }

    func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(text)
    }

    static func == (lhs: Self, rhs: Self) -> Bool {
        lhs.text == rhs.text
    }

    static func decode(_ text: String) -> [CLLocationCoordinate2D]? {
        var bytes = text.utf8.makeIterator()
        var coordinates: [CLLocationCoordinate2D] = []
        coordinates.reserveCapacity(text.utf8.count / 4)
        var latitude = 0
        var longitude = 0
        while let first = bytes.next() {
            guard let latitudeDelta = delta(startingWith: first, from: &bytes),
                  let next = bytes.next(),
                  let longitudeDelta = delta(startingWith: next, from: &bytes)
            else { return nil }
            latitude += latitudeDelta
            longitude += longitudeDelta
            let coordinate = CLLocationCoordinate2D(
                latitude: Double(latitude) / precision, longitude: Double(longitude) / precision
            )
            guard CLLocationCoordinate2DIsValid(coordinate) else { return nil }
            coordinates.append(coordinate)
        }
        return coordinates
    }

    private static func delta(startingWith first: UInt8, from bytes: inout String.UTF8View.Iterator) -> Int? {
        var byte = first
        var bits = 0
        // the widest delta, 360 degrees, takes six characters
        for shift in stride(from: 0, to: 30, by: 5) {
            guard (63 ... 126).contains(byte) else { return nil }
            let chunk = Int(byte) - 63
            bits |= (chunk & 0x1F) << shift
            if chunk < 0x20 {
                return bits & 1 == 0 ? bits >> 1 : ~(bits >> 1)
            }
            guard let next = bytes.next() else { return nil }
            byte = next
        }
        return nil
    }
}
