import SwiftData
import SwiftUI

@main
struct BusuApp: App {
    let container: ModelContainer
    @StateObject private var repository: TransitDataRepository
    @StateObject private var favorites: FavoritesManager
    @Environment(\.scenePhase) private var scenePhase
    @AppStorage("appearance") private var appearance: AppAppearance = .system

    init() {
        let schema = Schema([
            LocalRoute.self,
            LocalShape.self,
            ShapeCacheMetadata.self,
            LocalSchedule.self,
            FavoriteRoute.self
        ])
        let config = ModelConfiguration(schema: schema, isStoredInMemoryOnly: false)

        let container: ModelContainer
        do {
            container = try ModelContainer(for: schema, configurations: [config])
        } catch {
            fatalError("Could not create ModelContainer: \(error)")
        }

        self.container = container
        _repository = StateObject(wrappedValue: TransitDataRepository(container: container))
        _favorites = StateObject(wrappedValue: FavoritesManager(container: container))
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(repository)
                .environmentObject(favorites)
                .fontDesign(.rounded)
                .preferredColorScheme(appearance.colorScheme)
        }
        .modelContainer(container)
        .onChange(of: scenePhase) { _, phase in
            if phase == .active {
                ConvexService.shared.startHeartbeat()
            } else {
                ConvexService.shared.stopHeartbeat()
            }
        }
    }
}
