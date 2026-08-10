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

extension View {
    /// Section title — bold rounded `title3`. The recurring header in the route
    /// detail (Stops, Timetable). Keeps the weight/size in one place.
    func dsSectionTitle() -> some View {
        font(.title3.weight(.bold))
    }

    /// Premium "lit" edge (Transit-style polish): a thin inset stroke highlighted
    /// along the top (light from above) with a faint rim at the bottom. Apply over
    /// a filled background. Subtle by design; tuned per theme. The outer drop
    /// shadow is opt-in (default off).
    func litCard(cornerRadius: CGFloat = DS.Radii.card, shadow: Bool = false, intensity: CGFloat = 1) -> some View {
        modifier(LitCard(cornerRadius: cornerRadius, shadow: shadow, intensity: intensity))
    }
}

private struct LitCard: ViewModifier {
    @Environment(\.colorScheme) private var scheme
    let cornerRadius: CGFloat
    let shadow: Bool
    /// Multiplies the rim opacities — >1 for surfaces that want a more
    /// pronounced top shine and bottom rim (e.g. the ticket tiles).
    let intensity: CGFloat

    func body(content: Content) -> some View {
        // dark theme: softer top highlight + lighter bottom rim (the bright top /
        // heavy bottom read as too much there); light theme keeps more contrast.
        // Intensified rims (>1) also widen the stroke and lift the dark-theme
        // bottom — at 1pt over a coloured border the standard values vanish.
        // intensified rims get their own per-theme tuning: dark leans harder
        // (the dark surface swallows subtlety), light backs off (white-on-light
        // glares fast)
        let intensified = intensity > 1
        let topOpacity = intensified
            ? (scheme == .dark ? 0.45 : 0.55)
            : (scheme == .dark ? 0.18 : 0.5) * intensity
        let bottomOpacity = intensified
            ? (scheme == .dark ? 0.3 : 0.1)
            : (scheme == .dark ? 0.04 : 0.08) * intensity
        content
            .overlay {
                RoundedRectangle(cornerRadius: cornerRadius)
                    .strokeBorder(
                        LinearGradient(
                            colors: [
                                .white.opacity(topOpacity),
                                .white.opacity(0.0),
                                .black.opacity(bottomOpacity)
                            ],
                            startPoint: .top,
                            endPoint: .bottom
                        ),
                        lineWidth: intensity > 1 ? 1.5 : 1
                    )
            }
            // per-theme drop shadow: light backgrounds show black shadows at
            // full strength (so soften), near-black backgrounds swallow them
            // (so push harder to keep a hint of lift)
            .shadow(color: shadow ? .black.opacity(scheme == .dark ? 0.45 : 0.08) : .clear,
                    radius: shadow ? 5 : 0, y: shadow ? 2 : 0)
    }
}

/// Floating-control surface: Liquid Glass capsule on iOS 26, material capsule
/// with a soft shadow on earlier versions.
struct GlassCapsule: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 26, *) {
            content.glassEffect(.regular.interactive(), in: .capsule)
        } else {
            content
                .background(.regularMaterial, in: .capsule)
                .shadow(color: .black.opacity(0.15), radius: 8, y: 2)
        }
    }
}

/// Floating button group: a vertical stack of actions on one Liquid Glass
/// rounded surface (iOS 26), material + soft shadow earlier — the native
/// grouped-controls look (à la Maps).
struct GlassGroup: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 26, *) {
            content.glassEffect(.regular.interactive(), in: .rect(cornerRadius: DS.Radii.cardFrame))
        } else {
            content
                .background(.regularMaterial, in: .rect(cornerRadius: DS.Radii.cardFrame))
                .shadow(color: .black.opacity(0.15), radius: 8, y: 2)
        }
    }
}

/// Gentle press-down for primary CTA buttons — scale + slight dim, snappy.
struct PressScaleStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .opacity(configuration.isPressed ? 0.9 : 1)
            .animation(.snappy(duration: 0.2), value: configuration.isPressed)
    }
}
