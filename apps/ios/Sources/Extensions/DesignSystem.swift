import SwiftUI

/// Design tokens — the app's spacing, corner radii, and motion as named values
/// so views reference intent, not magic numbers. Deliberately flat and small:
/// only values that actually repeat live here.
///
/// Colours live in `TransitPalette` (line purples) and `Card` (surfaces). The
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
        /// A sheet's side margin: rows, titles and buttons start this far in.
        static let sheet: CGFloat = 20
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
        /// A Home Screen widget, as the in-app samples draw it.
        static let widget: CGFloat = 22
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

    /// A Search result's card, and its skeleton's: padded full width on the
    /// card interior, with the lit rim.
    func listCard() -> some View {
        padding(.horizontal, DS.Space.card)
            .padding(.vertical, DS.Space.m)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
            .litCard(cornerRadius: DS.Radii.card)
    }
}

/// The chevron closing a tappable list card.
struct ListCardChevron: View {
    var body: some View {
        Image(systemName: "chevron.right")
            .font(.footnote.weight(.bold))
            .foregroundStyle(.tertiary)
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
/// A List can place its rows half a pixel off the screen's grid, where a
/// one-pixel line draws as nothing or as two pixels, so the line snaps to it.
struct Hairline: View {
    @Environment(\.displayScale) private var displayScale
    @State private var snap: CGFloat = 0

    var body: some View {
        Rectangle()
            .fill(.separator)
            .frame(maxWidth: .infinity)
            .frame(height: 1 / displayScale)
            .offset(y: snap)
            // measures the unshifted frame: modifiers after `offset` see the original
            .onGeometryChange(for: CGFloat.self) { proxy in
                let pixels = proxy.frame(in: .global).minY * displayScale
                return (pixels.rounded() - pixels) / displayScale
            } action: { snap = $0 }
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
    /// `strength` eases it in: 0 is no fade at all.
    func topFade(_ height: CGFloat = 64, strength: Double = 1) -> some View {
        scrollClipDisabled()
            .mask {
                ZStack {
                    Color.black.opacity(1 - strength)
                        .ignoresSafeArea()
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

    /// Dissolve the bottom of scroll content into the page background (never
    /// fully): the fade starts `height` points above the scroll view's edge and
    /// keeps going through the bottom safe area (`overhang`, the caller's
    /// measured inset), so rows are at their faintest right where they leave
    /// the sheet — the search list's top fade, mirrored. Painted over the rows
    /// and anchored to the bottom edge rather than masking: a mask sized from
    /// its own geometry lags a sheet resizing under a drag and blanks the top
    /// rows. `strength` eases it in (0 is no fade at all).
    func bottomFade(_ height: CGFloat, overhang: CGFloat, floor: Double = 0.3, strength: Double = 1) -> some View {
        scrollClipDisabled()
            .overlay(alignment: .bottom) {
                LinearGradient(
                    colors: [
                        Color(.systemGroupedBackground).opacity(0),
                        Color(.systemGroupedBackground).opacity(1 - floor)
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
                .frame(height: height + overhang)
                .padding(.bottom, -overhang)
                .opacity(strength)
                .allowsHitTesting(false)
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

/// A full-width CTA's outline: the card radius, or a full capsule where the
/// button sits concentric with a floating sheet (What's New).
enum CTAShape {
    case rounded, capsule

    /// Every full-width CTA's minimum height.
    static let height: CGFloat = 56

    var shape: AnyShape {
        switch self {
        case .rounded: AnyShape(RoundedRectangle(cornerRadius: DS.Radii.card))
        case .capsule: AnyShape(Capsule())
        }
    }
}

/// The full-width primary CTA: a flat `brandDeep` fill under a bold
/// `onBrandFill` label (white in light mode, the brand's near-black on the
/// lighter dark-mode fill), with the shared press-down. Busu+
/// passes its own fill and ink.
struct PrimaryButtonStyle: ButtonStyle {
    var fill = Color.brandDeep
    var ink = Color.onBrandFill
    var shape = CTAShape.rounded

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.title3.weight(.bold))
            .foregroundStyle(ink)
            .frame(maxWidth: .infinity)
            .frame(minHeight: CTAShape.height)
            .background(fill, in: shape.shape)
            .pressDown(configuration.isPressed)
    }
}

/// The full-width secondary CTA beside a primary one: a flat card-coloured
/// fill under a bold `brandDeep` label (18 pt, scaling), same height and press.
struct SecondaryButtonStyle: ButtonStyle {
    var shape = CTAShape.rounded

    func makeBody(configuration: Configuration) -> some View {
        SecondaryButtonLabel(label: configuration.label, shape: shape.shape)
            .pressDown(configuration.isPressed)
    }
}

private struct SecondaryButtonLabel<Label: View>: View {
    let label: Label
    let shape: AnyShape
    @ScaledMetric(relativeTo: .body) private var size: CGFloat = 18

    var body: some View {
        label
            .font(.system(size: size, weight: .bold))
            .foregroundStyle(Color.brandDeep)
            .frame(maxWidth: .infinity)
            .frame(minHeight: CTAShape.height)
            .background(Color.cardInterior, in: shape)
    }
}

/// Gentle press-down for primary CTA buttons — scale + slight dim, snappy.
struct PressScaleStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .pressDown(configuration.isPressed)
    }
}

extension View {
    /// Every button's press: a slight shrink and dim, snappy.
    func pressDown(_ isPressed: Bool) -> some View {
        scaleEffect(isPressed ? 0.97 : 1)
            .opacity(isPressed ? 0.9 : 1)
            .animation(.snappy(duration: 0.2), value: isPressed)
    }

    /// Shown, or out of sight while keeping its room and its state:
    /// untappable and gone from VoiceOver. For something that must also leave
    /// the accessibility tree for good, render it with `if` over a `.hidden()`
    /// placeholder instead.
    func visible(_ isVisible: Bool) -> some View {
        opacity(isVisible ? 1 : 0)
            .allowsHitTesting(isVisible)
            .accessibilityHidden(!isVisible)
    }

    /// The entrance reveal: fade + small rise + slight blur on one spring,
    /// staggered by `delay`. Under Reduce Motion only the fade remains.
    func reveal(_ isShown: Bool, delay: Double = 0) -> some View {
        modifier(Reveal(isShown: isShown, delay: delay))
    }
}

private struct Reveal: ViewModifier {
    let isShown: Bool
    let delay: Double
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func body(content: Content) -> some View {
        content
            .opacity(isShown ? 1 : 0)
            .offset(y: isShown || reduceMotion ? 0 : 16)
            .blur(radius: isShown || reduceMotion ? 0 : 5)
            .animation(.spring(duration: 0.6, bounce: 0.18).delay(isShown ? delay : 0), value: isShown)
    }
}

/// A sheet's grabber, drawn for the sample sheets inside graphics (real sheets
/// use `presentationDragIndicator`).
struct SheetGrabber: View {
    var body: some View {
        Capsule()
            .fill(Color(.tertiaryLabel))
            .frame(width: 36, height: 5)
    }
}
