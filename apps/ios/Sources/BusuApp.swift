import SwiftData
import SwiftUI
import UIKit

@main
struct BusuApp: App {
    let container: ModelContainer
    @StateObject private var repository: TransitDataRepository
    @StateObject private var favorites: FavoritesManager
    @StateObject private var settings = AppSettings()
    @Environment(\.scenePhase) private var scenePhase
    @AppStorage("appearance") private var appearance: AppAppearance = .system
    @AppStorage("onboarded") private var onboarded = false

    init() {
        Self.configureNavigationBarFont()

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

    /// Render navigation-bar titles in the rounded system font (UIKit draws them,
    /// so SwiftUI's app-wide `.fontDesign(.rounded)` doesn't reach them).
    private static func configureNavigationBarFont() {
        func rounded(_ size: CGFloat, _ weight: UIFont.Weight) -> UIFont {
            let base = UIFont.systemFont(ofSize: size, weight: weight)
            guard let descriptor = base.fontDescriptor.withDesign(.rounded) else { return base }
            return UIFont(descriptor: descriptor, size: size)
        }
        let largeTitle = [NSAttributedString.Key.font: rounded(34, .bold)]
        let inlineTitle = [NSAttributedString.Key.font: rounded(17, .semibold)]

        let standard = UINavigationBarAppearance()
        standard.configureWithDefaultBackground()
        standard.largeTitleTextAttributes = largeTitle
        standard.titleTextAttributes = inlineTitle

        let scrollEdge = UINavigationBarAppearance()
        scrollEdge.configureWithTransparentBackground()
        scrollEdge.largeTitleTextAttributes = largeTitle
        scrollEdge.titleTextAttributes = inlineTitle

        let navBar = UINavigationBar.appearance()
        navBar.standardAppearance = standard
        navBar.compactAppearance = standard
        navBar.scrollEdgeAppearance = scrollEdge
    }

    var body: some Scene {
        WindowGroup {
            ZStack {
                AppTabView()

                // First run: onboarding sits opaquely over the app (which keeps
                // loading underneath) and cross-fades away on "Get started".
                if !onboarded {
                    OnboardingView {
                        withAnimation(.smooth(duration: 0.5)) { onboarded = true }
                    }
                    .transition(.opacity.combined(with: .scale(scale: 1.04)))
                    .zIndex(1)
                }
            }
            .environmentObject(repository)
            .environmentObject(favorites)
            .environmentObject(settings)
            .fontDesign(.rounded)
            .preferredColorScheme(appearance.colorScheme)
            .task { settings.start() }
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
