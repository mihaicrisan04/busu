import Foundation

/// What a month of Busu+ costs in Cluj bus tickets: 4,17 lei ÷ 3,50 lei is one
/// whole ticket and a fifth of the next, "≈ 1¼".
struct TicketCount: Equatable {
    /// The friendly fractions the label rounds to.
    enum Fraction: CaseIterable {
        case zero, quarter, third, half, twoThirds, threeQuarters

        var value: Double {
            switch self {
            case .zero: 0
            case .quarter: 1 / 4
            case .third: 1 / 3
            case .half: 1 / 2
            case .twoThirds: 2 / 3
            case .threeQuarters: 3 / 4
            }
        }

        var glyph: String {
            switch self {
            case .zero: ""
            case .quarter: "¼"
            case .third: "⅓"
            case .half: "½"
            case .twoThirds: "⅔"
            case .threeQuarters: "¾"
            }
        }
    }

    /// Tickets the month pays in full.
    let whole: Int
    /// How much of one more ticket it pays, 0 when it's under a sliver.
    let share: Double
    /// The label's rounded number: `aboutWhole` and `aboutFraction`, "1¼".
    let aboutWhole: Int
    let aboutFraction: Fraction

    private static let sliver = 0.05

    init?(perMonth: Decimal, ticketPrice: Decimal = City.ticketPrice) {
        guard ticketPrice > 0, perMonth > 0 else { return nil }
        let ratio = NSDecimalNumber(decimal: perMonth / ticketPrice).doubleValue
        var whole = Int(ratio)
        var share = ratio - Double(whole)
        if share > 1 - Self.sliver {
            whole += 1
            share = 0
        }
        self.whole = whole
        self.share = share < Self.sliver ? 0 : share

        let floor = Int(ratio)
        let rest = ratio - Double(floor)
        let nearest = Fraction.allCases.min { abs($0.value - rest) < abs($1.value - rest) }!
        if 1 - rest < abs(nearest.value - rest) {
            aboutWhole = floor + 1
            aboutFraction = .zero
        } else {
            aboutWhole = floor
            aboutFraction = nearest
        }
    }

    /// The tickets drawn: the whole ones, then the partly coloured one.
    var shares: [Double] {
        Array(repeating: 1, count: whole) + (share > 0 ? [share] : [])
    }

    /// "1¼", "2", "¾"
    var glyphs: String {
        (aboutWhole > 0 || aboutFraction == .zero ? "\(aboutWhole)" : "") + aboutFraction.glyph
    }

    /// One ticket or less, for the singular label.
    var isAboutOne: Bool {
        aboutWhole == 0 || (aboutWhole == 1 && aboutFraction == .zero)
    }
}
