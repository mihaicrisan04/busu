import SwiftUI

/// A page's frame: its content laid out for a tall phone, scrolling only when
/// it outgrows the page (small phones at large text sizes). The content gets
/// the page's height, so its `OnboardingGap`s give way before the room above
/// the page dots does. A footer sits at the bottom, just above the dots.
struct OnboardingScaffold<Content: View, Footer: View>: View {
    /// The least room between a page's text and the page dots. Computed: a
    /// generic type can't hold a static stored property.
    private static var bottomMin: CGFloat {
        48
    }

    @ViewBuilder let content: Content
    @ViewBuilder let footer: Footer

    var body: some View {
        GeometryReader { proxy in
            ScrollView {
                FillPage(page: proxy.size) {
                    VStack(spacing: 0) {
                        content
                        if Footer.self == EmptyView.self {
                            Spacer(minLength: Self.bottomMin)
                        } else {
                            Spacer(minLength: DS.Space.l)
                            footer
                                .padding(.horizontal, DS.Space.xl)
                                .padding(.bottom, DS.Space.m)
                        }
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .scrollBounceBehavior(.basedOnSize)
            .scrollIndicatorsFlash(onAppear: true)
            .environment(\.onboardingPageHeight, proxy.size.height)
        }
    }
}

extension OnboardingScaffold where Footer == EmptyView {
    init(@ViewBuilder content: () -> Content) {
        self.init(content: content, footer: { EmptyView() })
    }
}

extension EnvironmentValues {
    /// The height of the onboarding page this view sits on; Paper's phone's
    /// until a scaffold sets it.
    @Entry var onboardingPageHeight: CGFloat = OnboardingPageHeight.tall
}

enum OnboardingPageHeight {
    /// A page's height on the 956 pt phone Paper draws.
    static let tall: CGFloat = 696
}

/// Offers its content the page's size inside the scroll view, which on its
/// own offers no height, and grows taller when the content can't fit.
private struct FillPage: Layout {
    let page: CGSize

    func sizeThatFits(proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let size = subviews.first?.sizeThatFits(ProposedViewSize(page)) ?? .zero
        return CGSize(width: page.width, height: max(size.height, page.height))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews.first?.place(at: bounds.origin, proposal: ProposedViewSize(bounds.size))
    }
}

/// A gap that's `ideal` on a tall phone and gives way down to `min` on a short one.
struct OnboardingGap: View {
    let ideal: CGFloat
    var min: CGFloat = DS.Space.l

    var body: some View {
        Spacer(minLength: min)
            .frame(maxHeight: ideal)
    }
}

/// The centred title and subtitle of every page after the first.
struct OnboardingTitles: View {
    let title: LocalizedStringKey
    let subtitle: LocalizedStringKey
    var subtitleWidth: CGFloat = 360
    let shown: Bool

    var body: some View {
        VStack(spacing: DS.Space.s) {
            Text(title)
                .font(.largeTitle.weight(.heavy))
                .accessibilityAddTraits(.isHeader)
                .reveal(shown, delay: 0.3)
            Text(subtitle)
                .font(.body.weight(.medium))
                .foregroundStyle(.secondary)
                .frame(maxWidth: subtitleWidth)
                .reveal(shown, delay: 0.4)
        }
        .multilineTextAlignment(.center)
        // never compressed: when it doesn't fit, the page grows and scrolls
        .fixedSize(horizontal: false, vertical: true)
        .padding(.horizontal, DS.Space.xl)
    }
}

// MARK: - Motion

/// How long a page takes to slide into place.
private let onboardingPageSlide = Duration.milliseconds(350)

extension View {
    /// Flips `shown` on the first time the page settles on screen, so its
    /// entrance (`reveal`) plays once and not while the page is still sliding in.
    func onboardingEntrance(active: Bool, shown: Binding<Bool>) -> some View {
        task(id: active) {
            guard active, !shown.wrappedValue else { return }
            try? await Task.sleep(for: onboardingPageSlide)
            guard !Task.isCancelled else { return }
            shown.wrappedValue = true
        }
    }
}
