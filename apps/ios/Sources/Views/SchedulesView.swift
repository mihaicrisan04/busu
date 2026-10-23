import SwiftUI

/// Schedules tab — a Transit-style list of every line with its next scheduled
/// departure per direction (swipe a row to flip direction). Favourites sit in
/// their own section on top, then all other lines; lines with nothing left today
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

    @EnvironmentObject private var repository: TransitDataRepository
    @EnvironmentObject private var favorites: FavoritesManager
    @StateObject private var vm = SchedulesViewModel()

    @State private var selected: LineEntry?
    @State private var showNotRunning = false
    /// Bumped when the board's first row should peek its carousel.
    @State private var peekTrigger = 0
    @AppStorage("schedules.visits") private var visits = 0
    @AppStorage("schedules.carouselDiscovered") private var carouselDiscovered = false

    var body: some View {
        Group {
            if repository.routes.isEmpty {
                ContentUnavailableView("Loading lines…", systemImage: "clock")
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
        .task {
            vm.bind(repository: repository)
            await vm.loadAll()
        }
        .sensoryFeedback(.selection, trigger: selected?.id)
        .onAppear(perform: countVisit)
    }

    private var list: some View {
        let (running, notRunning) = partitionedOthers
        let firstRouteId = (favoriteRoutes.first ?? running.first)?.routeId
        return ScrollView {
            LazyVStack(spacing: 0) {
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
                if !favoriteRoutes.isEmpty {
                    header("Favorites")
                    rows(favoriteRoutes, peeking: firstRouteId)
                }
                header("All lines")
                rows(running, peeking: firstRouteId)
                if !notRunning.isEmpty {
                    notRunningToggle(count: notRunning.count)
                    if showNotRunning {
                        rows(notRunning)
                    }
                }
            }
        }
        // headerless like Search: rows dissolve under the status bar instead of
        // collapsing the title into a navigation bar
        .topFade()
        .contentShape(.rect)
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
                summary: vm.summaries[route.routeId],
                isLoaded: vm.isLoaded(route.routeId),
                onSelect: { direction in
                    selected = LineEntry(selection: RouteSelection(route: route), direction: direction)
                },
                peekTrigger: route.routeId == peekRouteId ? peekTrigger : nil
            )
            .task { await vm.load(route: route) }
            Divider()
        }
    }

    private func header(_ title: LocalizedStringKey) -> some View {
        ListSectionHeader(title: title)
            .padding(.horizontal)
            .padding(.top, DS.Space.l)
            .padding(.bottom, DS.Space.s)
    }

    private var favoriteRoutes: [Route] {
        sortedBySoonest(repository.routes.filter { favorites.favoriteIds.contains($0.routeId) })
    }

    private var otherRoutes: [Route] {
        sortedBySoonest(repository.routes.filter { !favorites.favoriteIds.contains($0.routeId) })
    }

    /// Splits the sorted non-favourites at the fold: lines with a departure still
    /// ahead today stay on the board; the rest (no timetable, or finished for the
    /// day) collapse behind the "Not running today" toggle. Unloaded lines count
    /// as running so the board doesn't jump while summaries stream in.
    private var partitionedOthers: (running: [Route], notRunning: [Route]) {
        let now = Date().minutesOfDay
        func isDone(_ route: Route) -> Bool {
            guard vm.isLoaded(route.routeId) else { return false }
            let directions = vm.summaries[route.routeId]?.directions ?? []
            return !directions.contains { $0.next(after: now) != nil }
        }
        let routes = otherRoutes
        let running = routes.filter { !isDone($0) }
        let notRunning = routes.filter(isDone)
        return (running, notRunning)
    }

    /// Soonest next departure first; lines with nothing left today (or no
    /// service) sink to the bottom. Alphabetical within ties, so the order is
    /// stable before summaries load and among the sunk rows.
    private func sortedBySoonest(_ routes: [Route]) -> [Route] {
        let now = Date().minutesOfDay
        func next(_ route: Route) -> Int? {
            vm.summaries[route.routeId]?.directions
                .compactMap { $0.next(after: now)?.minutesOfDay }
                .min()
        }
        return routes.sorted { a, b in
            let byName = a.shortName.localizedStandardCompare(b.shortName) == .orderedAscending
            switch (next(a), next(b)) {
            case let (m?, n?): return m == n ? byName : m < n
            case (.some, nil): return true
            case (nil, .some): return false
            case (nil, nil): return byName
            }
        }
    }
}
