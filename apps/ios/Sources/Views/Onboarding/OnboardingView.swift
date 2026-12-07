import CoreLocation
import SwiftUI

/// First-run onboarding: the maker's hello, a stop, timetables, the location
/// primer that fires the real when-in-use prompt, the usage data choice, and,
/// while the launch gift runs, the Busu+ gift. Only the last page's CTA
/// finishes it. The only motion is each page's entrance, played once; no
/// looping animation. `BusuApp` presents it over the app while `onboarded` is
/// false, so people updating never see it.
struct OnboardingView: View {
    /// Onboarding was finished or skipped.
    static let completedKey = "onboarded"

    var onFinish: () -> Void

    @State private var page = OnboardingStep.hello
    @State private var finishFeedback = false
    @State private var shareUsageData: Bool
    @State private var showsWidgetGuide = false
    @StateObject private var location = LocationPrompter()
    /// Decided once, so the gift ending or a restored purchase mid-flow can't
    /// pull the page out from under the user.
    @State private var giftEndsAt: Date?

    init(onFinish: @escaping () -> Void) {
        self.onFinish = onFinish
        // on for a first run; a replay starts from the choice already made
        let answered = UserDefaults.standard.object(forKey: Telemetry.enabledKey) as? Bool
        _shareUsageData = State(initialValue: answered ?? true)
        _giftEndsAt = State(initialValue: PlusStore.shared.access.giftEndsAt)
    }

    private var steps: [OnboardingStep] {
        OnboardingStep.allCases.filter { $0 != .gift || giftEndsAt != nil }
    }

    /// The pages a swipe can reach: nothing past Location until it's answered,
    /// so the primer can't be skipped by swiping.
    private var reachable: [OnboardingStep] {
        location.isDetermined ? steps : steps.filter { $0 <= .location }
    }

    private var isLastPage: Bool {
        page == steps.last
    }

    var body: some View {
        VStack(spacing: 0) {
            skipBar
            TabView(selection: $page) {
                ForEach(reachable) { step in
                    pageView(step).tag(step)
                }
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
        .addWidgetGuide(isPresented: $showsWidgetGuide)
        .onAppear {
            location.onResolved = { advanceAfterSystemAlert() }
        }
    }

    @ViewBuilder
    private func pageView(_ step: OnboardingStep) -> some View {
        let active = page == step
        switch step {
        case .hello: OnboardingHelloPage(active: active)
        case .stop: OnboardingStopPage(active: active)
        case .timetables: OnboardingTimetablesPage(active: active)
        case .location: OnboardingLocationPage(active: active, isOff: location.isOff)
        case .usage: OnboardingUsagePage(active: active, shareUsageData: $shareUsageData)
        case .gift: OnboardingGiftPage(active: active, lastDay: Plus.giftLastDay(endingAt: giftEndsAt ?? Plus.giftEndsAt))
        }
    }

    private var skipBar: some View {
        let showsSkip = page < .location
        return HStack {
            Spacer()
            Text("Skip")
                .hidden()
                .overlay {
                    if showsSkip {
                        Button("Skip") { withAnimation(DS.Motion.snappy) { page = .location } }
                            .foregroundStyle(.secondary)
                            .transition(.opacity)
                    }
                }
                .font(.subheadline.weight(.bold))
        }
        .animation(DS.Motion.snappy, value: showsSkip)
        .padding(.horizontal, DS.Space.xl)
        .padding(.top, DS.Space.m)
    }

    private var pageDots: some View {
        let index = steps.firstIndex(of: page) ?? 0
        return HStack(spacing: DS.Space.s) {
            ForEach(steps) { step in
                Capsule()
                    .fill(step == page ? Color.brandDeep : Color(.systemGray4))
                    .frame(width: step == page ? 26 : 8, height: 8)
            }
        }
        .animation(DS.Motion.snappy, value: page)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Page \(index + 1) of \(steps.count)")
    }

    /// One CTA on every page, at the same height: the link under it keeps its
    /// room on every page and only exists on the gift page, so VoiceOver
    /// can't land on it anywhere else. Skip does the same. On Location it
    /// always leads to the system prompt; there's deliberately no way around it
    /// (App Review 5.1.1(iv): a message before a permission request must lead
    /// to the request).
    private var actions: some View {
        VStack(spacing: DS.Space.card) {
            Button(action: advance) {
                HStack(spacing: DS.Space.s) {
                    Text(primaryLabel)
                        .contentTransition(.opacity)
                    Image(systemName: "arrow.right")
                        .fontWeight(.heavy)
                }
            }
            .buttonStyle(PrimaryButtonStyle())

            Text("How to add a widget")
                .font(.headline.weight(.bold))
                .hidden()
                .overlay {
                    if page == .gift {
                        AddWidgetGuideButton { showsWidgetGuide = true }
                            .transition(.opacity)
                    }
                }
        }
        .animation(DS.Motion.snappy, value: page)
    }

    /// Neutral "Continue" up to and including Location, so the button never
    /// reads as the system alert's Allow.
    private var primaryLabel: LocalizedStringKey {
        isLastPage ? "Get started" : "Continue"
    }

    private func advance() {
        if isLastPage {
            finishFeedback.toggle()
            finish()
        } else if page == .location, !location.isDetermined {
            location.request() // answered -> onResolved -> advanceAfterSystemAlert
        } else if let next = steps.first(where: { $0 > page }) {
            withAnimation(DS.Motion.snappy) { page = next }
        }
    }

    /// Allowed: on to the usage page once the alert has animated out. Denied:
    /// stay, the page has turned into "Location is off".
    private func advanceAfterSystemAlert() {
        guard location.isGranted else { return }
        Task {
            try? await Task.sleep(for: .milliseconds(450))
            guard page == .location else { return }
            withAnimation(DS.Motion.snappy) { page = .usage }
        }
    }

    private func finish() {
        UserDefaults.standard.set(shareUsageData, forKey: Telemetry.enabledKey)
        Telemetry.apply(enabled: shareUsageData)
        Telemetry.track(.onboardingCompleted(locationGranted: location.isGranted))
        PaywallHistoryStore.update { PaywallScheduler().recordOnboarded(&$0, now: .now) }
        onFinish()
    }
}

/// The onboarding's pages in order. The gift page only shows while the launch
/// gift runs.
enum OnboardingStep: Int, CaseIterable, Identifiable, Comparable {
    case hello, stop, timetables, location, usage, gift

    var id: Int {
        rawValue
    }

    static func < (lhs: Self, rhs: Self) -> Bool {
        lhs.rawValue < rhs.rawValue
    }
}

/// Owns the `CLLocationManager` for the onboarding prompt. `onResolved` fires
/// only after an explicit `request()`: the delegate also fires on init, and on
/// a replay the permission may already be determined.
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

    var isGranted: Bool {
        status == .authorizedWhenInUse || status == .authorizedAlways
    }

    /// Denied or restricted: the primer reads "Location is off".
    var isOff: Bool {
        status == .denied || status == .restricted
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

#Preview {
    OnboardingView(onFinish: {})
        .fontDesign(.rounded)
}
