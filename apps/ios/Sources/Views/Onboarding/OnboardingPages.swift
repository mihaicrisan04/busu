import SwiftUI

// The onboarding's six pages. Their gaps are Paper's on a 956 pt phone
// (board p-D-0 `1GL5-0`) and give way on shorter ones; every visual is
// decorative and hidden from VoiceOver.

/// Page 1, the maker's hello: the paywall's bus drives in and stops at the curb.
struct OnboardingHelloPage: View {
    let active: Bool
    @State private var shown = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @ScaledMetric(relativeTo: .largeTitle) private var titleSize: CGFloat = 38
    @ScaledMetric(relativeTo: .body) private var bodySize: CGFloat = 18
    /// Paper's 24 pt lines on the 18 pt body.
    @ScaledMetric(relativeTo: .body) private var bodyLineSpacing: CGFloat = 3

    var body: some View {
        OnboardingScaffold {
            OnboardingGap(ideal: 200)
            bus
            OnboardingGap(ideal: 62, min: DS.Space.xl)
            VStack(alignment: .leading, spacing: DS.Space.m) {
                Text("I made Busu\nfor Cluj")
                    .font(.system(size: titleSize, weight: .heavy))
                    .tracking(-0.01 * titleSize)
                    .accessibilityAddTraits(.isHeader)
                    .reveal(shown, delay: 0.55)
                Text("I’m Mihai. I wanted to see every bus, tram and trolleybus in Cluj live on the map, without fighting an app. It’s free, with no account and no ads.")
                    .font(.system(size: bodySize, weight: .medium))
                    .lineSpacing(bodyLineSpacing)
                    .foregroundStyle(.secondary)
                    .reveal(shown, delay: 0.65)
            }
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, DS.Space.xl + DS.Space.s)
        }
        .onboardingEntrance(active: active, shown: $shown)
    }

    /// 460 wide on a 440 pt screen, 12 in from the left, so it runs off the
    /// right edge; its wheels sit on the curb line. The page's width sets the
    /// slot's height; the bus is drawn over it, so the overhang never widens
    /// the page.
    private var bus: some View {
        VStack(spacing: 0) {
            Color.clear
                .aspectRatio(440 / 178, contentMode: .fit)
                .fixedSize(horizontal: false, vertical: true)
                .overlay(alignment: .topLeading) {
                    GeometryReader { slot in
                        PlusBusArt.side.image
                            .resizable()
                            .frame(width: slot.size.width * 460 / 440, height: slot.size.height)
                            .offset(x: DS.Space.m + (shown || reduceMotion ? 0 : slot.size.width))
                            .opacity(shown || !reduceMotion ? 1 : 0)
                            .animation(.easeOut(duration: reduceMotion ? 0.3 : 0.6), value: shown)
                    }
                }
            Rectangle()
                .fill(Color(.systemGray4))
                .frame(height: 3)
        }
        .accessibilityHidden(true)
    }
}

/// Page 2: a station's next buses, the station sheet in miniature.
struct OnboardingStopPage: View {
    let active: Bool
    @State private var shown = false

    var body: some View {
        OnboardingScaffold {
            OnboardingGap(ideal: 96)
            OnboardingStationCard(shown: shown)
                .padding(.horizontal, DS.Space.xl)
                .reveal(shown, delay: 0.05)
            OnboardingGap(ideal: 88)
            OnboardingTitles(
                title: "When your bus comes",
                subtitle: "Open a stop and see which buses are on the way, and in how many minutes.",
                shown: shown
            )
        }
        .onboardingEntrance(active: active, shown: $shown)
    }
}

/// Page 3: a line's timetable wheels and the favourite star.
struct OnboardingTimetablesPage: View {
    let active: Bool
    @State private var shown = false

    var body: some View {
        OnboardingScaffold {
            OnboardingGap(ideal: 100)
            OnboardingTimetableCard(shown: shown)
                .padding(.horizontal, DS.Space.xl)
                .reveal(shown, delay: 0.05)
            OnboardingGap(ideal: 128)
            OnboardingTitles(
                title: "Your lines, up top",
                subtitle: "Every line’s timetable, with the next departure picked out. Star a line or a stop and it sits first in Schedules.",
                subtitleWidth: 370,
                shown: shown
            )
        }
        .onboardingEntrance(active: active, shown: $shown)
    }
}

/// Page 4, the location primer. The CTA below fires the real when-in-use
/// prompt; denied or restricted, the page turns into "Location is off".
struct OnboardingLocationPage: View {
    let active: Bool
    let isOff: Bool

    var body: some View {
        OnboardingScaffold {
            // keyed by the state, so the flip plays the entrance again
            content.id(isOff)
        }
    }

    @ViewBuilder
    private var content: some View {
        if isOff {
            OnboardingBeaconPage(active: active, glyph: .locationOff) {
                OnboardingTitles(
                    title: "Location is off",
                    subtitle: "Find your stops in search and add them to favorites. Turn location on anytime in Settings.",
                    shown: $0
                )
            }
        } else {
            OnboardingBeaconPage(active: active, glyph: .location) { shown in
                OnboardingTitles(
                    title: "Find buses near you",
                    subtitle: "See yourself on the map and catch the closest ride. Only while you’re using the app.",
                    subtitleWidth: 392,
                    shown: shown
                )
                Text("You can say no and find your stops in search instead.")
                    .font(.subheadline.weight(.semibold))
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, DS.Space.s + DS.Space.m)
                    .padding(.horizontal, DS.Space.xl)
                    .reveal(shown, delay: 0.5)
            }
        }
    }
}

/// Page 5: anonymous usage data, on by default. Nothing is stored or sent
/// until onboarding finishes.
struct OnboardingUsagePage: View {
    let active: Bool
    @Binding var shareUsageData: Bool

    var body: some View {
        OnboardingScaffold {
            OnboardingBeaconPage(active: active, glyph: .usage) { shown in
                OnboardingTitles(
                    title: "Help me improve Busu",
                    subtitle: "I make Busu on my own. Anonymous reports show me what breaks and what gets used.",
                    subtitleWidth: 392,
                    shown: shown
                )
                VStack(spacing: DS.Space.m) {
                    usageDataToggle
                    Text("You can change this anytime in Settings → Privacy.")
                        .font(.footnote.weight(.medium))
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(.top, DS.Space.xl + DS.Space.l)
                .padding(.horizontal, DS.Space.xl)
                .reveal(shown, delay: 0.5)
            }
        }
    }

    private var usageDataToggle: some View {
        Toggle(isOn: $shareUsageData) {
            VStack(alignment: .leading, spacing: 2) {
                Text("Share anonymous usage data")
                    .font(.subheadline.weight(.bold))
                Text("Crash reports and anonymous usage help me fix and improve Busu. Never your location or who you are.")
                    .font(.footnote.weight(.medium))
                    .foregroundStyle(.secondary)
            }
            .fixedSize(horizontal: false, vertical: true)
        }
        .tint(Color.brandAccent)
        .padding(DS.Space.card)
        .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
    }
}

/// Page 6, while the launch gift runs: Busu+ is already on, and the widgets
/// it unlocks on a Home Screen.
struct OnboardingGiftPage: View {
    let active: Bool
    let until: Date
    @State private var shown = false

    var body: some View {
        OnboardingScaffold {
            OnboardingGap(ideal: 64)
            PlusGiftHomeScreen(width: 330, isRevealed: shown)
            OnboardingGap(ideal: 40)
            PlusGiftIntro(
                until: until,
                message: Text("It’s a gift from me until \(Plus.day(until)), so there’s nothing to do. I really recommend the widgets: your next bus, right on your Home Screen."),
                isRevealed: shown,
                revealDelay: PlusGiftHomeScreen.revealDuration
            )
            .fixedSize(horizontal: false, vertical: true)
            .padding(.horizontal, DS.Space.xl)
        }
        .onboardingEntrance(active: active, shown: $shown)
    }
}

// MARK: - Beacon

/// Pages 4 and 5 share a layout, so the beacon stays put between them: the
/// beacon up top, then the page's text. The room above the beacon follows the
/// page's height, not the text under it, so it's the same on both pages.
private struct OnboardingBeaconPage<Content: View>: View {
    let active: Bool
    let glyph: BeaconGlyph
    @ViewBuilder let content: (Bool) -> Content

    @State private var shown = false
    @Environment(\.onboardingPageHeight) private var pageHeight
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    /// Paper's 80 pt on the tallest phones, giving way 0.3 pt for every point
    /// the page is shorter, so the usage page still clears the dots on a 6.3".
    private var beaconTop: CGFloat {
        let shortfall = max(0, OnboardingPageHeight.tall - pageHeight)
        return max(DS.Space.l, 80 - 0.3 * shortfall)
    }

    var body: some View {
        VStack(spacing: 0) {
            Color.clear.frame(height: beaconTop)
            LocationBeacon(glyph: glyph)
                .frame(width: 200, height: 200)
                // scales in once with its halos, Paper's motion note
                .scaleEffect(shown || reduceMotion ? 1 : 0.85)
                .opacity(shown ? 1 : 0)
                .animation(.spring(duration: 0.6, bounce: 0.18).delay(shown ? 0.1 : 0), value: shown)
                .accessibilityHidden(true)
            OnboardingGap(ideal: DS.Space.l, min: DS.Space.s)
            content(shown)
        }
        .onboardingEntrance(active: active, shown: $shown)
    }
}

/// What the beacon holds, each at its size in Paper on the 96 pt dot.
private enum BeaconGlyph {
    case location, locationOff, usage

    /// "Location is off": the beacon greys out.
    var isOff: Bool {
        self == .locationOff
    }

    @ViewBuilder func image(dot diameter: CGFloat) -> some View {
        switch self {
        case .location: symbol("location.fill", size: diameter * 40 / 96)
        case .locationOff: symbol("location.slash.fill", size: diameter * 44 / 96)
        case .usage: RisingBars().frame(width: diameter * 40 / 96, height: diameter * 40 / 96)
        }
    }

    private func symbol(_ name: String, size: CGFloat) -> some View {
        Image(systemName: name)
            .font(.system(size: size, weight: .semibold))
    }
}

/// Paper's usage glyph: three rounded bars rising steeply, which SF Symbols'
/// `chart.bar.fill` doesn't draw. Laid out on a 40 pt grid.
private struct RisingBars: Shape {
    func path(in rect: CGRect) -> Path {
        let unit = min(rect.width, rect.height) / 40
        let bars: [(x: CGFloat, top: CGFloat)] = [(5, 21), (16, 13), (27, 5)]
        var path = Path()
        for bar in bars {
            let frame = CGRect(x: bar.x, y: bar.top, width: 8, height: 35 - bar.top)
            path.addRoundedRect(
                in: frame.applying(CGAffineTransform(scaleX: unit, y: unit)).offsetBy(dx: rect.minX, dy: rect.minY),
                cornerSize: CGSize(width: 2.5 * unit, height: 2.5 * unit),
                style: .continuous
            )
        }
        return path
    }
}

/// The user-location dot, oversized, ringed by two static halos: the "you are
/// here" read without any looping motion. Grey when location is off. Draws at
/// whatever size it's given.
private struct LocationBeacon: View {
    let glyph: BeaconGlyph

    private var tone: Color {
        glyph.isOff ? Color(.systemGray) : .brandDeep
    }

    var body: some View {
        GeometryReader { geo in
            let side = min(geo.size.width, geo.size.height)
            ZStack {
                Circle()
                    .fill(tone.opacity(0.08))
                    .frame(width: side * 0.95, height: side * 0.95)
                Circle()
                    .fill(tone.opacity(0.12))
                    .frame(width: side * 0.7, height: side * 0.7)
                dot(side * 0.48)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    /// The inner circle goes Liquid Glass on iOS 26 (purple-tinted), a plain
    /// fill before that and whenever location is off.
    @ViewBuilder private func dot(_ diameter: CGFloat) -> some View {
        let icon = glyph.image(dot: diameter)
            .foregroundStyle(.white)
            .frame(width: diameter, height: diameter)
        if glyph.isOff {
            icon.background(Color(.systemGray2), in: .circle)
        } else if #available(iOS 26.0, *) {
            icon.glassEffect(.regular.tint(Color.brandDeep.opacity(0.85)), in: .circle)
        } else {
            icon.background(Color.brandDeep, in: .circle)
        }
    }
}

#Preview("Location is off") {
    OnboardingLocationPage(active: true, isOff: true)
        .background(Color(.systemGroupedBackground))
        .fontDesign(.rounded)
}
