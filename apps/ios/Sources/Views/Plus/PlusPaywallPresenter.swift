import SwiftUI
import UIKit

/// Puts the Busu+ paywall up full screen over whatever is showing, a sheet
/// included, so Settings, `busu://plus` and later the launch cadence open it
/// the same way.
@MainActor
enum PlusPaywallPresenter {
    /// Busu+ can be bought: a RevenueCat key is set, or it's a Debug build
    /// with pretend purchases.
    static var isAvailable: Bool {
        #if DEBUG
            true
        #else
            PlusStore.shared.isEnabled
        #endif
    }

    /// `busu://plus` (`busu-dev://plus` on dev builds).
    static func handles(_ url: URL) -> Bool {
        url.scheme == StationLink.scheme && url.host() == PlusLink.host
    }

    /// Opens on the link's page; a locked widget's tap is counted once it's up.
    static func open(_ url: URL) {
        let slide: PlusHeroSlide = PlusLink.page(in: url) == .lockScreen ? .lockScreen : .widgets
        let trigger = PlusLink.trigger(in: url) ?? .deepLink
        if present(trigger, slide: slide), trigger == .widget {
            Telemetry.track(.lockedWidgetTapped)
        }
    }

    /// `plan` is the card it opens on: Lifetime for the gold icon. `slide` is
    /// the hero's first page. False when it couldn't open.
    @discardableResult
    static func present(
        _ trigger: PaywallTrigger,
        preset: PaywallPreset? = nil,
        plan: PlusPlan = .yearly,
        slide: PlusHeroSlide = .widgets
    ) -> Bool {
        guard isAvailable, let top = topViewController, !(top is PaywallHostingController) else { return false }
        let model = PlusPaywallModel(trigger: trigger, preset: preset, openingPlan: plan, openingSlide: slide)
        let controller = PaywallHostingController(model: model)
        let appearance = UserDefaults.standard.string(forKey: "appearance").flatMap(AppAppearance.init(rawValue:))
        controller.overrideUserInterfaceStyle = (appearance ?? .system).userInterfaceStyle
        top.present(controller, animated: true)
        return true
    }

    private static var topViewController: UIViewController? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let scene = scenes.first { $0.activationState == .foregroundActive } ?? scenes.first
        var top = scene?.windows.first { $0.isKeyWindow }?.rootViewController
        while let presented = top?.presentedViewController, !presented.isBeingDismissed {
            top = presented
        }
        return top
    }
}

/// Hosts the paywall and keeps the status bar legible: light over the purple
/// hero, the system's once the page scrolls under the bar.
final class PaywallHostingController: UIHostingController<AnyView> {
    private var overHero = true

    init(model: PlusPaywallModel) {
        super.init(rootView: AnyView(EmptyView()))
        rootView = AnyView(
            PlusPaywallView(model: model) { [weak self] in
                self?.dismiss(animated: true)
            } onHeroChange: { [weak self] overHero in
                self?.overHero = overHero
                self?.setNeedsStatusBarAppearanceUpdate()
            }
        )
        modalPresentationStyle = .fullScreen
    }

    @available(*, unavailable)
    @MainActor dynamic required init?(coder _: NSCoder) {
        fatalError("init(coder:) is not supported")
    }

    override var preferredStatusBarStyle: UIStatusBarStyle {
        overHero ? .lightContent : .default
    }
}
