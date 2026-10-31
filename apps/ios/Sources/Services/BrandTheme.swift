import Foundation
import Observation

/// Which tone is live. Every palette read goes through `tone`, so SwiftUI views
/// redraw when it flips; UIKit surfaces (the map) restyle on change.
/// Not actor-bound so model colours can read it; only the main actor writes it.
@Observable
final class BrandTheme: @unchecked Sendable {
    static let shared = BrandTheme()

    static let greenOnFridaysKey = "pref.greenOnFridays"

    /// Settings → Developer stands in for the day; nil follows the real one.
    var forcedTone: BrandTone?

    /// Settings → Appearance: off keeps the purples on Fridays too.
    var greenOnFridays: Bool {
        didSet { UserDefaults.standard.set(greenOnFridays, forKey: Self.greenOnFridaysKey) }
    }

    private var todaysTone = BrandTone.on(.now)

    var tone: BrandTone {
        BrandTone.resolve(forced: forcedTone, greenOnFridays: greenOnFridays, today: todaysTone)
    }

    private init() {
        greenOnFridays = UserDefaults.standard.object(forKey: Self.greenOnFridaysKey) as? Bool ?? true
    }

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
