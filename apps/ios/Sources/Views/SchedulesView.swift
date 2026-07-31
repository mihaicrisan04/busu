import SwiftUI

/// Schedules tab — a Transit-style list of every line with its next scheduled
/// departure per direction (swipe a row to flip direction). Favourites sit in
/// their own section on top, then all other lines. Tapping a line opens its full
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
    @EnvironmentObject private var repository: TransitDataRepository
    @EnvironmentObject private var favorites: FavoritesManager
    @StateObject private var vm = SchedulesViewModel()

    @State private var selected: LineEntry?

    var body: some View {
        NavigationStack {
            Group {
                if repository.routes.isEmpty {
                    ContentUnavailableView("Loading lines…", systemImage: "clock")
                } else {
                    list
                }
            }
            .navigationTitle("Schedules")
        }
        .fullScreenCover(item: $selected) { entry in
            LineDetailView(selection: entry.selection, initialDirection: entry.direction) { selected = nil }
        }
        .task {
            vm.bind(repository: repository)
            await vm.loadAll()
        }
        .sensoryFeedback(.selection, trigger: selected?.id)
    }

    private var list: some View {
        ScrollView {
            LazyVStack(spacing: 0) {
                if !favoriteRoutes.isEmpty {
                    header("Favorites")
                    rows(favoriteRoutes)
                    header("All lines")
                }
                rows(otherRoutes)
            }
        }
    }

    private func rows(_ routes: [LocalRoute]) -> some View {
        ForEach(routes, id: \.routeId) { route in
            ScheduleRouteRow(
                route: route,
                summary: vm.summaries[route.routeId],
                isLoaded: vm.isLoaded(route.routeId),
                onSelect: { direction in
                    selected = LineEntry(selection: RouteSelection(route: route), direction: direction)
                }
            )
            .task { await vm.load(route: route) }
            Divider()
        }
    }

    private func header(_ title: LocalizedStringKey) -> some View {
        Text(title)
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal)
            .padding(.top, DS.Space.l)
            .padding(.bottom, DS.Space.s)
    }

    private var favoriteRoutes: [LocalRoute] {
        let favIds = Set(favorites.favorites.map(\.routeId))
        return sortedBySoonest(repository.routes.filter { favIds.contains($0.routeId) })
    }

    private var otherRoutes: [LocalRoute] {
        let favIds = Set(favorites.favorites.map(\.routeId))
        return sortedBySoonest(repository.routes.filter { !favIds.contains($0.routeId) })
    }

    /// Soonest next departure first; lines with nothing left today (or no
    /// service) sink to the bottom. Alphabetical within ties, so the order is
    /// stable before summaries load and among the sunk rows.
    private func sortedBySoonest(_ routes: [LocalRoute]) -> [LocalRoute] {
        let now = Date().minutesOfDay
        func next(_ route: LocalRoute) -> Int? {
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
