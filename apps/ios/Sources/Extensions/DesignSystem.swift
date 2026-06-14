import SwiftUI

/// Design tokens — the app's spacing, corner radii, and motion as named values
/// so views reference intent, not magic numbers. Deliberately flat and small:
/// only values that actually repeat live here.
///
/// Colours live in `TransitPalette` (mode purples) and `Card` (surfaces). The
/// rounded system font is the app default (set once in `BusuApp`) — prefer it,
/// including bold weights. Full reference: `.claude/docs/design-system.md`.
enum DS {
    /// Spacing scale, in points — paddings and stack spacing.
    enum Space {
        static let xs: CGFloat = 4
        static let s: CGFloat = 8
        static let m: CGFloat = 12
        /// Card interior padding; also the common section/stack spacing.
        static let card: CGFloat = 14
        /// Between cards and major sections.
        static let l: CGFloat = 16
        /// Generous vertical breathing room (e.g. empty-state padding).
        static let xl: CGFloat = 24
    }

    /// Corner radii, in points.
    enum Radii {
        /// Info pills and inset chips.
        static let pill: CGFloat = 8
        /// Route / line number badge, dial key.
        static let badge: CGFloat = 14
        /// `Card` interior surface.
        static let card: CGFloat = 17
        /// `Card` outer bevel frame.
        static let cardFrame: CGFloat = 21
    }

    /// Standard animations — keep motion consistent.
    enum Motion {
        static let snappy: Animation = .snappy
    }
}
