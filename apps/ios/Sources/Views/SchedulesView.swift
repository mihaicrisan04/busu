import SwiftUI
import TipKit

/// Schedules tab — a Transit-style list of every line with its next scheduled
/// departure per direction (swipe a row to flip direction). Favourites sit in
/// their own section on top (starred stations as live rows, then lines), then
/// all other lines; lines with nothing left today collapse behind a "Not
/// running today" toggle. A tapped line opens on the map, on the direction its
/// row was showing; a tapped station opens there too.
struct SchedulesView: View {
    /// A line tapped, with the direction its row was showing — the host opens it on the map.
    let onShowLine: (Route, Int) -> Void
    /// A starred station tapped — the host opens it on the map.
    let onShowStation: (PlainStop) -> Void

    @Environment(TransitDataRepository.self) private var repository
    @EnvironmentObject private var favorites: FavoritesManager
    @Environment(FavoriteStationsStore.self) private var favoriteStations
    @StateObject private var vm = SchedulesViewModel()
    @StateObject private var stationFeed = LiveStationsFeed()

    /// Bumped when the board's first row should peek its carousel.
    @State private var peekTrigger = 0
    @AppStorage("schedules.visits") private var visits = 0
    @AppStorage(ScheduleRouteRow.carouselDiscoveredKey) private var carouselDiscovered = false

    var body: some View {
        let _: Void = RenderProbe.hit("SchedulesView")
        Group {
            if !repository.hasLines, repository.isOffline {
                offline
            } else {
                list
            }
        }
        .following(listedStations.map(\.stopId), in: stationFeed)
        .task(id: repository.recoveryToken) {
            vm.bind(repository: repository)
            await vm.loadAll()
        }
        .onAppear(perform: countVisit)
    }

    private var list: some View {
        ScrollView {
            // the board re-sorts as departures pass, not on every repository update
            TimelineView(.everyMinute) { context in
                let clock = ServiceClock(context.date)
                LazyVStack(spacing: 0) {
                    title
                    favoritesHead
                    if repository.hasLines {
                        // no `.equatable()`: it would fold the rows into one child of the lazy stack
                        ScheduleBoard(
                            routes: repository.routes,
                            favoriteIds: favorites.favoriteIds,
                            minute: clock.minute,
                            peekTrigger: peekTrigger,
                            recoveryToken: repository.recoveryToken,
                            vm: vm,
                            onShowLine: onShowLine
                        )
                    } else {
                        // the favourites are known on the phone, so the section above
                        // "All lines" already has its final shape while lines sync
                        ScheduleRowsSkeleton(count: favorites.listed.count)
                        ScheduleSectionHeader(title: "All lines")
                        ScheduleRowsSkeleton()
                    }
                }
                .animation(Skeleton.crossfade, value: repository.hasLines)
                .onChange(of: clock.day, initial: true) { _, day in
                    Task { await vm.follow(day) }
                }
            }
        }
        // headerless like Search: rows dissolve under the status bar instead of
        // collapsing the title into a navigation bar
        .topFade()
        .contentShape(.rect)
    }

    /// Starred stations, or the hint when nothing is starred; the favourite
    /// lines follow on the board.
    @ViewBuilder
    private var favoritesHead: some View {
        ScheduleSectionHeader(title: "Favorites")
        // widgets are part of Busu+
        if PlusStore.shared.access.isEntitled {
            InlineTip(tip: WidgetTip())
                .padding(.horizontal)
                .padding(.bottom, DS.Space.s)
        }
        stationRows
        if favorites.listed.isEmpty, listedStations.isEmpty {
            StatusView.noFavorites
                .padding(.horizontal)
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
                onShowStation(PlainStop(favorite: favorite, in: repository.stopsById))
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
}

/// The line rows: favourite lines in full, then the first running lines with
/// the rest folded away, then the lines not running today. Equatable on what
/// it shows, so a live bus tick on the repository leaves the rows alone; it
/// still follows the timetables through `vm`.
private struct ScheduleBoard: View, Equatable {
    let routes: [Route]
    let favoriteIds: Set<Int>
    /// The service-day minute the board is sorted at (`ServiceClock.minute`).
    let minute: Int
    let peekTrigger: Int
    let recoveryToken: Int
    @ObservedObject var vm: SchedulesViewModel
    let onShowLine: (Route, Int) -> Void

    /// Running lines shown before the "All lines" fold.
    static let unfoldedCount = 8

    @State private var showAll = false
    @State private var showNotRunning = false

    static func == (lhs: Self, rhs: Self) -> Bool {
        lhs.routes == rhs.routes && lhs.favoriteIds == rhs.favoriteIds && lhs.minute == rhs.minute
            && lhs.peekTrigger == rhs.peekTrigger && lhs.recoveryToken == rhs.recoveryToken && lhs.vm === rhs.vm
    }

    var body: some View {
        let _: Void = RenderProbe.hit("ScheduleBoard")
        let board = board
        let firstRouteId = (board.favorites.first ?? board.running.first)?.routeId
        let unfolded = board.running.prefix(Self.unfoldedCount)
        let folded = board.running.dropFirst(Self.unfoldedCount)
        rows(board.favorites, peeking: firstRouteId)
        ScheduleSectionHeader(title: "All lines")
        rows(unfolded, peeking: firstRouteId)
        if !folded.isEmpty {
            ScheduleFoldToggle(title: "All lines (\(board.running.count))", isOpen: $showAll)
            if showAll {
                rows(folded)
            }
        }
        if !board.notRunning.isEmpty {
            ScheduleFoldToggle(title: "Not running today (\(board.notRunning.count))", isOpen: $showNotRunning)
            if showNotRunning {
                rows(board.notRunning)
            }
        }
    }

    private func rows(_ routes: some RandomAccessCollection<Route>, peeking peekRouteId: Int? = nil) -> some View {
        ForEach(routes, id: \.routeId) { route in
            ScheduleRouteRow(
                route: route,
                summary: vm.summary(for: route.routeId),
                isLoaded: vm.isLoaded(route.routeId),
                onSelect: { onShowLine(route, $0) },
                peekTrigger: route.routeId == peekRouteId ? peekTrigger : nil
            )
            .task(id: "\(recoveryToken)-\(vm.day.rawValue)") { await vm.load(route: route) }
            Divider()
        }
    }

    /// The board's groups: favourite lines, then the rest split at the fold.
    /// Lines with a departure still ahead today stay on the board; the rest
    /// (no timetable, or finished for the day) collapse behind the "Not running
    /// today" toggle. Unloaded lines count as running so the board doesn't jump
    /// while summaries stream in.
    private struct Groups {
        let favorites: [Route]
        let running: [Route]
        let notRunning: [Route]
    }

    /// Worked out once per render, so each line's next departure is looked up
    /// once, not per comparison.
    private var board: Groups {
        var soonest: [Int: Int] = [:]
        for route in routes {
            soonest[route.routeId] = vm.summary(for: route.routeId)?.directions
                .compactMap { $0.next(after: minute)?.serviceMinute }
                .min()
        }
        let sorted = sortedBySoonest(routes, soonest: soonest)
        let others = sorted.filter { !favoriteIds.contains($0.routeId) }
        let isDone = { (route: Route) in vm.isLoaded(route.routeId) && soonest[route.routeId] == nil }
        return Groups(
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

private struct ScheduleSectionHeader: View {
    let title: LocalizedStringKey

    var body: some View {
        ListSectionHeader(title: title)
            .padding(.horizontal)
            .padding(.top, DS.Space.l)
            .padding(.bottom, DS.Space.s)
    }
}

/// A row that folds a group of the board's lines away, with their count.
private struct ScheduleFoldToggle: View {
    let title: LocalizedStringKey
    @Binding var isOpen: Bool

    var body: some View {
        Button {
            withAnimation(DS.Motion.snappy) { isOpen.toggle() }
        } label: {
            HStack(spacing: DS.Space.s) {
                Text(title)
                    .font(.subheadline.weight(.semibold))
                Image(systemName: "chevron.down")
                    .font(.caption.weight(.bold))
                    .rotationEffect(.degrees(isOpen ? 180 : 0))
                Spacer()
            }
            .foregroundStyle(.secondary)
            .padding(.horizontal)
            .padding(.vertical, DS.Space.l)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .sensoryFeedback(.selection, trigger: isOpen)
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
