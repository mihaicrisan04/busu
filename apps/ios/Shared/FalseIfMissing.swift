/// A flag the backend added later: decodes as false when the key is missing,
/// so older payloads and saved files still decode, and an unknown reads as the
/// cautious answer.
@propertyWrapper
struct FalseIfMissing: Codable, Hashable {
    var wrappedValue: Bool

    init(wrappedValue: Bool) {
        self.wrappedValue = wrappedValue
    }

    init(from decoder: Decoder) throws {
        wrappedValue = try decoder.singleValueContainer().decode(Bool.self)
    }

    func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(wrappedValue)
    }
}

extension KeyedDecodingContainer {
    func decode(_: FalseIfMissing.Type, forKey key: Key) throws -> FalseIfMissing {
        try FalseIfMissing(wrappedValue: decodeIfPresent(Bool.self, forKey: key) ?? false)
    }
}
