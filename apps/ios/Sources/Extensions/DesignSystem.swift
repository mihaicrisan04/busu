import SwiftUI

/// Design tokens — the app's spacing, corner radii, and motion as named values
/// so views reference intent, not magic numbers. Deliberately flat and small:
/// only values that actually repeat live here.
///
/// Colours live in `TransitPalette` (mode purples) and `Card` (surfaces). The
/// rounded system font is the app default (set once in `BusuApp`) — prefer it,
/// including bold weights. Full reference: `docs/design.md` and `.claude/docs/design-ios.md`.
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
        /// Follows a live drag closely and smooths the jump when it lets go.
        static let tracking: Animation = .interactiveSpring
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

/// One-physical-pixel separator line. Unlike `Divider`, it's always horizontal
/// and always full width, so it's safe as a row's bottom border in an overlay.
struct Hairline: View {
    @Environment(\.displayScale) private var displayScale

    var body: some View {
        Rectangle()
            .fill(.separator)
            .frame(maxWidth: .infinity)
            .frame(height: 1 / displayScale)
    }
}

/// Groups neighbouring glass surfaces so they sample consistently on iOS 26
/// (glass can't sample other glass); a plain passthrough earlier.
struct GlassRow<Content: View>: View {
    var spacing: CGFloat = DS.Space.s
    @ViewBuilder let content: Content

    var body: some View {
        if #available(iOS 26, *) {
            GlassEffectContainer(spacing: spacing) { content }
        } else {
            content
        }
    }
}

extension View {
    /// Headerless scroll edge: rows keep drawing above the top edge — under the
    /// status bar — and dissolve over `height` there instead of hard-clipping
    /// or sliding under a navigation bar. The bottom stays untouched: the mask
    /// runs on through the bottom safe area so rows still pass under the tab bar.
    func topFade(_ height: CGFloat = 64) -> some View {
        scrollClipDisabled()
            .mask {
                GeometryReader { geo in
                    VStack(spacing: 0) {
                        LinearGradient(colors: [.clear, .black], startPoint: .top, endPoint: .bottom)
                            .frame(height: height)
                        Color.black
                    }
                    .padding(.top, -height)
                    .padding(.bottom, -geo.safeAreaInsets.bottom)
                }
            }
    }

    /// `topFade` for a scroll view under a navigation bar: the bar drops its
    /// background (and iOS 26's edge blur) so rows dissolve beneath its buttons.
    func toolbarTopFade() -> some View {
        topFade()
            .contentShape(.rect)
            .toolbarBackgroundVisibility(.hidden, for: .navigationBar)
            .topScrollEdgeEffectHidden()
    }

    @ViewBuilder
    private func topScrollEdgeEffectHidden() -> some View {
        if #available(iOS 26, *) {
            scrollEdgeEffectHidden(true, for: .top)
        } else {
            self
        }
    }

    /// Dissolve the bottom of scroll content towards (never to) transparency:
    /// the fade starts `height` points above the scroll view's edge and keeps
    /// going through the bottom safe area, so rows are at their faintest right
    /// where they leave the sheet — the search list's top fade, mirrored.
    /// `strength` eases it in: at 0 there's no fade, and nothing shows past the
    /// safe-area edge either.
    func bottomFade(_ height: CGFloat, floor: Double = 0.3, strength: Double = 1) -> some View {
        scrollClipDisabled()
            .mask {
                GeometryReader { geo in
                    let overhang = geo.safeAreaInsets.bottom
                    // the ramp's opacity where it crosses the safe-area edge
                    let edge = 1 - (1 - floor) * height / (height + overhang)
                    VStack(spacing: 0) {
                        Color.black
                        fadeRamp(from: 1, to: edge)
                            .overlay {
                                Color.black.animation(DS.Motion.tracking) { $0.opacity(1 - strength) }
                            }
                            .frame(height: height)
                        fadeRamp(from: edge, to: floor)
                            .animation(DS.Motion.tracking) { $0.opacity(strength) }
                            .frame(height: overhang)
                    }
                    .padding(.bottom, -overhang)
                }
            }
    }

    /// Circular glass button on iOS 26; material circle below it — the floating
    /// control idiom for sheet-header actions and map controls. Monochrome glyph
    /// (set `.tint`), no accent cast from the content beneath.
    @ViewBuilder
    func glassCircleButton() -> some View {
        if #available(iOS 26, *) {
            buttonStyle(.glass).buttonBorderShape(.circle)
        } else {
            background(.regularMaterial, in: .circle)
                .overlay(Circle().strokeBorder(.primary.opacity(0.06)))
                .shadow(color: .black.opacity(0.12), radius: 6, y: 2)
        }
    }
}

/// The full-width primary CTA: a flat purple fill under a bold white label,
/// with the `PressScaleStyle` press-down.
struct PrimaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.title3.weight(.bold))
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity)
            .frame(height: 56)
            .background(Color.forRouteType(0), in: .rect(cornerRadius: DS.Radii.card))
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .opacity(configuration.isPressed ? 0.9 : 1)
            .animation(.snappy(duration: 0.2), value: configuration.isPressed)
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

private func fadeRamp(from top: Double, to bottom: Double) -> LinearGradient {
    LinearGradient(
        colors: [.black.opacity(top), .black.opacity(bottom)],
        startPoint: .top,
        endPoint: .bottom
    )
}
