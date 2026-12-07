import SwiftUI

/// Dial-a-line search shown in the bottom-right search tab. A keypad builds a
/// query; matching lines update live above it as premium tappable cards.
/// Matching is fuzzy and order-independent — typing "31M" finds "M31". A
/// Lines | Stations switch on top swaps the keypad for a station name search.
/// A picked line or station opens on the map; the query stays for coming back.
struct SearchView: View {
    @Environment(TransitDataRepository.self) private var repository
    @EnvironmentObject private var favorites: FavoritesManager
    /// A found line tapped — the host opens it on the map.
    let onShowLine: (Route) -> Void
    /// A found station tapped — the host opens it on the map.
    let onShowStation: (PlainStop) -> Void
    /// Lines or Stations; the host owns it so "Find a station" can open Stations.
    @Binding var mode: Mode

    enum Mode {
        case lines, stations
    }

    @State private var query = ""
    /// Scrolling the results tucks the dial away (keyboard-style) so the list
    /// gets the height; tapping the query bar — or clearing the query — brings
    /// it back.
    @State private var dialHidden = false
    /// Live drag offset while pulling the dial down from the query bar; the pad
    /// follows the finger and commits or springs back on release.
    @State private var dialDrag: CGFloat = 0
    @State private var dialHeight: CGFloat = 0
    /// Crossing the commit threshold mid-drag ticks once each way.
    @State private var dragPastBreakpoint = false
    /// Every keystroke reshapes the list, so it starts again from the top —
    /// otherwise a few matches can sit above a list scrolled further down.
    @State private var resultsPosition = ScrollPosition(edge: .top)
    @State private var matchCache = LineMatchCache()

    /// The only non-digit prefixes Cluj line short names actually use.
    private let letterKeys = ["B", "M", "N", "P", "S"]

    /// Fast ease-out for the dial show/hide — it must keep up with the scroll
    /// gesture, not trail it on a long spring.
    private let dialAnimation: Animation = .easeOut(duration: 0.2)

    var body: some View {
        let _: Void = RenderProbe.hit("SearchView")
        VStack(spacing: 0) {
            modePicker
            // both stay built, so switching shows each as it was left
            ZStack {
                lineSearch.visible(mode == .lines)
                StationSearchView(isActive: mode == .stations, onSelect: onShowStation)
                    .visible(mode == .stations)
            }
        }
        .background(Color(.systemGroupedBackground))
        .sensoryFeedback(.selection, trigger: mode)
        .fontDesign(.rounded)
    }

    /// Opaque, so rows the list stops drawing under it never show through.
    private var modePicker: some View {
        Picker("Search", selection: $mode) {
            Text("Lines").tag(Mode.lines)
            Text("Stations").tag(Mode.stations)
        }
        .pickerStyle(.segmented)
        .labelsHidden()
        .padding(.horizontal)
        .padding(.top, DS.Space.s)
        // ends at the switch's own bottom edge, so rows slide under the switch
        .background(Color(.systemGroupedBackground).ignoresSafeArea(edges: .top))
        .zIndex(1)
    }

    private var lineSearch: some View {
        VStack(spacing: 0) {
            results
                .overlay(alignment: .bottom) { queryBar }
            dialSlot
        }
        .onChange(of: query) { _, newValue in
            resultsPosition.scrollTo(edge: .top)
            if newValue.isEmpty {
                withAnimation(dialAnimation) { dialHidden = false }
            }
        }
        // a query that stays fruitless for a moment is a line people expect
        // but can't find — not every keystroke on the way to a real one
        .task(id: query) {
            guard !query.isEmpty, !repository.routes.isEmpty, matches.isEmpty else { return }
            try? await Task.sleep(for: .seconds(2))
            if !Task.isCancelled {
                Telemetry.track(.searchNoResults(query: query))
            }
        }
        .sensoryFeedback(.selection, trigger: query)
        // barely-there taps: when the dial settles hidden/shown (chevron key,
        // drag commit, scroll tuck, raise), and when a live drag crosses the
        // commit threshold either way — but not on the post-release reset
        .sensoryFeedback(.impact(weight: .light, intensity: 0.4), trigger: dialHidden)
        .sensoryFeedback(.impact(weight: .light, intensity: 0.3), trigger: dragPastBreakpoint) { _, _ in dialDrag > 0 }
    }

    // MARK: - Dial slot

    /// The pad lives in a slot that clips at the tab bar edge. Hiding it — by
    /// drag, chevron or scroll — shrinks the slot while the pad stays anchored
    /// to its top, so the keys always slide under the edge instead of drifting
    /// across the glass tab bar; the freed height goes back to the results live.
    private var dialSlot: some View {
        ZStack(alignment: .top) {
            if !dialHidden {
                DialPad(
                    letterKeys: letterKeys,
                    onKey: { query.append($0) },
                    onDelete: {
                        if !query.isEmpty {
                            query.removeLast()
                        }
                    },
                    onDismiss: {
                        withAnimation(dialAnimation) { dialHidden = true }
                    }
                )
                .padding(.horizontal)
                .padding(.bottom, DS.Space.s)
                .onGeometryChange(for: CGFloat.self, of: { $0.size.height }) { dialHeight = $0 }
                .transition(.identity)
            }
        }
        // full width even while empty — otherwise the slot widens from zero as
        // the pad appears and every key stretches in sideways
        .frame(maxWidth: .infinity)
        .frame(height: dialHidden || dialHeight == 0 ? nil : max(dialHeight - dialDrag, 0), alignment: .top)
        .clipped()
    }

    // MARK: - Results (headerless — rows fade out at both edges)

    private var results: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: DS.Space.s) {
                if !repository.hasLines {
                    if repository.isOffline {
                        offline
                    } else {
                        LineCardsSkeleton()
                    }
                } else if query.isEmpty {
                    ListSectionHeader(title: "Favorites")
                    if favoriteRoutes.isEmpty {
                        StatusView.noFavorites
                    } else {
                        cards(favoriteRoutes, section: "favorites")
                    }
                    ListSectionHeader(title: "All lines").padding(.top, DS.Space.s)
                    cards(matches, section: "all")
                } else if matches.isEmpty {
                    noMatches
                } else {
                    cards(matches, section: "results")
                }
            }
            .padding(.horizontal)
            .padding(.top, SearchChrome.resultsTopInset)
            .padding(.bottom, SearchChrome.resultsBottomInset(barHeight: SearchChrome.queryBarHeight))
            .animation(Skeleton.crossfade, value: repository.hasLines)
        }
        .frame(maxHeight: .infinity)
        .scrollPosition($resultsPosition)
        .onScrollPhaseChange { _, newPhase, context in
            let scrollable = context.geometry.contentSize.height > context.geometry.containerSize.height
            if newPhase == .interacting, scrollable {
                withAnimation(dialAnimation) { dialHidden = true }
            }
        }
        .searchResultsFade(barHeight: SearchChrome.queryBarHeight)
    }

    /// Favourites also appear under "All lines", so a bare routeId would repeat
    /// inside the one LazyVStack — duplicate identities make lazy rows vanish
    /// while scrolling. The section prefix keeps every row id unique.
    private func cards(_ routes: [Route], section: String) -> some View {
        ForEach(routes.map { CardEntry(id: "\(section)-\($0.routeId)", route: $0) }) { entry in
            LineCard(route: entry.route) {
                Telemetry.track(.searchLineSelected(query: query, line: entry.route.shortName))
                onShowLine(entry.route)
            }
        }
    }

    private struct CardEntry: Identifiable {
        let id: String
        let route: Route
    }

    private var noMatches: some View {
        StatusView.noMatch(query)
            // a new query is a new answer: re-run the entrance
            .id(query)
    }

    private var offline: some View {
        StatusView.offline {
            Task { await repository.recover() }
        }
    }

    // MARK: - Query bar

    /// The query as free text on the page — no box — floating over the list's
    /// bottom edge, where the rows have already dissolved beneath it.
    private var queryBar: some View {
        Text(query.isEmpty ? String(localized: "Type a line") : query)
            .font(SearchChrome.queryFont)
            .foregroundStyle(query.isEmpty ? .secondary : .primary)
            .padding(.horizontal, 44)
            .frame(maxWidth: .infinity)
            .frame(height: SearchChrome.queryBarHeight)
            .overlay(alignment: .trailing) {
                if !query.isEmpty {
                    ClearQueryButton(query: $query)
                }
            }
            .padding(.horizontal)
            .padding(.bottom, SearchChrome.queryBarInset)
            .contentShape(.rect)
            .onTapGesture {
                withAnimation(dialAnimation) { dialHidden = false }
            }
            .gesture(dialDragGesture)
            .accessibilityAddTraits(.isButton)
            .accessibilityHint("Shows the keypad")
    }

    /// Drag the query bar to move the dial like the system keyboard: down past
    /// half the pad's height (or a quick flick) tucks it away, anything less
    /// springs back; a short upward pull raises it while hidden. Global
    /// coordinate space is load-bearing: the bar itself moves with the shrinking
    /// layout, so a local-space translation feeds back into itself and jitters.
    private var dialDragGesture: some Gesture {
        DragGesture(minimumDistance: 5, coordinateSpace: .global)
            .onChanged { value in
                if dialHidden {
                    if value.translation.height < -24 {
                        withAnimation(dialAnimation) { dialHidden = false }
                    }
                } else {
                    dialDrag = max(value.translation.height, 0)
                    dragPastBreakpoint = dialDrag > dialHeight / 2
                }
            }
            .onEnded { value in
                guard !dialHidden else { return }
                let flungDown = value.velocity.height > 500
                withAnimation(dialAnimation) {
                    if dragPastBreakpoint || flungDown {
                        dialHidden = true
                    }
                    dialDrag = 0
                }
                dragPastBreakpoint = false
            }
    }

    // MARK: - Matching

    private var favoriteRoutes: [Route] {
        favorites.listed.compactMap { repository.route(for: $0.routeId) }
    }

    private var matches: [Route] {
        matchCache.matches(in: repository.routes, query: query)
    }
}

/// The lines matching the query, worked out once per query: dragging the
/// keypad redraws this screen every frame, and sorting every line by name is
/// too slow for that. A reference held in `@State`, so reading it in `body`
/// never invalidates anything.
private final class LineMatchCache {
    private var routes: [Route] = []
    private var sorted: [Route] = []
    private var query: String?
    private var matches: [Route] = []

    func matches(in routes: [Route], query: String) -> [Route] {
        if routes != self.routes {
            self.routes = routes
            sorted = routes.sorted { $0.shortName.localizedStandardCompare($1.shortName) == .orderedAscending }
            self.query = nil
        }
        if query != self.query {
            self.query = query
            matches = RouteMatching.filter(sorted, query: query)
        }
        return matches
    }
}

/// `LineCard`'s geometry in blocks — what Search shows until the lines sync.
struct LineCardsSkeleton: View {
    var count = 8

    var body: some View {
        SkeletonRows(count: count) { index in
            HStack(spacing: DS.Space.card) {
                SkeletonLineNumber(size: 28, index: index)
                    .frame(width: 64, alignment: .leading)
                VStack(alignment: .leading, spacing: 2) {
                    SkeletonText(font: .headline, height: 11, fraction: Skeleton.width(index))
                    SkeletonText(font: .caption, height: 8, width: index.isMultiple(of: 2) ? 40 : 64)
                }
                Spacer(minLength: DS.Space.s)
            }
            .padding(.horizontal, DS.Space.card)
            .padding(.vertical, DS.Space.m)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
            .litCard(cornerRadius: DS.Radii.card)
        }
    }
}
