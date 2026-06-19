import Foundation

/// Mirror of the `userPreferences:get` payload. The server normalises a missing
/// document to defaults, so this is never null on the wire — decode it directly,
/// no optionality to branch on. Add a property here for each new synced setting.
struct UserPreferencesDTO: Decodable, Equatable {
    let detailedBusMarkers: Bool
}
