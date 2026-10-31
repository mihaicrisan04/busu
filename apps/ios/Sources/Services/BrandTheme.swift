import Foundation
import Observation

/// Which tone is live. Every palette read goes through `tone`, so SwiftUI views
/// redraw when it flips; UIKit surfaces (the map) restyle on change.
/// Not actor-bound so model colours can read it; only the main actor writes it.
@Observable
final class BrandTheme: @unchecked Sendable {
    static let shared = BrandTheme()

    /// Settings → Developer pins a tone; nil follows the day.
    var forcedTone: BrandTone?

    private var todaysTone = BrandTone.on(.now)

    /// Settings → Developer swaps the dark greens while BUSU-74 picks them.
    var darkGreenTrial = DarkGreenTrial.shipped

    var tone: BrandTone {
        forcedTone ?? todaysTone
    }

    /// Everything a mode colour depends on, so UIKit surfaces can tell when to restyle.
    var palette: BrandPalette {
        BrandPalette(tone: tone, trial: darkGreenTrial)
    }

    private init() {}

    @MainActor func refresh(now: Date = .now) {
        let tone = BrandTone.on(now)
        if tone != todaysTone {
            todaysTone = tone
        }
    }

    /// Keeps the tone on today's, flipping at midnight in Cluj while the app runs.
    @MainActor func followClujDays() async {
        while !Task.isCancelled {
            let now = Date.now
            refresh(now: now)
            try? await Task.sleep(for: .seconds(FridayTrigger.nextDayStart(after: now).timeIntervalSince(now)))
        }
    }
}

struct BrandPalette: Equatable {
    let tone: BrandTone
    let trial: DarkGreenTrial
}
