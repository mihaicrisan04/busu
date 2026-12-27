import CoreLocation
import SwiftUI

/// Search's Stations mode. Until a name is typed: the stations nearest the
/// phone (when location is already allowed) and the starred ones, each with
/// its next buses live, then every station with the lines that stop there.
/// Typed, the first matches show their buses live too and where they go, the
/// rest their lines. The name field floats over the bottom edge like the line
/// query, on the system keyboard. Picking a station opens its arrivals sheet.
struct StationSearchView: View {
    /// Shown, not just built: built with Search, so the list and the first
    /// rows' buses are ready before Stations is picked.
    let isActive: Bool
    /// Bumped when Search is tapped again while open: the field takes focus.
    let retaps: Int
    let onSelect: (PlainStop) -> Void

    @Environment(TransitDataRepository.self) private var repository
    @Environment(FavoriteStationsStore.self) private var favoriteStations
    @State private var query = ""
    /// Lines per stop for every station, fetched in one batch the repository caches.
    @State private var lines: [Int: [ConnectingRoute]] = [:]
    @State private var linesFailed = false
    /// The stations `lines` was fetched for.
    @State private var stopsWithLines: [PlainStop] = []
    /// Every station by name, built once per load instead of on every keystroke.
    @State private var all: [StationResult] = []
    /// Each section's rows, built when its data changes: the repository's live
    /// updates re-render this view every few seconds, even while it's hidden.
    @State private var allRows: [StationRow] = []
    @State private var nearbyRows: [StationRow] = []
    @State private var starredRows: [StationRow] = []
    @State private var liveMatchRows: [StationRow] = []
    @State private var matchRows: [StationRow] = []
    /// How many of All stations, or of the matches past the live ones, are
    /// laid out: a page more as the list nears its end.
    @State private var limit = StationPaging.pageSize
    @FocusState private var focused: Bool
    /// A new query starts the list again from the top.
    @State private var position = ScrollPosition(edge: .top)
    @State private var location = LocationService()
    /// Where walks count from: a fix in Cluj, moved on only every few dozen
    /// metres so the lists don't reshuffle on every fix.
    @State private var origin: CLLocation?
    @StateObject private var feed = LiveStationsFeed()

    /// Matches past these show their lines, not live buses, so typing keeps
    /// the number of live subscriptions small.
    private static let liveMatches = 6
    private static let nearbyCount = 3

    private var isQueryEmpty: Bool {
        query.trimmingCharacters(in: .whitespaces).isEmpty
    }

    /// The stations showing their buses, each once.
    private var liveStopIds: [Int] {
        let rows = isQueryEmpty ? nearbyRows + starredRows : liveMatchRows
        var seen = Set<Int>()
        return rows.map(\.stop.stopId).filter { seen.insert($0).inserted }
    }

    var body: some View {
        let _: Void = RenderProbe.hit("StationSearchView")
        ScrollView {
            LazyVStack(alignment: .leading, spacing: DS.Space.s) { content }
                .padding(.horizontal)
                .padding(.top, SearchChrome.resultsTopInset)
                .padding(.bottom, SearchChrome.resultsBottomInset(barHeight: SearchChrome.queryBoxHeight))
                .animation(Skeleton.crossfade, value: repository.allStops.isEmpty)
        }
        .frame(maxHeight: .infinity)
        // unfocusing slides the keyboard down; the built-in dismiss drops it at once
        .scrollDismissesKeyboard(.never)
        .onScrollPhaseChange { _, phase in
            if phase == .interacting {
                focused = false
            }
        }
        .scrollPosition($position)
        .searchResultsFade(barHeight: SearchChrome.queryBoxHeight)
        .overlay(alignment: .bottom) { field }
        .onChange(of: query) {
            position.scrollTo(edge: .top)
            limit = StationPaging.pageSize
            search()
        }
        .onChange(of: favoriteStations.listed) { findStarred() }
        // stations typed past within a keystroke or two never subscribe
        .following(liveStopIds, in: feed, after: .milliseconds(250))
        // offline the saved stations are listed without lines, so a recovery asks for those again
        .task(id: StationsLoad(stops: repository.allStops, recovery: repository.recoveryToken)) { await load() }
        .onChange(of: isActive) { focused = isActive }
        .onChange(of: retaps) {
            if isActive {
                focused = true
            }
        }
        .onAppear {
            focused = isActive
            if LocationService.isAuthorized {
                location.start()
            }
        }
        .onDisappear { location.stop() }
        .onChange(of: location.latest) { _, fix in
            guard let fix, LocationService.isInCluj(fix.coordinate),
                  origin.map({ fix.distance(from: $0) > 25 }) ?? true else { return }
            origin = fix
            findNearby()
        }
        .sensoryFeedback(.selection, trigger: query)
    }

    private func load() async {
        let stops = repository.allStops
        guard stops != stopsWithLines else { return }
        await listAll() // names first; the lines fill in when they arrive
        guard !Task.isCancelled else { return }
        linesFailed = false
        let routes = await repository.fetchStopRoutes(stopIds: stops.map(\.stopId))
        guard !Task.isCancelled else { return }
        linesFailed = routes == nil
        guard let routes else { return }
        lines = routes
        stopsWithLines = stops
        await listAll()
    }

    /// Sorting and matching a thousand names is too slow for the main thread.
    private func listAll() async {
        let stops = repository.allStops
        let lines = lines
        let results = await Task.detached(priority: .userInitiated) {
            StationMatching.results(StationMatching.sortedByName(stops), lines: lines)
        }.value
        guard !Task.isCancelled else { return }
        all = results
        allRows = StationRow.rows(all, section: "all")
        search()
        findNearby()
        findStarred()
    }

    private func findNearby() {
        guard let origin else { return }
        let nearest = all
            .map { (result: $0, walk: Walk(from: origin, to: $0.stop)) }
            .sorted { $0.walk.meters < $1.walk.meters }
            .prefix(Self.nearbyCount)
            .map(\.result)
        nearbyRows = StationRow.rows(nearest, section: "nearby")
    }

    private func findStarred() {
        let byId = Dictionary(all.map { ($0.id, $0) }) { first, _ in first }
        starredRows = StationRow.rows(favoriteStations.listed.compactMap { byId[$0.stopId] }, section: "favorites")
    }

    private func walk(to stop: PlainStop) -> Walk? {
        origin.map { Walk(from: $0, to: stop) }
    }

    private func search() {
        let matches = StationMatching.filter(all, query: query)
        liveMatchRows = StationRow.rows(matches.prefix(Self.liveMatches), section: "live")
        matchRows = StationRow.rows(matches.dropFirst(Self.liveMatches), section: "results")
    }

    @ViewBuilder
    private var content: some View {
        if repository.allStops.isEmpty {
            if repository.isOffline {
                StatusView.offline { Task { await repository.recover() } }
            } else {
                StationRowsSkeleton()
            }
        } else if isQueryEmpty {
            if !nearbyRows.isEmpty {
                ListSectionHeader(title: "Nearby")
                liveRows(nearbyRows)
            }
            if !starredRows.isEmpty {
                ListSectionHeader(title: "Favorites").padding(.top, nearbyRows.isEmpty ? 0 : DS.Space.s)
                liveRows(starredRows)
            }
            if !nearbyRows.isEmpty || !starredRows.isEmpty {
                ListSectionHeader(title: "All stations").padding(.top, DS.Space.s)
            }
            pagedRows(allRows)
        } else if liveMatchRows.isEmpty {
            StatusView.noStation(query).id(query)
        } else {
            liveRows(liveMatchRows, showsDestinations: true)
            pagedRows(matchRows)
        }
    }

    private func liveRows(_ rows: [StationRow], showsDestinations: Bool = false) -> some View {
        ForEach(rows) { row in
            LiveStationRow(
                stop: row.stop,
                model: feed.model(for: row.stop.stopId),
                walk: walk(to: row.stop),
                showsDestinations: showsDestinations
            ) {
                onSelect(row.stop)
            }
            .equatable()
        }
    }

    /// The first `limit` rows; showing one near the end lays out the next page.
    private func pagedRows(_ rows: [StationRow]) -> some View {
        ForEach(rows.prefix(limit)) { row in
            StationResultRow(result: row.result, linesLoading: lines.isEmpty && !linesFailed) { onSelect(row.stop) }
                .equatable()
                .onAppear {
                    limit = StationPaging.limit(afterShowing: row.position, current: limit, total: rows.count)
                }
        }
    }

    /// A text field in a box, set like the line query, floating over the
    /// list's bottom edge.
    private var field: some View {
        HStack(spacing: DS.Space.s) {
            TextField("Type a station", text: $query)
                .font(SearchChrome.queryFont)
                .focused($focused)
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
                .submitLabel(.search)
            if !query.isEmpty {
                ClearQueryButton(query: $query)
            }
        }
        .padding(.horizontal, DS.Space.card)
        .frame(height: SearchChrome.queryBoxHeight)
        .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
        .padding(.horizontal)
        .padding(.bottom, SearchChrome.queryBarInset)
    }
}

/// What the list loads for: new stations, or another try at lines that failed.
private struct StationsLoad: Equatable {
    let stops: [PlainStop]
    let recovery: Int
}

/// A station result: its name and as many of the lines that stop there as fit
/// one row, so every result is the same height.
private struct StationResultRow: View, Equatable {
    let result: StationResult
    /// The lines per station are still on their way: chips show as blocks.
    let linesLoading: Bool
    let action: () -> Void

    /// The action is a new closure on every parent render, doing the same thing.
    static func == (lhs: Self, rhs: Self) -> Bool {
        lhs.result == rhs.result && lhs.linesLoading == rhs.linesLoading
    }

    var body: some View {
        StationCard(action: action) {
            VStack(alignment: .leading, spacing: DS.Space.s) {
                StationName(name: result.stop.stopName)
                if linesLoading, result.lines.isEmpty {
                    StationChipsSkeleton(index: result.id)
                } else {
                    FlowLayout(spacing: 6, maxRows: 1) {
                        ForEach(result.lines) { route in
                            ConnectingRouteLabel(route: route)
                        }
                    }
                    .clipped()
                }
            }
        }
    }
}

/// A station with its next buses live (`BusStrip`), starred lines first:
/// its name and how far a walk it is, or, for a typed match, its name over
/// where its buses go, so same-named stops on either side of the street tell
/// apart. The list keeps its station subscribed (`LiveStationsFeed`).
private struct LiveStationRow: View, Equatable {
    let stop: PlainStop
    let model: StopArrivalsModel
    let walk: Walk?
    var showsDestinations = false
    let action: () -> Void

    /// The action is a new closure on every parent render, doing the same thing.
    static func == (lhs: Self, rhs: Self) -> Bool {
        lhs.stop == rhs.stop && lhs.model === rhs.model && lhs.walk == rhs.walk
            && lhs.showsDestinations == rhs.showsDestinations
    }

    @EnvironmentObject private var favorites: FavoritesManager

    var body: some View {
        StationCard(action: action) {
            TimelineView(StationLine.clock) { context in
                let lines = model.lines(at: context.date, starred: favorites.favoriteIds)
                VStack(alignment: .leading, spacing: DS.Space.xs) {
                    if showsDestinations {
                        StationName(name: stop.stopName)
                        subtitle(lines)
                    } else {
                        HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
                            StationName(name: stop.stopName)
                                .layoutPriority(1)
                            if let walk {
                                ViewThatFits(in: .horizontal) {
                                    ForEach(walk.descriptions, id: \.self) { Text($0) }
                                }
                                .modifier(StationDetailStyle())
                            }
                        }
                    }
                    BusStrip(lines: lines, isLoading: !model.hasLoaded)
                }
            }
        }
    }

    /// "to Clăbucet, Bucium, VIVO · 2 min walk", a line tall even while empty.
    private func subtitle(_ lines: [StationLine]) -> some View {
        let parts = [StationLine.destinationsText(StationLine.destinations(lines)), walk?.short].compactMap(\.self)
        return ZStack(alignment: .leading) {
            Text(verbatim: " ")
            Text(verbatim: parts.joined(separator: " · "))
        }
        .modifier(StationDetailStyle())
    }
}

/// A station row's card: its content, then a chevron.
private struct StationCard<Content: View>: View {
    let action: () -> Void
    @ViewBuilder let content: Content

    var body: some View {
        Button(action: action) {
            HStack(spacing: DS.Space.s) {
                content.frame(maxWidth: .infinity, alignment: .leading)
                ListCardChevron()
            }
            .listCard()
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
    }
}

private struct StationName: View {
    let name: String

    var body: some View {
        Text(name)
            .font(.headline)
            .foregroundStyle(.primary)
            .lineLimit(1)
    }
}

/// A station's small grey second word: the walk, where its buses go.
private struct StationDetailStyle: ViewModifier {
    func body(content: Content) -> some View {
        content
            .font(.caption)
            .foregroundStyle(.secondary)
            .lineLimit(1)
    }
}

/// `StationResultRow`'s geometry in blocks, until the stop list loads.
struct StationRowsSkeleton: View {
    var body: some View {
        SkeletonRows(count: 6) { index in
            VStack(alignment: .leading, spacing: DS.Space.s) {
                SkeletonText(font: .headline, height: 11, fraction: Skeleton.width(index))
                StationChipsSkeleton(index: index)
            }
            .listCard()
        }
    }
}

/// A result's line chips as blocks, a few of varying width.
private struct StationChipsSkeleton: View {
    let index: Int

    var body: some View {
        HStack(spacing: 6) {
            ForEach(0 ..< 2 + index % 3, id: \.self) { chip in
                SkeletonText(font: .subheadline, height: 14, width: chip.isMultiple(of: 2) ? 34 : 44, cornerRadius: 7)
            }
        }
    }
}
