import SwiftUI
import UIKit

/// The update-required and maintenance screens: a stamped illustration, the
/// why, and one flat CTA pinned to the bottom. Not dismissable — the window
/// it lives in sits above every sheet until `AppGate` clears it.
struct AppGateView: View {
    let screen: AppGateScreen
    var isChecking = false
    let onUpdate: () -> Void
    let onRetry: () -> Void

    @State private var revealed = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        VStack(spacing: DS.Space.l) {
            Spacer()
            StampedIllustration(image: illustration.image, size: 88)
                .accessibilityHidden(true)
            VStack(spacing: DS.Space.s) {
                Text(title)
                    .font(.title2.bold())
                    .accessibilityAddTraits(.isHeader)
                message
                    .font(.body)
                    .foregroundStyle(.secondary)
                if let backAround {
                    Text("Back around \(backAround)")
                        .font(.subheadline.weight(.semibold))
                        .monospacedDigit()
                        .padding(.top, DS.Space.xs)
                }
            }
            .multilineTextAlignment(.center)
            .opacity(revealed ? 1 : 0)
            .offset(y: revealed || reduceMotion ? 0 : 8)
            Spacer()
            action
        }
        .padding(.horizontal, DS.Space.xl)
        .padding(.bottom, DS.Space.l)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Color(.systemGroupedBackground))
        .onAppear {
            withAnimation(.snappy(duration: 0.35)) { revealed = true }
        }
    }

    private var illustration: StatusIllustration {
        screen == .updateRequired ? .update : .maintenance
    }

    private var title: LocalizedStringKey {
        screen == .updateRequired ? "Time for an update" : "Busu is getting a tune-up"
    }

    @ViewBuilder
    private var message: some View {
        switch screen {
        case .updateRequired:
            Text("This version can’t talk to Busu’s server anymore. The new one is waiting in the App Store.")
        case let .maintenance(message?, _):
            Text(verbatim: message)
        case .maintenance:
            Text("I’m doing some work on the server. Busu will be back shortly.")
        }
    }

    /// The maintenance ETA as Cluj wall-clock time, 24-hour like every time in the app.
    private var backAround: String? {
        guard case let .maintenance(_, until?) = screen else { return nil }
        return Self.clujTime.string(from: until)
    }

    private static let clujTime: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "HH:mm"
        formatter.timeZone = FridayTrigger.timeZone
        return formatter
    }()

    @ViewBuilder
    private var action: some View {
        if screen == .updateRequired {
            Button("Update", action: onUpdate)
                .buttonStyle(PrimaryButtonStyle())
        } else {
            Button(action: onRetry) {
                ZStack {
                    Text("Try again").opacity(isChecking ? 0 : 1)
                    if isChecking {
                        ProgressView().tint(.white)
                    }
                }
            }
            .buttonStyle(PrimaryButtonStyle())
            .disabled(isChecking)
        }
    }
}

/// Puts the app gate above the whole app, sheets included, and runs its checks:
/// at launch, on every return to the foreground and when the live status turns
/// offline (`AppGate` polls on its own while maintenance is up).
struct AppGateHost: ViewModifier {
    @EnvironmentObject private var repository: TransitDataRepository
    @Environment(\.scenePhase) private var scenePhase
    @AppStorage("appearance") private var appearance: AppAppearance = .system
    @State private var gate = AppGate.shared

    func body(content: Content) -> some View {
        content
            .task { await gate.check() }
            .onChange(of: scenePhase) { _, phase in
                if phase == .active {
                    Task { await gate.check() }
                }
            }
            .onChange(of: repository.isOffline) { _, offline in
                if offline {
                    Task { await gate.check() }
                }
            }
            .onChange(of: gate.screen != nil, initial: true) { _, gated in
                AppGateWindow.shared.setVisible(gated, style: appearance.userInterfaceStyle)
            }
    }
}

extension View {
    func appGate() -> some View {
        modifier(AppGateHost())
    }
}

/// A window of its own above the app's, so the gate covers presented sheets
/// and covers too, which an overlay in the root view can't.
@MainActor
final class AppGateWindow {
    static let shared = AppGateWindow()

    private var window: UIWindow?

    private init() {}

    func setVisible(_ visible: Bool, style: UIUserInterfaceStyle) {
        visible ? show(style: style) : hide()
    }

    private func show(style: UIUserInterfaceStyle) {
        guard window == nil, let scene = Self.activeScene else { return }
        let window = UIWindow(windowScene: scene)
        window.windowLevel = .alert + 1
        window.overrideUserInterfaceStyle = style
        window.rootViewController = UIHostingController(rootView: AppGateRoot())
        window.alpha = 0
        window.makeKeyAndVisible()
        UIView.animate(withDuration: 0.35) { window.alpha = 1 }
        self.window = window
    }

    private func hide() {
        guard let window else { return }
        self.window = nil
        UIView.animate(withDuration: 0.35) {
            window.alpha = 0
        } completion: { _ in
            window.isHidden = true
            window.windowScene?.windows.first { $0.windowLevel == .normal }?.makeKey()
        }
    }

    private static var activeScene: UIWindowScene? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        return scenes.first { $0.activationState == .foregroundActive } ?? scenes.first
    }
}

/// The gate window's content, following `AppGate` so a changed message or a
/// lifted maintenance updates in place.
private struct AppGateRoot: View {
    @State private var gate = AppGate.shared
    @Environment(\.openURL) private var openURL

    var body: some View {
        if let screen = gate.screen {
            AppGateView(
                screen: screen,
                isChecking: gate.isChecking,
                onUpdate: { openURL(AppGate.storeURL) },
                onRetry: { Task { await gate.check() } }
            )
            .fontDesign(.rounded)
        }
    }
}

private extension AppAppearance {
    var userInterfaceStyle: UIUserInterfaceStyle {
        switch self {
        case .system: .unspecified
        case .light: .light
        case .dark: .dark
        }
    }
}

#Preview("Update required") {
    AppGateView(screen: .updateRequired, onUpdate: {}, onRetry: {})
}

#Preview("Maintenance") {
    AppGateView(
        screen: .maintenance(message: nil, until: .now.addingTimeInterval(5400)),
        onUpdate: {},
        onRetry: {}
    )
}
