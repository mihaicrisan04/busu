import CoreLocation
import SwiftUI

/// First-run onboarding — four pages: the app identity, the live map,
/// schedules + favourites, and a location primer that fires the real
/// when-in-use prompt (Kavsoft-style: explain the value, then ask). The only
/// motion is the staggered entrance reveal (fade + small rise + a touch of
/// blur, one spring) — no looping/decorative animation, per user preference.
/// Sign-in joins once auth lands (see `clerk-auth.md`). `BusuApp` presents it
/// over the app while `onboarded` is false.
struct OnboardingView: View {
    var onFinish: () -> Void

    @State private var page = 0
    @State private var finishFeedback = false
    @State private var shareUsageData = true
    @StateObject private var location = LocationPrompter()

    private let pageCount = 4
    private var isLocationPage: Bool {
        page == pageCount - 1
    }

    var body: some View {
        VStack(spacing: 0) {
            skipBar
            TabView(selection: $page) {
                WelcomePage(active: page == 0).tag(0)
                LivePage(active: page == 1).tag(1)
                SchedulesPage(active: page == 2).tag(2)
                LocationPage(active: page == 3, shareUsageData: $shareUsageData).tag(3)
            }
            .tabViewStyle(.page(indexDisplayMode: .never))

            pageDots
                .padding(.bottom, DS.Space.xl)

            actions
                .padding(.horizontal, DS.Space.xl)
                .padding(.bottom, DS.Space.m)
        }
        .background(Color(.systemGroupedBackground).ignoresSafeArea())
        .sensoryFeedback(.selection, trigger: page)
        .sensoryFeedback(.impact, trigger: finishFeedback)
        .onAppear {
            location.onResolved = { finishAfterSystemAlert() }
        }
    }

    private var skipBar: some View {
        HStack {
            Spacer()
            // lands on the last page, which carries the usage-data choice
            Button("Skip") { withAnimation(DS.Motion.snappy) { page = pageCount - 1 } }
                .font(.subheadline.weight(.bold))
                .foregroundStyle(.secondary)
                .opacity(isLocationPage ? 0 : 1)
                .disabled(isLocationPage)
        }
        .animation(DS.Motion.snappy, value: isLocationPage)
        .padding(.horizontal, DS.Space.xl)
        .padding(.top, DS.Space.m)
    }

    private var pageDots: some View {
        HStack(spacing: DS.Space.s) {
            ForEach(0 ..< pageCount, id: \.self) { index in
                Capsule()
                    .fill(index == page ? Color.forRouteType(0) : Color(.systemGray4))
                    .frame(width: index == page ? 26 : 8, height: 8)
            }
        }
        .animation(DS.Motion.snappy, value: page)
        .accessibilityLabel("Page \(page + 1) of \(pageCount)")
    }

    /// Primary CTA + a reserved slot under it for "Maybe later", so the layout
    /// doesn't jump when the location page adds the secondary action.
    private var actions: some View {
        VStack(spacing: DS.Space.xs) {
            Button(action: advance) {
                HStack(spacing: DS.Space.s) {
                    Text(primaryLabel)
                        .contentTransition(.opacity)
                    Image(systemName: "arrow.right")
                        .fontWeight(.heavy)
                }
                .font(.title3.weight(.bold))
                .foregroundStyle(.white)
                .frame(maxWidth: .infinity)
                .frame(height: 56)
                .background(Color.forRouteType(0), in: .rect(cornerRadius: DS.Radii.card))
            }
            .buttonStyle(PressScaleStyle())

            Button("Maybe later") { finish() }
                .font(.subheadline.weight(.bold))
                .foregroundStyle(.secondary)
                .frame(height: 36)
                .opacity(showsMaybeLater ? 1 : 0)
                .disabled(!showsMaybeLater)
        }
        .animation(DS.Motion.snappy, value: page)
    }

    private var showsMaybeLater: Bool {
        isLocationPage && !location.isDetermined
    }

    private var primaryLabel: LocalizedStringKey {
        guard isLocationPage else { return "Continue" }
        return location.isDetermined ? "Get started" : "Enable location"
    }

    private func advance() {
        if !isLocationPage {
            withAnimation(DS.Motion.snappy) { page += 1 }
        } else if location.isDetermined {
            finishFeedback.toggle()
            finish()
        } else {
            location.request() // resolves (granted or denied) -> onResolved -> finish
        }
    }

    private func finish() {
        UserDefaults.standard.set(shareUsageData, forKey: Telemetry.enabledKey)
        Telemetry.apply(enabled: shareUsageData)
        let granted = location.status == .authorizedWhenInUse || location.status == .authorizedAlways
        Telemetry.track(.onboardingCompleted(locationGranted: granted))
        onFinish()
    }

    /// The permission alert is still animating out when authorization resolves;
    /// wait for it so the overlay's fade is actually visible.
    private func finishAfterSystemAlert() {
        Task {
            try? await Task.sleep(for: .milliseconds(450))
            finishFeedback.toggle()
            finish()
        }
    }
}

/// Owns the `CLLocationManager` for the onboarding prompt. Only auto-resolves
/// after an explicit `request()` — the delegate also fires on init, and on a
/// replay the permission may already be determined (button becomes
/// "Get started" instead).
@MainActor
private final class LocationPrompter: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published private(set) var status: CLAuthorizationStatus
    var onResolved: (() -> Void)?

    private let manager = CLLocationManager()
    private var requested = false

    override init() {
        status = manager.authorizationStatus
        super.init()
        manager.delegate = self
    }

    var isDetermined: Bool {
        status != .notDetermined
    }

    func request() {
        requested = true
        manager.requestWhenInUseAuthorization()
    }

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        let newStatus = manager.authorizationStatus
        Task { @MainActor in
            status = newStatus
            if requested, newStatus != .notDetermined {
                requested = false
                onResolved?()
            }
        }
    }
}

// MARK: - Pages

/// Page 1 — the identity: app mark, name, one-line promise.
private struct WelcomePage: View {
    let active: Bool
    @State private var shown = false

    var body: some View {
        VStack(spacing: DS.Space.l) {
            Spacer()
            appMark
                .reveal(shown, delay: 0.1)
                .accessibilityHidden(true)
            VStack(spacing: DS.Space.s) {
                Text("Busu Cluj")
                    .font(.system(size: 44, weight: .heavy, design: .rounded))
                    .reveal(shown, delay: 0.25)
                Text("Cluj-Napoca's public transport,\nlive on your map.")
                    .font(.title3.weight(.semibold))
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .reveal(shown, delay: 0.35)
            }
            Spacer()
            Spacer()
        }
        .padding(.horizontal, DS.Space.xl)
        .onChange(of: active, initial: true) { _, isActive in
            if isActive {
                shown = true
            }
        }
    }

    private var appMark: some View {
        BusuIcon(size: 118)
    }
}

/// Page 2 — the live map: floating vehicle pins in the three mode purples.
private struct LivePage: View {
    let active: Bool
    @State private var shown = false

    var body: some View {
        OnboardingPage(
            active: $shown,
            title: "Every bus, live",
            subtitle: "Watch trams, trolleybuses and buses across the city move in real time."
        ) {
            pins.frame(height: 200)
        }
        .onChange(of: active, initial: true) { _, isActive in
            if isActive {
                shown = true
            }
        }
    }

    private var pins: some View {
        ZStack {
            MapVehicleChip(number: "101", routeType: 0, selected: true)
                .offset(x: -70, y: -36)
                .reveal(shown, delay: 0.1)
            MapVehicleChip(number: "25", routeType: 11)
                .offset(x: 72, y: -62)
                .reveal(shown, delay: 0.2)
            MapVehicleChip(number: "35", routeType: 3)
                .offset(x: 16, y: 52)
                .reveal(shown, delay: 0.3)
        }
    }
}

/// A scaled-up copy of the map's detailed vehicle chip (`VehicleAnnotationView`):
/// neutral surface, mode glyph + heavy number in the route purple; `selected`
/// flips to the route-colour fill with white content, exactly like a tapped pin.
private struct MapVehicleChip: View {
    let number: String
    let routeType: Int
    var selected = false

    private let scale: CGFloat = 1.9

    private var surface: Color {
        Color(uiColor: UIColor { traits in
            traits.userInterfaceStyle == .dark ? UIColor(white: 0.20, alpha: 1) : .white
        })
    }

    var body: some View {
        HStack(spacing: 4 * scale) {
            Image(systemName: routeType == 0 ? "tram.fill" : "bus.fill")
                .font(.system(size: 12 * scale, weight: .bold))
            Text(number)
                .font(.system(size: 13 * scale, weight: .heavy, design: .rounded))
        }
        .foregroundStyle(selected ? .white : Color.forRouteType(routeType))
        .padding(.horizontal, 8 * scale)
        .frame(height: 30 * scale)
        .background(
            selected ? Color.forRouteType(routeType) : surface,
            in: .rect(cornerRadius: 8 * scale)
        )
        .litCard(cornerRadius: 8 * scale, shadow: true)
    }
}

/// Page 3 — schedules + favourites: a mini departure card, rows staggering in.
private struct SchedulesPage: View {
    let active: Bool
    @State private var shown = false

    var body: some View {
        OnboardingPage(
            active: $shown,
            title: "Schedules & favourites",
            subtitle: "Day-by-day timetables, next departures, and your lines one tap away."
        ) {
            departuresCard
                .reveal(shown, delay: 0.1)
        }
        .onChange(of: active, initial: true) { _, isActive in
            if isActive {
                shown = true
            }
        }
    }

    private var departuresCard: some View {
        VStack(spacing: 0) {
            departureRow("101", routeType: 0, destination: "Piața Gării", minutes: "3", starred: true)
                .reveal(shown, delay: 0.15)
            Divider().padding(.leading, 68)
            departureRow("25", routeType: 11, destination: "Grigorescu", minutes: "7", starred: false)
                .reveal(shown, delay: 0.25)
            Divider().padding(.leading, 68)
            departureRow("35", routeType: 3, destination: "Zorilor", minutes: "12", starred: false)
                .reveal(shown, delay: 0.35)
        }
        .padding(.horizontal, DS.Space.card)
        .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
        .litCard(cornerRadius: DS.Radii.card, shadow: true)
        .frame(maxWidth: 330)
    }

    private func departureRow(
        _ shortName: String, routeType: Int, destination: String, minutes: String, starred: Bool
    ) -> some View {
        HStack(spacing: DS.Space.card) {
            LineNumber(shortName: shortName, color: .forRouteType(routeType), size: 28)
                .frame(width: 54, alignment: .leading)
            HStack(spacing: DS.Space.xs) {
                Text(destination)
                    .font(.subheadline.weight(.bold))
                    .lineLimit(1)
                if starred {
                    Image(systemName: "star.fill")
                        .font(.caption2)
                        .foregroundStyle(.yellow)
                }
            }
            Spacer(minLength: DS.Space.s)
            HStack(alignment: .firstTextBaseline, spacing: 3) {
                Text(minutes)
                    .font(.title2.weight(.heavy))
                    .monospacedDigit()
                    .contentTransition(.numericText())
                Text("min")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, DS.Space.m)
    }
}

/// Page 4 — the location primer: pulsing beacon, the value, the honest scope.
/// The CTA below fires the real when-in-use prompt. Also asks for usage data,
/// since every path out of onboarding passes through this page.
private struct LocationPage: View {
    let active: Bool
    @Binding var shareUsageData: Bool
    @State private var shown = false

    var body: some View {
        OnboardingPage(
            active: $shown,
            title: "Find buses near you",
            subtitle: "See yourself on the map and catch the closest ride. Only while you're using the app."
        ) {
            LocationBeacon()
                .containerRelativeFrame(.vertical) { length, _ in min(200, length * 0.4) }
                .reveal(shown, delay: 0.1)
        }
        .safeAreaInset(edge: .bottom) {
            usageDataToggle
                .padding(.horizontal, DS.Space.xl)
                .padding(.bottom, DS.Space.s)
                .reveal(shown, delay: 0.5)
        }
        .onChange(of: active, initial: true) { _, isActive in
            if isActive {
                shown = true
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
        .tint(Color.forRouteType(11))
        .padding(DS.Space.card)
        .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
    }
}

/// The user-location dot, oversized, ringed by two static halos — the "you are
/// here" read without any looping motion. Draws at whatever size it's given.
private struct LocationBeacon: View {
    var body: some View {
        GeometryReader { geo in
            let side = min(geo.size.width, geo.size.height)
            ZStack {
                Circle()
                    .fill(Color.forRouteType(0).opacity(0.08))
                    .frame(width: side * 0.95, height: side * 0.95)
                Circle()
                    .fill(Color.forRouteType(0).opacity(0.12))
                    .frame(width: side * 0.7, height: side * 0.7)
                dot(side * 0.48)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    /// Inner circle goes Liquid Glass on iOS 26 (purple-tinted), plain purple
    /// fill before that.
    @ViewBuilder private func dot(_ diameter: CGFloat) -> some View {
        let icon = Image(systemName: "location.fill")
            .font(.system(size: diameter * 0.42, weight: .semibold))
            .foregroundStyle(.white)
            .frame(width: diameter, height: diameter)
        if #available(iOS 26.0, *) {
            icon.glassEffect(.regular.tint(Color.forRouteType(0).opacity(0.85)), in: .circle)
        } else {
            icon.background(Color.forRouteType(0), in: .circle)
        }
    }
}

// MARK: - Page scaffold

/// Shared page anatomy: centered visual, heavy title, secondary subtitle —
/// title and subtitle reveal on the same stagger everywhere.
private struct OnboardingPage<Visual: View>: View {
    @Binding var active: Bool
    let title: LocalizedStringKey
    let subtitle: LocalizedStringKey
    @ViewBuilder let visual: Visual

    /// Scrolls only when the content outgrows the page (small phones at large
    /// text sizes); otherwise the spacers center it like a static page.
    var body: some View {
        GeometryReader { proxy in
            ScrollView {
                content.frame(minHeight: proxy.size.height)
            }
            .scrollBounceBehavior(.basedOnSize)
            .scrollIndicatorsFlash(onAppear: true)
        }
    }

    private var content: some View {
        VStack(spacing: DS.Space.l) {
            Spacer()
            visual
                .accessibilityHidden(true)
            VStack(spacing: DS.Space.s) {
                Text(title)
                    .font(.largeTitle.weight(.heavy))
                    .multilineTextAlignment(.center)
                    .reveal(active, delay: 0.3)
                Text(subtitle)
                    .font(.body.weight(.medium))
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .reveal(active, delay: 0.4)
            }
            // never compressed: when it doesn't fit, the page grows and scrolls
            .fixedSize(horizontal: false, vertical: true)
            Spacer()
            Spacer()
        }
        .padding(.horizontal, DS.Space.xl)
    }
}

// MARK: - Motion

/// The onboarding entrance: fade + small rise + slight blur on one spring,
/// staggered by `delay`. Under Reduce Motion only the fade remains.
private struct Reveal: ViewModifier {
    let shown: Bool
    let delay: Double
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func body(content: Content) -> some View {
        content
            .opacity(shown ? 1 : 0)
            .offset(y: shown || reduceMotion ? 0 : 16)
            .blur(radius: shown || reduceMotion ? 0 : 5)
            .animation(.spring(duration: 0.6, bounce: 0.18).delay(shown ? delay : 0), value: shown)
    }
}

private extension View {
    func reveal(_ shown: Bool, delay: Double = 0) -> some View {
        modifier(Reveal(shown: shown, delay: delay))
    }
}

#Preview {
    OnboardingView(onFinish: {})
        .fontDesign(.rounded)
}
