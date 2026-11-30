import StoreKit
import SwiftUI

/// The Busu+ paywall (BUSU-57): a purple hero of what Busu+ adds, the plans
/// side by side with Continue inside each, what stays free, the maker and the
/// small print. Presented full screen by `PlusPaywallPresenter`.
struct PlusPaywallView: View {
    @Bindable var model: PlusPaywallModel
    let onClose: () -> Void
    /// True while the purple hero is under the status bar.
    let onHeroChange: (Bool) -> Void

    @Environment(\.openURL) private var openURL
    @Environment(\.locale) private var locale
    @State private var width: CGFloat = 390
    @State private var screenHeight: CGFloat = 0
    @State private var topInset: CGFloat = 0
    @State private var roomyHero: CGFloat = 0
    @State private var roomyCard: CGFloat = 0
    @State private var fold = PlusFold()
    @State private var isCovered = false
    @State private var fade: Double = 0
    @State private var position = ScrollPosition(edge: .top)
    @State private var planInView: PlusPlan?
    @State private var hasSwipedPlans = false
    @State private var isManagingSubscription = false

    /// How far the plan cards rise into the hero.
    private static let cardsOverlap: CGFloat = 104
    /// The next card peeks this much past the screen's edge.
    private static let cardPeek: CGFloat = 36
    /// The floating lockup and close button, below the status bar.
    private static let barHeight: CGFloat = 52
    /// The status bar's fade, eased in over the first points of scrolling.
    private static let fadeHeight: CGFloat = 64
    /// The hero's purple stays flat this far below the dots…
    private static let heroFadeLead: CGFloat = 14
    /// …then melts into the page over this much, mostly behind the plan cards.
    private static let heroFadeHeight: CGFloat = 240

    var body: some View {
        ZStack {
            if case let .thanks(plan, renewingSubscription) = model.phase {
                PlusThanksView(plan: plan, renewingSubscription: renewingSubscription, onDone: close)
                    .transition(.opacity)
            } else {
                paywall
                    .transition(.opacity)
            }
        }
        .animation(.smooth, value: model.phase)
        .fontDesign(.rounded)
        .dynamicTypeSize(...DynamicTypeSize.xxLarge)
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        .onGeometryChange(for: CGFloat.self) { $0.safeAreaInsets.top } action: { topInset = $0 }
        .onGeometryChange(for: CGFloat.self) {
            $0.size.height + $0.safeAreaInsets.top + $0.safeAreaInsets.bottom
        } action: {
            screenHeight = $0
            refold()
        }
        .onAppear {
            planInView = model.openingPlan
            model.appeared()
            if case .thanks = model.phase {
                onHeroChange(false)
            }
        }
        .onChange(of: model.phase) { _, phase in
            if case .thanks = phase {
                onHeroChange(false)
            }
        }
        .sensoryFeedback(trigger: model.phase) { _, phase in
            if case .thanks = phase {
                return .success
            }
            return nil
        }
        .alert(model.notice?.title ?? Text(verbatim: ""), isPresented: noticeShown, presenting: model.notice) { _ in
            Button("OK") {}
        } message: { notice in
            notice.message
        }
    }

    // MARK: - Page

    private var paywall: some View {
        ScrollView {
            VStack(spacing: 0) {
                hero
                plans
                    .padding(.top, -Self.cardsOverlap)
                smallPrint
                maker
                    .padding(.top, 72)
                footer
            }
        }
        .scrollPosition($position)
        .scrollIndicators(.hidden)
        .ignoresSafeArea(edges: .top)
        // the hero meets the top edge whole; scrolled content dissolves under the status bar
        .topFade(Self.fadeHeight, strength: fade)
        .onScrollGeometryChange(for: Double.self) { geometry in
            min(max((geometry.contentOffset.y + geometry.contentInsets.top) / Self.fadeHeight, 0), 1)
        } action: { _, strength in
            fade = strength
        }
        .onScrollGeometryChange(for: Bool.self) { geometry in
            geometry.contentOffset.y + geometry.contentInsets.top > titleUnderBar
        } action: { _, covered in
            isCovered = covered
            onHeroChange(!covered)
        }
        .background(Color(.systemGroupedBackground))
        .overlay(alignment: .top) {
            PlusTopBar(
                isCovered: isCovered, giftEndsAt: model.giftEndsAt, isPurchasing: model.isPurchasing, onClose: close
            )
        }
    }

    private var hero: some View {
        PlusHeroCarousel(scale: heroScale * fold.artScale, fold: fold, opening: model.openingSlide)
            .background(alignment: .top) { heroBackdrop }
            .padding(.bottom, fold.heroBottom)
            .onGeometryChange(for: CGFloat.self) { [fold, artHeight] in
                $0.size.height + fold.heroSaving(artHeight: artHeight) - Self.cardsOverlap
            } action: {
                roomyHero = $0
                refold()
            }
    }

    /// The hero's purple, reaching past the hero's own height and easing
    /// (smoothstep) into the page's background, light or dark, behind the cards.
    private var heroBackdrop: some View {
        let page = Color(.systemGroupedBackground)
        return PlusPalette.hero
            .overlay(alignment: .bottom) {
                LinearGradient(
                    stops: [
                        .init(color: page.opacity(0), location: 0),
                        .init(color: page.opacity(0.156), location: 0.25),
                        .init(color: page.opacity(0.5), location: 0.5),
                        .init(color: page.opacity(0.844), location: 0.75),
                        .init(color: page, location: 1)
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
                .frame(height: Self.heroFadeHeight)
            }
            .padding(.bottom, -(Self.heroFadeLead + Self.heroFadeHeight))
    }

    private var plans: some View {
        ScrollView(.horizontal) {
            HStack(alignment: .top, spacing: DS.Space.m) {
                ForEach(model.offers) { offer in
                    PlusPlanCard(offer: offer, status: status(of: offer.plan), fold: fold) {
                        Task { await model.purchase(offer.plan) }
                    }
                    .frame(width: max(width - 20 - DS.Space.m - Self.cardPeek, 280))
                    .fixedSize(horizontal: false, vertical: true)
                    .onGeometryChange(for: CGFloat.self) { [fold] in $0.size.height + fold.cardSaving } action: { height in
                        if offer.plan == .yearly {
                            roomyCard = height
                            refold()
                        }
                    }
                }
            }
            .scrollTargetLayout()
        }
        .contentMargins(.horizontal, 20, for: .scrollContent)
        .scrollTargetBehavior(.viewAligned)
        .scrollIndicators(.hidden)
        .scrollClipDisabled()
        .scrollPosition(id: $planInView)
        .scrollDisabled(model.isPurchasing)
        .onScrollPhaseChange { _, phase in
            if phase == .interacting {
                hasSwipedPlans = true
            }
        }
        .onChange(of: planInView) { _, plan in
            if hasSwipedPlans, let plan {
                model.selected(plan)
            }
        }
    }

    private var smallPrint: some View {
        VStack(spacing: 0) {
            // Lifetime renews nothing: the note fades out under it, keeping its room so nothing moves
            Text("Subscriptions renew automatically. Cancel anytime in Settings.")
                .font(.footnote.weight(.semibold))
                .foregroundStyle(.secondary)
                .padding(.top, DS.Space.card)
                .padding(.horizontal, 32)
                .visible(planInView != .lifetime)
                .animation(.easeOut(duration: 0.2), value: planInView)
            if let giftEndsAt = model.giftEndsAt {
                HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
                    Image(systemName: "gift.fill")
                        .foregroundStyle(PlusPalette.accent)
                        .accessibilityHidden(true)
                    Text(emphasized(
                        "Busu+ is yours free until **\(giftEndsAt.formatted(PlusDayFormat(locale: locale)))**. Subscribe now and billing starts today.",
                        bold: .subheadline.weight(.heavy)
                    ))
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .font(.subheadline.weight(.semibold))
                .multilineTextAlignment(.leading)
                .padding(.vertical, DS.Space.m)
                .padding(.horizontal, DS.Space.card)
                .background(PlusPalette.chip, in: .rect(cornerRadius: DS.Radii.card))
                .padding(.top, DS.Space.card)
                .padding(.horizontal, 28)
            }
            Text(emphasized(
                "The live map, timetables, arrivals and favorites **stay free, forever**.",
                bold: .callout.weight(.heavy)
            ))
            .font(.callout.weight(.bold))
            .foregroundStyle(.secondary)
            .padding(.top, 28)
            .padding(.horizontal, 40)
        }
        .multilineTextAlignment(.center)
    }

    private var maker: some View {
        VStack(alignment: .leading, spacing: 0) {
            PlusBusArt.side.image
                .resizable()
                .scaledToFit()
                .frame(maxWidth: .infinity)
                .padding(.horizontal, DS.Space.xl)
            VStack(alignment: .leading, spacing: 0) {
                Text("For Cluj. From Cluj.")
                    .font(.subheadline.weight(.heavy))
                Text("Made by one person, with love.")
                    .font(.system(.title, weight: .black))
                    .padding(.top, 6)
                    .padding(.bottom, 10)
                    .accessibilityAddTraits(.isHeader)
                HStack(alignment: .firstTextBaseline, spacing: 7) {
                    Image(systemName: "heart.fill")
                        .accessibilityHidden(true)
                    Text("No ads and no account. Busu+ keeps the servers running.")
                }
                .font(.subheadline.weight(.bold))
                .foregroundStyle(PlusPalette.accent)
            }
            .padding(.top, 26)
            .padding(.horizontal, DS.Space.xl)
        }
    }

    private var footer: some View {
        VStack(alignment: .leading, spacing: DS.Space.xs) {
            footerRow("arrow.up", "Back to plans", tint: PlusPalette.accent) {
                withAnimation(.smooth) { position.scrollTo(edge: .top) }
            }
            footerRow("arrow.clockwise", "Restore purchases") {
                Task { await model.restore() }
            }
            if model.hasPurchase {
                footerRow("creditcard", "Manage subscription") {
                    Telemetry.track(.manageSubscriptionOpened)
                    isManagingSubscription = true
                }
            }
            footerRow("hand.raised", "Privacy") { open(AppLinks.privacy) }
            footerRow("doc.text", "Terms") { open(AppLinks.terms) }
        }
        .padding(.top, 34)
        .padding(.horizontal, DS.Space.xl)
        .padding(.bottom, 56)
        .disabled(model.isPurchasing)
        .manageSubscriptionsSheet(isPresented: $isManagingSubscription)
    }

    private func footerRow(
        _ symbol: String, _ title: LocalizedStringKey, tint: Color = .secondary, action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            HStack(spacing: DS.Space.m) {
                Image(systemName: symbol)
                    .frame(width: 24)
                    .accessibilityHidden(true)
                Text(title)
            }
            .font(.body.weight(.semibold))
            .foregroundStyle(tint)
            .frame(maxWidth: .infinity, minHeight: 46, alignment: .leading)
            .contentShape(.rect)
        }
        .buttonStyle(PressScaleStyle())
    }

    // MARK: - Helpers

    private var heroScale: CGFloat {
        min(width / PlusHeroArt.size.width, 1)
    }

    /// The scroll offset at which the slide's title reaches the bar.
    private var titleUnderBar: CGFloat {
        artHeight * fold.artScale - topInset - Self.barHeight
    }

    /// The art's height before any squeeze.
    private var artHeight: CGFloat {
        heroScale * PlusHeroArt.size.height
    }

    /// Tightens the first screen until the yearly card fits above the fold.
    private func refold() {
        guard screenHeight > 0, roomyHero > 0, roomyCard > 0 else { return }
        let fitting = PlusFold.fitting(
            screen: screenHeight, roomyHero: roomyHero, roomyCard: roomyCard, artHeight: artHeight
        )
        // a third of a point is rounding, not a new layout
        if abs(fitting.squeeze - fold.squeeze) > 0.01 {
            fold = fitting
        }
    }

    private func status(of plan: PlusPlan) -> PlusPlanCard.Status {
        guard case let .purchasing(buying) = model.phase else { return .ready }
        return buying == plan ? .purchasing : .waiting
    }

    private func close() {
        model.dismissed()
        onClose()
    }

    private func open(_ string: String) {
        if let url = URL(string: string) {
            openURL(url)
        }
    }

    private var noticeShown: Binding<Bool> {
        Binding { model.notice != nil } set: {
            if !$0 {
                model.notice = nil
            }
        }
    }

    /// The bold run heavier and in the primary colour, the rest in the text's own.
    private func emphasized(_ resource: LocalizedStringResource, bold: Font) -> AttributedString {
        var text = AttributedString(localized: resource)
        for run in text.runs where run.inlinePresentationIntent?.contains(.stronglyEmphasized) == true {
            text[run.range].foregroundColor = .primary
            text[run.range].font = bold
        }
        return text
    }
}

/// The gift chip's icon and text, a little tighter than a `Label`'s.
private struct GiftChipLabelStyle: LabelStyle {
    func makeBody(configuration: Configuration) -> some View {
        HStack(spacing: 5) {
            configuration.icon
            configuration.title
        }
    }
}

/// The Busu+ lockup and the close button, glass floating over the hero and
/// the page scrolling under them.
private struct PlusTopBar: View {
    let isCovered: Bool
    let giftEndsAt: Date?
    let isPurchasing: Bool
    let onClose: () -> Void
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        HStack {
            lockup
            Spacer()
            HeaderCloseButton(action: onClose)
                .opacity(isPurchasing ? 0.35 : 1)
                .disabled(isPurchasing)
        }
        .padding(.horizontal, DS.Space.l)
        .padding(.bottom, DS.Space.s)
        // dark glass on the purple hero, in both themes
        .environment(\.colorScheme, isCovered ? colorScheme : .dark)
        .animation(.easeOut(duration: 0.2), value: isCovered)
    }

    private var lockup: some View {
        HStack(spacing: DS.Space.s) {
            PlusLockup()
            if let giftEndsAt = giftEndsAt {
                Label {
                    Text("free until \(Plus.day(giftEndsAt, month: .abbreviated))")
                } icon: {
                    Image(systemName: "gift.fill")
                }
                .labelStyle(GiftChipLabelStyle())
                .font(.system(size: 13, weight: .heavy))
            }
        }
        .foregroundStyle(.primary)
        .padding(.horizontal, DS.Space.m)
        .frame(height: HeaderGlassButton.glassSize)
        .modifier(GlassCapsule())
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }
}

private extension PlusPaywallModel.Notice {
    var title: Text {
        switch self {
        case .purchaseFailed: Text("The purchase didn’t go through")
        case .purchasePending: Text("Waiting for approval")
        case .restored: Text("Busu+ is back")
        case .nothingToRestore: Text("Nothing to restore")
        #if DEBUG
            case .restoreUnavailable: Text(verbatim: "Restore (Debug)")
        #endif
        }
    }

    var message: Text {
        switch self {
        case .purchaseFailed: Text("Nothing was charged. Try again in a moment.")
        case .purchasePending: Text("Busu+ turns on as soon as the purchase is approved.")
        case .restored: Text("Thank you for staying with Busu.")
        case .nothingToRestore: Text("This Apple Account hasn’t bought Busu+ yet.")
        #if DEBUG
            case .restoreUnavailable:
                Text(verbatim: "No RevenueCat key in this build. Force access in Settings → Developer → Busu+ paywall.")
        #endif
        }
    }
}
