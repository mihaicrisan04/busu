import SwiftUI

/// An icon Busu can wear on the Home Screen. Each one is described once, here,
/// so new art is an asset change. A new icon is an entry here, its icon set in
/// `project.yml` and, to show on the paywall, a place in `PlusHero`.
struct AppIcon: Identifiable, Equatable {
    /// Who can wear an icon.
    enum Audience {
        case everyone
        /// Busu+, the launch gift included.
        case plus
        /// The Lifetime plan.
        case lifetime
    }

    let id: String
    let name: LocalizedStringResource
    /// The icon set `setAlternateIconName` takes; nil is the build's own icon.
    let alternateName: String?
    /// The image set the app draws the icon with.
    let preview: String
    let audience: Audience

    static let purple = AppIcon(
        id: "purple", name: "Purple", alternateName: nil, preview: "PlusIconPurple", audience: .everyone
    )
    static let dark = AppIcon(
        id: "dark", name: LocalizedStringResource("Dark icon", defaultValue: "Dark"),
        alternateName: "AppIconDark", preview: "PlusIconDark", audience: .plus
    )
    static let green = AppIcon(
        id: "green", name: "Green", alternateName: "AppIconGreen", preview: "PlusIconGreen", audience: .plus
    )
    static let gold = AppIcon(
        id: "gold", name: "Gold", alternateName: "AppIconGold", preview: "PlusIconGold", audience: .lifetime
    )

    static let all = [purple, dark, green, gold]
    /// The icon every install starts with and falls back to.
    static let standard = purple

    var image: Image {
        Image(decorative: preview)
    }

    /// The icon the system says is on the Home Screen.
    static func named(_ alternateName: String?) -> AppIcon {
        all.first { $0.alternateName == alternateName } ?? standard
    }

    static func == (lhs: AppIcon, rhs: AppIcon) -> Bool {
        lhs.id == rhs.id
    }
}

// MARK: - Who can wear what

extension AppIcon {
    func isUnlocked(by access: PlusAccess) -> Bool {
        switch audience {
        case .everyone: true
        case .plus: access.isEntitled
        case .lifetime: access == .lifetime
        }
    }

    /// The icon to keep wearing under `access`: this one while it's unlocked,
    /// the standard one once its Busu+ or lifetime access is gone.
    func kept(with access: PlusAccess) -> AppIcon {
        isUnlocked(by: access) ? self : .standard
    }

    /// The plan the paywall opens on for someone who can't wear this icon yet.
    var unlockingPlan: PlusPlan {
        audience == .lifetime ? .lifetime : .yearly
    }
}
