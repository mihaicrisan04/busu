import Combine
import Foundation
import SwiftData

@MainActor
final class FavoritesManager: ObservableObject {
    @Published var favorites: [FavoriteRoute] = []

    private let context: ModelContext

    init(container: ModelContainer) {
        context = container.mainContext
        loadFavorites()
    }

    // MARK: - CRUD Operations

    func loadFavorites() {
        var descriptor = FetchDescriptor<FavoriteRoute>()
        descriptor.sortBy = [SortDescriptor(\.addedAt, order: .reverse)]
        favorites = (try? context.fetch(descriptor)) ?? []
        WidgetTimetableSync.updateFavorites(favorites.map(\.shortName))
    }

    func addFavorite(
        routeId: Int,
        shortName: String,
        routeColor: String?,
        routeType: Int,
        shapeId: String? = nil
    ) {
        guard !isFavorite(routeId: routeId) else { return }

        let favorite = FavoriteRoute(
            routeId: routeId,
            shortName: shortName,
            routeColor: routeColor,
            routeType: routeType,
            shapeId: shapeId
        )
        context.insert(favorite)
        try? context.save()
        loadFavorites()
        Telemetry.track(.favoriteAdded(line: shortName))
    }

    func addFavorite(from route: Route, shapeId: String? = nil) {
        addFavorite(
            routeId: route.routeId,
            shortName: route.shortName,
            routeColor: route.routeColor,
            routeType: route.routeType,
            shapeId: shapeId
        )
    }

    func removeFavorite(routeId: Int) {
        let routeIdToFind = routeId
        let descriptor = FetchDescriptor<FavoriteRoute>(
            predicate: #Predicate { $0.routeId == routeIdToFind }
        )
        if let favorite = try? context.fetch(descriptor).first {
            let line = favorite.shortName
            context.delete(favorite)
            try? context.save()
            loadFavorites()
            Telemetry.track(.favoriteRemoved(line: line))
        }
    }

    func toggleFavorite(
        routeId: Int,
        shortName: String,
        routeColor: String?,
        routeType: Int,
        shapeId: String? = nil
    ) {
        if isFavorite(routeId: routeId) {
            removeFavorite(routeId: routeId)
        } else {
            addFavorite(
                routeId: routeId,
                shortName: shortName,
                routeColor: routeColor,
                routeType: routeType,
                shapeId: shapeId
            )
        }
    }

    func toggleFavorite(from route: Route, shapeId: String? = nil) {
        if isFavorite(routeId: route.routeId) {
            removeFavorite(routeId: route.routeId)
        } else {
            addFavorite(from: route, shapeId: shapeId)
        }
    }

    /// The favourites the lists show, newest first.
    var listed: [FavoriteRoute] {
        StateOverride.current.forceEmpty ? [] : favorites
    }

    /// Listed favourite route ids as a set — for favourites-first list splits.
    var favoriteIds: Set<Int> {
        Set(listed.map(\.routeId))
    }

    func isFavorite(routeId: Int) -> Bool {
        favorites.contains { $0.routeId == routeId }
    }

    func getFavorite(routeId: Int) -> FavoriteRoute? {
        favorites.first { $0.routeId == routeId }
    }
}
