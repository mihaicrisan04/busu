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
    @State private var topInset: CGFloat = 0
    @State private var isCovered = false
    @State private var position = ScrollPosition(edge: .top)
    @State private var planInView: PlusPlan? = .yearly
    @State private var hasSwipedPlans = false

    /// How far the plan cards rise into the hero.
    private static let cardsOverlap: CGFloat = 104
    /// The next card peeks this much past the screen's edge.
    private static let cardPeek: CGFloat = 36

    var body: some View {
        ZStack {
            if case let .thanks(plan) = model.phase {
                PlusThanksView(plan: plan, onDone: close)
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
        .onAppear {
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
        // frosted once the slide's title reaches the bar
        .onScrollGeometryChange(for: Bool.self) { geometry in
            geometry.contentOffset.y + geometry.contentInsets.top > heroScale * PlusHeroArt.size.height - topInset - 52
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
        PlusHeroCarousel(scale: heroScale)
            .padding(.bottom, 128)
            .background(PlusPalette.hero)
    }

    private var plans: some View {
        ScrollView(.horizontal) {
            HStack(alignment: .top, spacing: DS.Space.m) {
                ForEach(model.offers) { offer in
                    PlusPlanCard(offer: offer, status: status(of: offer.plan)) {
                        Task { await model.purchase(offer.plan) }
                    }
                    .frame(width: max(width - 20 - DS.Space.m - Self.cardPeek, 280))
                    .fixedSize(horizontal: false, vertical: true)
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
            Text("Subscriptions renew automatically. Cancel anytime in Settings.")
                .font(.footnote.weight(.semibold))
                .foregroundStyle(.secondary)
                .padding(.top, DS.Space.card)
                .padding(.horizontal, 32)
            if let giftEndsAt = model.giftEndsAt {
                HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
                    Image(systemName: "gift.fill")
                        .foregroundStyle(PlusPalette.accent)
                        .accessibilityHidden(true)
                    Text(emphasized(
                        "Busu+ is yours free until **\(day(giftEndsAt))**. Subscribe now and billing starts today.",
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
                "The live map, timetables, arrivals and favorites **stay free**.", bold: .callout.weight(.heavy)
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
            Image(decorative: "PlusMakerBus")
                .resizable()
                .scaledToFit()
                .frame(maxWidth: .infinity)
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
            footerRow("hand.raised", "Privacy") { open(AppLinks.privacy) }
            footerRow("doc.text", "Terms") { open(AppLinks.terms) }
        }
        .padding(.top, 34)
        .padding(.horizontal, DS.Space.xl)
        .padding(.bottom, 56)
        .disabled(model.isPurchasing)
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

    /// "8 martie", "March 8"
    private func day(_ date: Date) -> String {
        date.formatted(Date.FormatStyle(locale: locale).day().month(.wide))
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

/// The Busu+ lockup and the close button float over the hero; once the page
/// scrolls under them a bar material keeps them legible.
private struct PlusTopBar: View {
    let isCovered: Bool
    let giftEndsAt: Date?
    let isPurchasing: Bool
    let onClose: () -> Void

    var body: some View {
        HStack {
            lockup
            Spacer()
            Button(action: onClose) {
                Image(systemName: "xmark")
                    .font(.system(size: 17, weight: .bold))
                    .foregroundStyle(isCovered ? Color.secondary : .white)
                    .frame(width: 44, height: 44)
                    .background(isCovered ? Color(.secondarySystemFill) : PlusPalette.onHero, in: .circle)
            }
            .accessibilityLabel("Close")
            .opacity(isPurchasing ? 0.35 : 1)
            .disabled(isPurchasing)
        }
        .padding(.horizontal, DS.Space.l)
        .padding(.bottom, DS.Space.s)
        .background(alignment: .bottom) {
            if isCovered {
                Rectangle()
                    .fill(.bar)
                    .overlay(alignment: .bottom) { Hairline() }
                    .ignoresSafeArea(edges: .top)
                    .transition(.opacity)
            }
        }
        .animation(.easeOut(duration: 0.2), value: isCovered)
    }

    private var lockup: some View {
        HStack(spacing: 6) {
            Text(verbatim: "Busu")
                .font(.system(size: 18, weight: .black))
            Text(verbatim: "+")
                .font(.system(size: 18, weight: .black))
                .foregroundStyle(isCovered ? PlusPalette.ctaInk : PlusPalette.hero)
                .frame(minWidth: 24, minHeight: 24)
                .background(isCovered ? PlusPalette.cta : .white, in: .rect(cornerRadius: DS.Radii.pill))
            if let giftEndsAt = giftEndsAt {
                Label {
                    Text("free until \(Text(giftEndsAt, format: .dateTime.day().month(.abbreviated)))")
                } icon: {
                    Image(systemName: "gift.fill")
                }
                .labelStyle(GiftChipLabelStyle())
                .font(.system(size: 13, weight: .heavy))
                .padding(.trailing, 2)
            }
        }
        .foregroundStyle(isCovered ? Color.primary : .white)
        .padding(.leading, DS.Space.m)
        .padding(.trailing, 5)
        .frame(height: 34)
        .background(isCovered ? Color(.secondarySystemFill) : PlusPalette.onHero, in: .capsule)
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
