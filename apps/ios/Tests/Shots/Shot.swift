@testable import Busu
import Combine
import ConvexMobile
import Foundation
import SwiftData
import SwiftUI
import Testing
import UIKit

/// One picture `mise run ios:shots` draws, in light and dark. It's saved as
/// `<screen>-<state>-<light|dark>-<ro|en>.png`.
struct Shot {
    let screen: String
    let state: String
    /// Drawn as a sheet pulled all the way up is: no status bar inset, and dark
    /// mode's lighter colours for a raised view.
    let isSheet: Bool
    /// The phone's own unless it's taller, to show what a phone would have to scroll to.
    let height: CGFloat?
    let preferences: [String: Any]
    let override: StateOverride
    let content: @MainActor () -> AnyView

    init(
        _ screen: String,
        _ state: String,
        isSheet: Bool = false,
        height: CGFloat? = nil,
        preferences: [String: Any] = [:],
        override: StateOverride = StateOverride(),
        @ViewBuilder content: @escaping @MainActor () -> some View
    ) {
        self.screen = screen
        self.state = state
        self.isSheet = isSheet
        self.height = height
        self.preferences = preferences
        self.override = override
        self.content = { AnyView(content()) }
    }

    var name: String {
        "\(screen)-\(state)"
    }
}

/// Draws the app's own screens over `ShotData`, with the clock pinned and no
/// backend, into the folder `mise run ios:shots` names. Skipped in every other test run.
@MainActor @Suite(.serialized, .enabled(if: ShotRequest.folder != nil))
struct ShotTests {
    @Test(arguments: ShotRequest.shots.map(\.name), ["light", "dark"])
    func draw(name: String, theme: String) async throws {
        let shot = try #require(ShotRequest.shots.first { $0.name == name })
        let folder = try #require(ShotRequest.folder)
        let studio = try await ShotStudio(shot, style: theme == "dark" ? .dark : .light)
        defer { studio.close() }
        let picture = try await studio.settledPicture()
        try picture.write(to: folder.appending(path: "\(name)-\(theme)-\(AppConfig.language).png"))
    }
}

/// What the mise task asked for, through `TEST_RUNNER_` variables.
private enum ShotRequest {
    private static let environment = ProcessInfo.processInfo.environment

    static let folder = environment["BUSU_SHOTS_DIR"].map { URL(filePath: $0) }

    static var shots: [Shot] {
        let screen = environment["BUSU_SHOTS_SCREEN"] ?? ""
        return Shot.all.filter { screen.isEmpty || $0.screen == screen }
    }
}

/// A window with one shot in it, over a repository that never reaches the network.
@MainActor
private final class ShotStudio {
    private static let preferencesSuite = "shots"
    private let window: UIWindow

    init(_ shot: Shot, style: UIUserInterfaceStyle) async throws {
        BusuApp.configureNavigationBarFont()
        AppClock.pinned = ShotData.now
        PlusStore.shared.forcedAccess = .gift
        DebugOverrides.shared.value = shot.override
        DebugOverrides.shared.value.brandTone = .purple // whatever the weekday

        let scene = try await Self.scene()
        window = UIWindow(windowScene: scene)
        window.frame.size.height = shot.height ?? window.frame.height
        window.overrideUserInterfaceStyle = style
        let screen = try UIHostingController(rootView: Self.dressed(shot.content(), preferences: shot.preferences))
        if shot.isSheet {
            screen.additionalSafeAreaInsets.top = -window.safeAreaInsets.top
            screen.traitOverrides.userInterfaceLevel = .elevated
        }
        window.rootViewController = screen
        window.isHidden = false
    }

    func close() {
        window.isHidden = true
        window.windowScene = nil
        DebugOverrides.shared.reset()
        PlusStore.shared.forcedAccess = nil
        AppClock.pinned = nil
        UserDefaults.standard.removePersistentDomain(forName: Self.preferencesSuite)
    }

    /// The window's picture once entrances are over and nothing moves any more.
    func settledPicture() async throws -> Data {
        var last: Data?
        var stillFor = 0
        for _ in 0 ..< 60 {
            try await Task.sleep(for: .milliseconds(100))
            let picture = draw()
            let pixels = picture.cgImage?.dataProvider?.data as Data?
            stillFor = pixels == last ? stillFor + 1 : 0
            last = pixels
            if stillFor == 5 {
                return try #require(picture.pngData())
            }
        }
        throw NeverSettled()
    }

    private struct NeverSettled: Error {}

    private func draw() -> UIImage {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 2
        format.opaque = true
        format.preferredRange = .standard
        return UIGraphicsImageRenderer(bounds: window.bounds, format: format).image { _ in
            window.drawHierarchy(in: window.bounds, afterScreenUpdates: true)
        }
    }

    private static func scene() async throws -> UIWindowScene {
        for _ in 0 ..< 500 {
            if let scene = UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }).first {
                return scene
            }
            try await Task.sleep(for: .milliseconds(10))
        }
        throw CancellationError()
    }

    /// The view with everything `BusuApp` gives its screens.
    private static func dressed(_ view: some View, preferences: [String: Any]) throws -> some View {
        let container = try ModelContainer(
            for: BusuApp.storeSchema,
            configurations: [ModelConfiguration(schema: BusuApp.storeSchema, isStoredInMemoryOnly: true)]
        )
        for line in ShotData.favoriteLines {
            container.mainContext.insert(
                FavoriteRoute(routeId: line.routeId, shortName: line.shortName, routeType: line.routeType)
            )
        }
        let repository = TransitDataRepository(
            container: container,
            reader: NoBackend(),
            socketState: Just(WebSocketState?.none).eraseToAnyPublisher(),
            networkPath: Just(Bool?.none).eraseToAnyPublisher(),
            capture: { _, _ in }
        )
        repository.routes = ShotData.lines
        repository.routeMap = Dictionary(uniqueKeysWithValues: ShotData.lines.map { ($0.routeId, $0) })
        repository.vehicles = [ShotData.bus]
        let defaults = UserDefaults(suiteName: preferencesSuite)
        defaults?.setValuesForKeys(preferences)
        return view
            .environment(repository)
            .environmentObject(FavoritesManager(container: container))
            .environmentObject(AppSettings())
            .environment(FavoriteStationsStore(defaults: defaults))
            .environment(\.stationArrivalsSource, ShotData.arrivals)
            .defaultAppStorage(defaults ?? .standard)
            .fontDesign(.rounded)
    }
}

private struct NoBackend: ConvexReading {
    func read<T: Decodable>(_: String, with _: [String: ConvexEncodable?]) async throws -> T {
        throw URLError(.notConnectedToInternet)
    }
}
