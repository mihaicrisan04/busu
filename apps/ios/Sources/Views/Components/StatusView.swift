import SwiftUI

/// The illustration families: `status-<set>-<slot>` asset catalog vectors, or
/// the SF Symbols. Signage is the shipping default; the others stay switchable
/// in Settings → Developer (debug builds only) for future art direction.
enum IllustrationSet: String, CaseIterable {
    case signage
    case soft
    case symbols
}

/// The illustration slots for loading, empty and error states. Each renders its
/// `status-<set>-<slot>` template vector, falling back to its SF Symbol.
enum StatusIllustration: String, CaseIterable {
    case asleep
    case noArrivals
    case noMatch
    case noFavorites
    case noTimetable
    case dayOff
    case offline
    case update
    case maintenance
    case friday

    private var symbol: String {
        switch self {
        case .asleep: "moon.zzz.fill"
        case .noArrivals: "bus.fill"
        case .noMatch: "magnifyingglass"
        case .noFavorites: "star.fill"
        case .noTimetable: "calendar"
        case .dayOff: "calendar.badge.minus"
        case .offline: "wifi.slash"
        case .update: "arrow.down.app.fill"
        case .maintenance: "wrench.and.screwdriver.fill"
        case .friday: "leaf.fill"
        }
    }

    @MainActor var image: Image {
        let set = StateOverride.current.illustrations
        let asset = "status-\(set.rawValue)-\(rawValue)"
        return set != .symbols && UIImage(named: asset) != nil ? Image(asset) : Image(systemName: symbol)
    }
}

/// A tappable call to action under a status message ("Try again").
struct StatusAction {
    let title: LocalizedStringKey
    let handler: () -> Void
}

/// The one designed state for "nothing to show here": a stamped illustration,
/// a title, an optional message and action. `.compact` is the inline hint form
/// (small stamp beside left-aligned text) for spots inside a list.
struct StatusView: View {
    enum Style {
        case regular
        case compact
    }

    let illustration: StatusIllustration
    let title: LocalizedStringKey
    var message: LocalizedStringKey?
    var action: StatusAction?
    var style: Style = .regular

    @State private var revealed = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        content
            .opacity(revealed ? 1 : 0)
            .offset(y: revealed || reduceMotion ? 0 : 8)
            .onAppear {
                withAnimation(.snappy(duration: 0.35)) { revealed = true }
            }
    }

    @ViewBuilder
    private var content: some View {
        switch style {
        case .regular:
            VStack(spacing: DS.Space.l) {
                StampedIllustration(image: illustration.image, size: 64)
                    .accessibilityHidden(true)
                VStack(spacing: DS.Space.xs) {
                    Text(title)
                        .font(.headline)
                    if let message {
                        Text(message)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                }
                .multilineTextAlignment(.center)
                .accessibilityElement(children: .combine)
                if let action {
                    Button(action.title, action: action.handler)
                        .font(.subheadline.weight(.semibold))
                        .buttonStyle(.bordered)
                        .buttonBorderShape(.capsule)
                        .tint(Color.forRouteType(11))
                }
            }
            .padding(.horizontal, DS.Space.xl)
            .padding(.vertical, DS.Space.xl)
            .frame(maxWidth: .infinity)
        case .compact:
            HStack(spacing: DS.Space.card) {
                StampedIllustration(image: illustration.image, size: 28)
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.subheadline.weight(.semibold))
                    if let message {
                        Text(message)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                Spacer(minLength: 0)
            }
            .padding(.vertical, DS.Space.s)
            .accessibilityElement(children: .combine)
        }
    }
}

/// Every state the app shows, one constructor each, so screens and the
/// developer gallery render the same copy.
extension StatusView {
    static func offline(retry: @escaping () -> Void) -> StatusView {
        StatusView(
            illustration: .offline,
            title: "Can’t reach the server",
            message: "Check your connection. I’ll keep trying.",
            action: StatusAction(title: "Try again", handler: retry)
        )
    }

    static func asleep(firstDeparture: Departure?) -> StatusView {
        StatusView(
            illustration: .asleep,
            title: "Buses are asleep",
            message: firstDeparture.map { "The first one leaves at \($0.text)." }
        )
    }

    static var noArrivals: StatusView {
        StatusView(
            illustration: .noArrivals,
            title: "No buses approaching right now",
            message: "Buses show up here as they head this way."
        )
    }

    static func noMatch(_ query: String) -> StatusView {
        StatusView(
            illustration: .noMatch,
            title: "No line “\(query)”",
            message: "No line matches those keys. Try different ones."
        )
    }

    static func noStation(_ query: String) -> StatusView {
        StatusView(illustration: .noMatch, title: "No station “\(query)”")
    }

    static var noFavorites: StatusView {
        StatusView(
            illustration: .noFavorites,
            title: "No favourites yet",
            message: "Tap the star on a line to keep it here.",
            style: .compact
        )
    }

    static var noTimetable: StatusView {
        StatusView(
            illustration: .noTimetable,
            title: "No published timetable for this line",
            message: "Live buses still show on the map."
        )
    }

    static var noDepartures: StatusView {
        StatusView(
            illustration: .noTimetable,
            title: "No departures listed in this direction",
            style: .compact
        )
    }

    /// The line has a timetable, just not for `day`. `runsOn` is the days it
    /// does run; the action jumps to the next of them after `day`.
    static func dayOff(
        line: String,
        day: ServiceDay,
        runsOn: [ServiceDay],
        onShow: @escaping (ServiceDay) -> Void
    ) -> StatusView {
        let title: LocalizedStringKey = switch day {
        case .weekday: "\(line) doesn’t run on weekdays"
        case .saturday: "\(line) doesn’t run on Saturdays"
        case .sunday: "\(line) doesn’t run on Sundays"
        }
        let days = ServiceDay.allCases
        let start = days.firstIndex(of: day) ?? 0
        let next = (1 ..< days.count).map { days[(start + $0) % days.count] }.first(where: runsOn.contains)
        return StatusView(
            illustration: .dayOff,
            title: title,
            message: runsOnMessage(Set(runsOn)),
            action: next.map { next in StatusAction(title: showTitle(next)) { onShow(next) } }
        )
    }

    private static func runsOnMessage(_ days: Set<ServiceDay>) -> LocalizedStringKey? {
        switch days {
        case [.weekday]: "It runs Mon–Fri"
        case [.saturday]: "It runs on Saturdays"
        case [.sunday]: "It runs on Sundays"
        case [.weekday, .saturday]: "It runs Mon–Fri and on Saturdays"
        case [.weekday, .sunday]: "It runs Mon–Fri and on Sundays"
        case [.saturday, .sunday]: "It runs on weekends"
        default: nil
        }
    }

    private static func showTitle(_ day: ServiceDay) -> LocalizedStringKey {
        switch day {
        case .weekday: "See the Mon–Fri timetable"
        case .saturday: "See the Saturday timetable"
        case .sunday: "See the Sunday timetable"
        }
    }

    func style(_ style: Style) -> StatusView {
        var view = self
        view.style = style
        return view
    }
}

/// Tone-on-tone "metal stamp": the glyph is the surface it sits on, a touch
/// darker (light) or lighter (dark), debossed by a hairline shadow along its top
/// edge and a highlight along its bottom one. Every layer is opaque and plainly
/// stacked — no alpha, no blend modes — so it renders the same on a glass sheet
/// detent as on an opaque one.
struct StampedIllustration: View {
    let image: Image
    let size: CGFloat

    var body: some View {
        Stamp {
            image
                .renderingMode(.template)
                .resizable()
                .scaledToFit()
                .frame(width: size, height: size)
        }
        .frame(width: size * 1.25, height: size * 1.25)
    }
}

/// The stamp treatment for any glyph that takes a foreground style (template
/// images, text, shapes): the shadow and highlight copies a hairline above and
/// below, the fill on top. The hairline stays 0.75pt at every size.
struct Stamp<Glyph: View>: View {
    var tone = StampTone.neutral
    @ViewBuilder let glyph: Glyph

    private let depth: CGFloat = 0.75

    var body: some View {
        ZStack {
            glyph.foregroundStyle(tone.shadow).offset(y: -depth)
            glyph.foregroundStyle(tone.highlight).offset(y: depth)
            glyph.foregroundStyle(tone.fill)
        }
    }
}

/// The stamp's colour family: neutral greys for empty states, or a trolleybus
/// tint (purple, green on Fridays) for surfaces that should feel a little happier.
enum StampTone: String, CaseIterable, Codable {
    case neutral
    case purple

    var fill: Color {
        self == .neutral ? .stampFill : .purpleStampFill
    }

    var shadow: Color {
        self == .neutral ? .stampShadow : .purpleStampShadow
    }

    var highlight: Color {
        self == .neutral ? .stampHighlight : .purpleStampHighlight
    }
}

extension Color {
    /// Opaque stamp tones, each the grouped background (as resolved for the
    /// current style and elevation) mixed a few percent toward black or white.
    static let stampFill = stamp(light: (.black, 0.06), dark: (.white, 0.07))
    static let stampShadow = stamp(light: (.black, 0.14), dark: (.black, 0.55))
    static let stampHighlight = stamp(light: (.white, 0.9), dark: (.white, 0.12))

    /// computed, so they follow the live brand tone
    static var purpleStampFill: Color {
        stamp(light: (.trolleybus, 0.16), dark: (.trolleybus, 0.2))
    }

    static var purpleStampShadow: Color {
        stamp(light: (.trolleybus, 0.32), dark: (.black, 0.55))
    }

    static var purpleStampHighlight: Color {
        stamp(light: (.white, 0.9), dark: (.trolleybus, 0.34))
    }

    private static func stamp(light: (UIColor, CGFloat), dark: (UIColor, CGFloat)) -> Color {
        Color(UIColor { traits in
            let (tint, amount) = traits.userInterfaceStyle == .dark ? dark : light
            return UIColor.systemGroupedBackground.resolvedColor(with: traits)
                .mixed(with: tint.resolvedColor(with: traits), by: amount)
        })
    }
}

private extension UIColor {
    static var trolleybus: UIColor {
        .forRouteType(11)
    }
}

private extension UIColor {
    func mixed(with other: UIColor, by amount: CGFloat) -> UIColor {
        var (r1, g1, b1, a1): (CGFloat, CGFloat, CGFloat, CGFloat) = (0, 0, 0, 0)
        var (r2, g2, b2, a2): (CGFloat, CGFloat, CGFloat, CGFloat) = (0, 0, 0, 0)
        getRed(&r1, green: &g1, blue: &b1, alpha: &a1)
        other.getRed(&r2, green: &g2, blue: &b2, alpha: &a2)
        return UIColor(
            red: r1 + (r2 - r1) * amount,
            green: g1 + (g2 - g1) * amount,
            blue: b1 + (b2 - b1) * amount,
            alpha: 1
        )
    }
}

#Preview {
    VStack {
        StatusView.offline {}
        StatusView.noFavorites
            .padding(.horizontal)
    }
    .background(Color(.systemGroupedBackground))
}
