import SwiftUI

/// After an update, or from Settings → About: one item per page in a sheet
/// sized to the tallest page, floating on iOS 26 (BUSU-25, BUSU-137). Pills
/// jump between items and fill once as each is first read, while its graphic
/// plays its one beat; a fill that runs out moves on to the next item, up to
/// the last. A finger anywhere on the sheet holds it, and a fill that ends
/// under one moves on at the lift; a revisit, Reduce Motion, VoiceOver,
/// Switch Control or an item's action never move on. A secondary action per item,
/// Continue to walk forward, Got it on the last. Debug builds carry a slider
/// button that opens the tuning panel.
struct WhatsNewSheet: View {
    let content: WhatsNewContent
    var source = WhatsNewSource.settings

    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @Environment(\.openStationSearch) private var openStationSearch
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.accessibilityVoiceOverEnabled) private var voiceOver
    @Environment(\.accessibilitySwitchControlEnabled) private var switchControl
    @State private var pages: [WhatsNewPage]
    @State private var variant: WhatsNewVariant
    @State private var selection: Int
    @State private var fills: [WhatsNewFill]
    @State private var beats: Set<Int> = []
    @State private var viewed: Set<Int> = []
    @State private var isTouching = false
    /// The last move was the fill's, not the reader's: no haptic.
    @State private var movedOnItsOwn = false
    /// The item whose fill ran out under a finger: it moves on at the lift.
    @State private var due: Int?
    @State private var showsWidgetGuide = false
    @State private var session: WhatsNewSession
    @State private var contentWidth = WhatsNewGraphic.canvas.width
    /// The sheet's height without the graphic, measured.
    @State private var restHeight: CGFloat = 0

    private let tuning = WhatsNewTuning.current

    init(content: WhatsNewContent, source: WhatsNewSource = .settings) {
        self.content = content
        self.source = source
        let variant = WhatsNewStore.shared.variant
        let pages = content.items.map { $0.resolved(for: variant, canSell: PlusPaywallPresenter.isAvailable) }
        _pages = State(initialValue: pages)
        _variant = State(initialValue: variant)
        _selection = State(initialValue: min(max(WhatsNewTuning.current.startItem, 0), max(pages.count - 1, 0)))
        _fills = State(initialValue: Array(repeating: WhatsNewFill(), count: pages.count))
        _session = State(initialValue: WhatsNewSession(version: content.version))
    }

    var body: some View {
        VStack(spacing: 0) {
            header
            WhatsNewTabs(
                labels: pages.map(\.tab),
                selection: selection,
                fills: fills,
                fillDuration: tuning.fillDuration,
                onSelect: { select($0) }
            )
            .transaction {
                if reduceMotion {
                    $0.animation = nil
                }
            }
            .padding(.top, 20)
            WhatsNewPager(
                pages: pages,
                selection: selection,
                beats: beats,
                graphicHeight: graphicHeight,
                onSelect: { select($0) }
            )
            .padding(.top, 20)
            actions
                .padding(.top, 20)
        }
        .padding(.top, 30)
        .padding(.horizontal, DS.Space.xl)
        .padding(.bottom, DS.Space.xl)
        .background { SheetTouches(onChange: touched) }
        .onGeometryChange(for: CGSize.self) { $0.size } action: { size in
            guard size.width > 2 * DS.Space.xl, size.height > 0 else { return }
            restHeight = max(size.height - graphicHeight, 0)
            contentWidth = size.width - 2 * DS.Space.xl
        }
        #if DEBUG
        .overlay(alignment: .topTrailing) { WhatsNewTuningButton() }
        #endif
        .fittedSheetDetent()
        .whatsNewGuideCard(isPresented: showsWidgetGuide) { withAnimation(motion) { showsWidgetGuide = false } }
        .presentationDragIndicator(.visible)
        .presentationBackground(Color(.systemGroupedBackground))
        .sensoryFeedback(.selection, trigger: selection) { _, _ in !movedOnItsOwn }
        .onAppear(perform: appeared)
        .task(id: FillRun(index: selection, since: fill.since)) { await play() }
    }

    private var page: WhatsNewPage? {
        pages.indices.contains(selection) ? pages[selection] : nil
    }

    private var fill: WhatsNewFill {
        fills.indices.contains(selection) ? fills[selection] : WhatsNewFill()
    }

    /// How the sheet moves between items and to and from the guide.
    private var motion: Animation {
        reduceMotion ? .easeInOut(duration: 0.25) : DS.Motion.snappy
    }

    private var isLast: Bool {
        selection >= pages.count - 1
    }

    // MARK: - Layout

    private var header: some View {
        VStack(spacing: DS.Space.xs) {
            Text("What’s new in Busu")
                .font(.title.bold())
                .multilineTextAlignment(.center)
                .accessibilityAddTraits(.isHeader)
            #if DEBUG
                // clear of the Tune button
                .padding(.horizontal, DS.Space.xl + DS.Space.m)
            #endif
            Button("All changes") {
                Telemetry.track(.whatsNewChangelogOpened(version: content.version))
                openURL(AppLinks.changelog)
            }
            .font(.subheadline.weight(.semibold))
            .tint(Color.brandAccent)
            .accessibilityHint("Opens in browser")
        }
    }

    /// 376 × 300 at full width; shorter, down to 200 pt, when the sheet would
    /// otherwise outgrow the screen (small phones, large text), which then scrolls.
    private var graphicHeight: CGFloat {
        let natural = (contentWidth * WhatsNewGraphic.canvas.height / WhatsNewGraphic.canvas.width).rounded()
        guard restHeight > 0 else { return natural }
        return min(natural, max(200, (Self.maxContentHeight - restHeight).rounded(.down)))
    }

    /// The tallest the content gets with the sheet still floating: the sheet
    /// is as tall as its content (`fittedSheetDetent`), and a floating one
    /// stops short of the window's top safe area by the gap iOS keeps above
    /// a full-height sheet.
    private static var maxContentHeight: CGFloat {
        let window = UIApplication.shared.connectedScenes
            .compactMap { ($0 as? UIWindowScene)?.keyWindow }
            .first
        guard let window else { return .infinity }
        return window.bounds.height - window.safeAreaInsets.top - DS.Space.l
    }

    private var actions: some View {
        VStack(spacing: 10) {
            ZStack {
                if let action = secondary {
                    Button {
                        perform(action)
                    } label: {
                        secondaryLabel(action)
                    }
                    .buttonStyle(SecondaryButtonStyle(shape: .capsule))
                    .transition(.opacity)
                    .id(action)
                }
            }
            .frame(minHeight: CTAShape.height)
            Button {
                if isLast {
                    session.finished = true
                    dismiss()
                } else {
                    select(selection + 1)
                }
            } label: {
                ZStack {
                    if isLast {
                        Text("Got it")
                            .transition(.opacity)
                    } else {
                        HStack(spacing: DS.Space.s) {
                            Text("Continue")
                            Image(systemName: "arrow.right")
                        }
                        .transition(.opacity)
                    }
                }
            }
            .buttonStyle(PrimaryButtonStyle(shape: .capsule))
        }
    }

    /// The item's action, unless this host can't take it anywhere.
    private var secondary: WhatsNewAction? {
        guard let action = page?.action else { return nil }
        return action == .findStation && openStationSearch == nil ? nil : action
    }

    @ViewBuilder
    private func secondaryLabel(_ action: WhatsNewAction) -> some View {
        switch action {
        case .addWidget:
            HStack(spacing: DS.Space.s) {
                AddWidgetGlyph()
                Text("Add a widget")
            }
        case .findStation:
            HStack(spacing: DS.Space.s) {
                Image(systemName: "magnifyingglass")
                Text("Find a station")
            }
        case .paywall: Text("See plans")
        }
    }
}

// MARK: - Behaviour

extension WhatsNewSheet {
    private func appeared() {
        guard !session.isOpen else { return }
        session.isOpen = true
        WhatsNewStore.shared.didShow(content, source: source, variant: variant)
        arrive(at: selection)
    }

    /// `onItsOwn`: the fill ran out, not the reader's choice.
    private func select(_ index: Int, onItsOwn: Bool = false) {
        guard index != selection, pages.indices.contains(index) else { return }
        movedOnItsOwn = onItsOwn
        due = nil
        complete(selection)
        withAnimation(motion) {
            selection = index
        }
        arrive(at: index, onItsOwn: onItsOwn)
    }

    /// The first visit starts the fill; Reduce Motion lands on it full.
    private func arrive(at index: Int, onItsOwn: Bool = false) {
        guard pages.indices.contains(index), !viewed.contains(index) else { return }
        viewed.insert(index)
        session.lastIndex = max(session.lastIndex, index)
        WhatsNewStore.shared.didView(pages[index], at: index, version: content.version, auto: onItsOwn)
        if reduceMotion {
            complete(index)
        } else {
            fills[index].since = isTouching ? nil : .now
        }
    }

    /// Full and still, its beat played: how an item stays once it's been left.
    private func complete(_ index: Int) {
        guard fills.indices.contains(index) else { return }
        fills[index] = WhatsNewFill(elapsed: tuning.fillDuration)
        beats.insert(index)
    }

    private func touched(_ isDown: Bool) {
        isTouching = isDown
        if !isDown, let due {
            advance(from: due)
        }
        guard fills.indices.contains(selection), fill.seconds(at: .now) < tuning.fillDuration else { return }
        if isDown {
            fills[selection] = WhatsNewFill(elapsed: fill.seconds(at: .now))
        } else if viewed.contains(selection) {
            fills[selection].since = .now
        }
    }

    /// The item's fill ran out: on to the next one, at the lift if a finger
    /// is down, unless the sheet has moved on or shouldn't move by itself.
    private func advance(from index: Int) {
        due = nil
        guard selection == index, index < pages.count - 1, !voiceOver, !switchControl, !showsWidgetGuide else {
            return
        }
        if isTouching {
            due = index
        } else {
            select(index + 1, onItsOwn: true)
        }
    }

    /// The running fill's beat, then its end and the next item.
    private func play() async {
        let index = selection
        guard fill.since != nil else { return }
        let elapsed = fill.seconds(at: .now)
        if !beats.contains(index) {
            try? await Task.sleep(for: .seconds(max(tuning.beatAt - elapsed, 0)))
            guard !Task.isCancelled else { return }
            _ = withAnimation(DS.Motion.snappy) { beats.insert(index) }
        }
        try? await Task.sleep(for: .seconds(max(tuning.fillDuration - fill.seconds(at: .now), 0)))
        guard !Task.isCancelled else { return }
        fills[index] = WhatsNewFill(elapsed: tuning.fillDuration)
        advance(from: index)
    }

    /// The item's fill stops full, so nothing moves on behind the action.
    private func perform(_ action: WhatsNewAction) {
        complete(selection)
        Telemetry.track(.whatsNewActionTapped(version: content.version, action: action.event))
        switch action {
        case .addWidget:
            withAnimation(motion) { showsWidgetGuide = true }
        case .findStation:
            openStationSearch?()
        case .paywall:
            if PlusPaywallPresenter.present(.whatsNew) {
                PaywallHistoryStore.update { PaywallScheduler().recordShown(.whatsNew, &$0, now: .now) }
            }
        }
    }
}

/// Three tiles and a plus where the fourth goes: the board's "Add a widget"
/// icon, which SF Symbols doesn't have. Scales with the label.
private struct AddWidgetGlyph: View {
    @ScaledMetric(relativeTo: .body) private var size: CGFloat = 18

    var body: some View {
        Canvas { context, canvas in
            let unit = canvas.width / 18
            let tile = 7 * unit
            for origin in [CGPoint(x: 1, y: 1), CGPoint(x: 10, y: 1), CGPoint(x: 1, y: 10)] {
                let rect = CGRect(x: origin.x * unit, y: origin.y * unit, width: tile, height: tile)
                context.fill(Path(roundedRect: rect, cornerRadius: 2 * unit, style: .continuous), with: .foreground)
            }
            var plus = Path()
            plus.move(to: CGPoint(x: 13.5 * unit, y: 10.5 * unit))
            plus.addLine(to: CGPoint(x: 13.5 * unit, y: 16.5 * unit))
            plus.move(to: CGPoint(x: 10.5 * unit, y: 13.5 * unit))
            plus.addLine(to: CGPoint(x: 16.5 * unit, y: 13.5 * unit))
            context.stroke(plus, with: .foreground, style: StrokeStyle(lineWidth: 2 * unit, lineCap: .round))
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

/// What restarts the fill's clock: another item, or a pause or resume.
private struct FillRun: Equatable {
    let index: Int
    let since: Date?
}

/// One presentation, for its dismissal event: the sheet's state goes away
/// with it, and only then, whatever covers it in between (the paywall). It
/// carries everything the event needs, so a quick reopen can't mix two up.
@MainActor
private final class WhatsNewSession {
    let version: String
    var isOpen = false
    var lastIndex = 0
    var finished = false

    init(version: String) {
        self.version = version
    }

    deinit {
        guard isOpen else { return }
        let (version, lastIndex, finished) = (version, lastIndex, finished)
        Task { @MainActor in
            WhatsNewStore.shared.didDismiss(version: version, lastIndex: lastIndex, finished: finished)
        }
    }
}

#if DEBUG
    #Preview {
        Color.clear.sheet(isPresented: .constant(true)) {
            WhatsNewSheet(content: WhatsNewStore.shared.latest ?? WhatsNewContent(version: "1.3.0", items: []))
        }
    }
#endif
