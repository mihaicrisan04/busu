import SwiftData
import SwiftUI
import UIKit

struct BusuApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    let container: ModelContainer
    @State private var repository: TransitDataRepository
    @StateObject private var favorites: FavoritesManager
    @StateObject private var settings = AppSettings()
    @State private var favoriteStations = FavoriteStationsStore()
    @Environment(\.scenePhase) private var scenePhase
    @AppStorage(AppAppearance.key) private var appearance: AppAppearance = .system
    @AppStorage(OnboardingView.completedKey) private var onboarded = false

    /// Keep the original shape tables so older builds can reopen this store.
    static var storeSchema: Schema {
        Schema([
            LocalRoute.self,
            LocalShape.self,
            ShapeCacheMetadata.self,
            LocalSchedule.self,
            FavoriteRoute.self
        ])
    }

    init() {
        Telemetry.start()
        AppTips.start()
        TransportWatch.start()
        PlusStore.shared.start()
        // history only: no paywall shows at launch yet (BUSU-57)
        PaywallHistoryStore.update { PaywallScheduler().recordOpen(&$0, now: .now) }
        WhatsNewStore.shared.bootstrap(onboarded: UserDefaults.standard.bool(forKey: OnboardingView.completedKey))
        Self.configureNavigationBarFont()
        #if DEBUG
            _ = DebugOverrides.shared // a pinned brand tone applies before the first frame
        #endif

        let schema = Self.storeSchema
        let config = ModelConfiguration(schema: schema, isStoredInMemoryOnly: false)

        let container: ModelContainer
        do {
            container = try ModelContainer(for: schema, configurations: [config])
        } catch {
            fatalError("Could not create ModelContainer: \(error)")
        }

        self.container = container
        _repository = State(initialValue: TransitDataRepository(container: container))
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

                // First run (and Settings replay): onboarding sits opaquely
                // over the app and simply fades in/out.
                if !onboarded {
                    OnboardingView { onboarded = true }
                        .transition(.opacity)
                        .zIndex(1)
                }
            }
            .animation(.easeOut(duration: 0.35), value: onboarded)
            .appGate()
            .environment(repository)
            .environmentObject(favorites)
            .environmentObject(settings)
            .environment(favoriteStations)
            .fontDesign(.rounded)
            .preferredColorScheme(appearance.colorScheme)
            .task { await BrandTheme.shared.followClujDays() }
            .task {
                AppTips.riderAlreadyHas(
                    favoriteLines: !favorites.favorites.isEmpty,
                    favoriteStations: !favoriteStations.stations.isEmpty
                )
            }
            .onChange(of: PlusStore.shared.access) {
                Task { await AppIconStore.shared.reconcile() }
            }
        }
        .modelContainer(container)
        .onChange(of: scenePhase) { _, phase in
            if phase == .active {
                BrandTheme.shared.refresh()
                ConvexService.shared.startHeartbeat()
                LiveActivityController.shared.resume()
                // the gift or a subscription may have ended while Busu was away
                Task { await AppIconStore.shared.reconcile() }
                Task { await repository.recover() }
                Task { await WidgetTimetableSync.refresh(using: repository) }
                Task { await Telemetry.registerWidgetCensus() }
                let enabled = UserDefaults.standard.bool(forKey: NotificationService.enabledKey)
                Task { await NotificationService.syncFallback(enabled: enabled) }
            } else {
                if phase == .background {
                    AppTips.isQuietSession = false
                }
                ConvexService.shared.stopHeartbeat()
            }
        }
    }
}
