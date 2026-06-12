import SwiftData
import SwiftUI

@main
struct BusuApp: App {
    let container: ModelContainer

    init() {
        let schema = Schema([
            LocalRoute.self,
            LocalShape.self,
            ShapeCacheMetadata.self,
            FavoriteRoute.self
        ])
        let config = ModelConfiguration(schema: schema, isStoredInMemoryOnly: false)

        do {
            container = try ModelContainer(for: schema, configurations: [config])
        } catch {
            fatalError("Could not create ModelContainer: \(error)")
        }
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
        .modelContainer(container)
    }
}
