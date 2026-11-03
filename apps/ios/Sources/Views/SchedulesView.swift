import SwiftUI

/// Schedules tab — a Transit-style list of every line with its next scheduled
/// departure per direction (swipe a row to flip direction). Favourites sit in
/// their own section on top (starred stations as live cards, then lines), then
/// all other lines; lines with nothing left today
/// collapse behind a "Not running today" toggle. Tapping a line opens its full
/// detail + timetable in a full-screen cover, reusing the map's `RouteSheet`.
/// A tapped line + the direction the row was showing, so the detail opens on the
/// matching page.
private struct LineEntry: Identifiable {
    let selection: RouteSelection
    let direction: Int
    var id: Int {
        selection.routeId
    }
}

struct SchedulesView: View {
    /// "View on map" tapped inside the detail cover — the cover is already
    /// dismissed; the host switches to the map with the line selected.
    let onShowMap: (RouteSelection) -> Void
    /// A bus tapped in a starred station's sheet — the host shows it on the map.
    let onShowArrival: (StopArrival) -> Void

    @EnvironmentObject private var repository: TransitDataRepository
    @EnvironmentObject private var favorites: FavoritesManager
    @Environment(FavoriteStationsStore.self) private var favoriteStations
    @StateObject private var vm = SchedulesViewModel()
    @StateObject private var stationFeed = FavoriteStationsFeed()

    @State private var selected: LineEntry?
    @State private var station: PlainStop?
    @State private var showNotRunning = false
    /// Bumped when the board's first row should peek its carousel.
    @State private var peekTrigger = 0
    @AppStorage("schedules.visits") private var visits = 0
    @AppStorage("schedules.carouselDiscovered") private var carouselDiscovered = false

    var body: some View {
        Group {
            if !repository.hasLines, repository.isOffline {
                offline
            } else {
                list
            }
        }
        .fullScreenCover(item: $selected) { entry in
            LineDetailView(
                selection: entry.selection,
                initialDirection: entry.direction,
                onShowMap: { selection in
                    selected = nil // dismiss the cover stack before leaving the tab
                    onShowMap(selection)
                }
            ) { selected = nil }
        }
        .stationSheet($station, from: .favorites, onSelectArrival: onShowArrival)
        .task(id: listedStations.map(\.stopId)) { await stationFeed.follow(listedStations.map(\.stopId)) }
        .task(id: repository.recoveryToken) {
            vm.bind(repository: repository)
            await vm.loadAll()
        }
        .sensoryFeedback(.selection, trigger: selected?.id)
        .onAppear(perform: countVisit)
    }

    private var list: some View {
        let board = board
        return ScrollView {
            LazyVStack(spacing: 0) {
                title
                if repository.hasLines {
                    lines(board)
                } else {
                    // the favourites are known on the phone, so the section above
                    // "All lines" already has its final shape while lines sync
                    favoritesSection { ScheduleRowsSkeleton(count: favorites.listed.count) }
                    header("All lines")
                    ScheduleRowsSkeleton()
                }
            }
            .animation(Skeleton.crossfade, value: repository.hasLines)
        }
        // headerless like Search: rows dissolve under the status bar instead of
        // collapsing the title into a navigation bar
        .topFade()
        .contentShape(.rect)
    }

    @ViewBuilder
    private func lines(_ board: Board) -> some View {
        let firstRouteId = (board.favorites.first ?? board.running.first)?.routeId
        favoritesSection { rows(board.favorites, peeking: firstRouteId) }
        header("All lines")
        rows(board.running, peeking: firstRouteId)
        if !board.notRunning.isEmpty {
            notRunningToggle(count: board.notRunning.count)
            if showNotRunning {
                rows(board.notRunning)
            }
        }
    }

    /// Starred stations, then the favourite lines, or the hint when nothing is
    /// starred: the same shape whether the lines have synced or not.
    @ViewBuilder
    private func favoritesSection(@ViewBuilder lines: () -> some View) -> some View {
        header("Favorites")
        stationRows
        if favorites.listed.isEmpty {
            if listedStations.isEmpty {
                StatusView.noFavorites
                    .padding(.horizontal)
            }
        } else {
            lines()
        }
    }

    private var listedStations: [FavoriteStation] {
        #if DEBUG
            if DebugOverrides.shared.hidesScheduleStations {
                return []
            }
        #endif
        return favoriteStations.listed
    }

    private var stationRows: some View {
        ForEach(listedStations) { favorite in
            FavoriteStationRow(station: favorite, model: stationFeed.model(for: favorite.stopId)) {
                station = PlainStop(favorite: favorite, in: repository.allStops)
            }
            Divider()
        }
    }

    private var title: some View {
        Text("Schedules")
            .font(.largeTitle.bold())
            .frame(maxWidth: .infinity, alignment: .leading)
        #if DEBUG
            .overlay(alignment: .trailing) {
                // dev-only: replay the first row's carousel hint
                Button("Replay hint", systemImage: "arrow.counterclockwise") { peekTrigger += 1 }
                    .font(.subheadline.weight(.semibold))
            }
        #endif
            .padding(.horizontal)
            .padding(.top, DS.Space.s)
            .padding(.bottom, DS.Space.s)
            .accessibilityAddTraits(.isHeader)
    }

    private var offline: some View {
        StatusView.offline {
            Task {
                await repository.recover()
                await vm.loadAll()
            }
        }
        .frame(maxHeight: .infinity)
    }

    /// Hints on the first visit and every third one after, until a row has
    /// been swiped — a reminder, not a nag.
    private func countVisit() {
        visits += 1
        if !carouselDiscovered, visits % 3 == 1 {
            peekTrigger += 1
        }
    }

    private func notRunningToggle(count: Int) -> some View {
        Button {
            withAnimation(DS.Motion.snappy) { showNotRunning.toggle() }
        } label: {
            HStack(spacing: DS.Space.s) {
                Text("Not running today (\(count))")
                    .font(.subheadline.weight(.semibold))
                Image(systemName: "chevron.down")
                    .font(.caption.weight(.bold))
                    .rotationEffect(.degrees(showNotRunning ? 180 : 0))
                Spacer()
            }
            .foregroundStyle(.secondary)
            .padding(.horizontal)
            .padding(.vertical, DS.Space.l)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .sensoryFeedback(.selection, trigger: showNotRunning)
    }

    private func rows(_ routes: [Route], peeking peekRouteId: Int? = nil) -> some View {
        ForEach(routes, id: \.routeId) { route in
            ScheduleRouteRow(
                route: route,
                summary: vm.summary(for: route.routeId),
                isLoaded: vm.isLoaded(route.routeId),
                onSelect: { direction in
                    selected = LineEntry(selection: RouteSelection(route: route), direction: direction)
                },
                peekTrigger: route.routeId == peekRouteId ? peekTrigger : nil
            )
            .task(id: repository.recoveryToken) { await vm.load(route: route) }
            Divider()
        }
    }

    private func header(_ title: LocalizedStringKey) -> some View {
        ListSectionHeader(title: title)
            .padding(.horizontal)
            .padding(.top, DS.Space.l)
            .padding(.bottom, DS.Space.s)
    }

    /// The board's groups: favourite lines, then the rest split at the fold.
    /// Lines with a departure still ahead today stay on the board; the rest
    /// (no timetable, or finished for the day) collapse behind the "Not running
    /// today" toggle. Unloaded lines count as running so the board doesn't jump
    /// while summaries stream in.
    private struct Board {
        let favorites: [Route]
        let running: [Route]
        let notRunning: [Route]
    }

    /// Worked out once per render: every repository update re-renders this
    /// view, so each line's next departure is looked up once, not per comparison.
    private var board: Board {
        let now = Date().minutesOfDay
        let favoriteIds = favorites.favoriteIds
        var soonest: [Int: Int] = [:]
        for route in repository.routes {
            soonest[route.routeId] = vm.summary(for: route.routeId)?.directions
                .compactMap { $0.next(after: now)?.minutesOfDay }
                .min()
        }
        let sorted = sortedBySoonest(repository.routes, soonest: soonest)
        let others = sorted.filter { !favoriteIds.contains($0.routeId) }
        let isDone = { (route: Route) in vm.isLoaded(route.routeId) && soonest[route.routeId] == nil }
        return Board(
            favorites: sorted.filter { favoriteIds.contains($0.routeId) },
            running: others.filter { !isDone($0) },
            notRunning: others.filter(isDone)
        )
    }

    /// Soonest next departure first; lines with nothing left today (or no
    /// service) sink to the bottom. Alphabetical within ties, so the order is
    /// stable before summaries load and among the sunk rows.
    private func sortedBySoonest(_ routes: [Route], soonest: [Int: Int]) -> [Route] {
        routes.sorted { a, b in
            switch (soonest[a.routeId], soonest[b.routeId]) {
            case let (m?, n?) where m != n: m < n
            case (.some, nil): true
            case (nil, .some): false
            default: a.shortName.localizedStandardCompare(b.shortName) == .orderedAscending
            }
        }
    }
}

/// The board's rows before the lines sync: enough to overflow the screen, so
/// the page scrolls as it will.
struct ScheduleRowsSkeleton: View {
    var count = 12

    var body: some View {
        SkeletonRows(count: count) { index in
            VStack(spacing: 0) {
                ScheduleRowSkeleton(index: index)
                Divider()
            }
        }
    }
}
