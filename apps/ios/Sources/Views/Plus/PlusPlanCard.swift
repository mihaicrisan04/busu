import SwiftUI

/// One plan, Flighty's order: what it costs, Continue, then what you get.
struct PlusPlanCard: View {
    enum Status {
        case ready, purchasing, waiting
    }

    let offer: PlusOffer
    let status: Status
    var fold = PlusFold()
    let onContinue: () -> Void

    @ScaledMetric(relativeTo: .caption) private var badgeSize: CGFloat = 13
    @ScaledMetric(relativeTo: .title) private var titleSize: CGFloat = 28
    @ScaledMetric(relativeTo: .largeTitle) private var priceSize: CGFloat = 38
    @ScaledMetric(relativeTo: .title3) private var periodSize: CGFloat = 20
    @ScaledMetric(relativeTo: .callout) private var detailSize: CGFloat = 16
    @AppStorage(PlusTicketLayout.storageKey) private var ticketLayout = PlusTicketLayout.shipping

    private var isGold: Bool {
        offer.plan == .lifetime
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            summary
            if let tickets = offer.ticketsPerMonth {
                PlusTicketRow(count: tickets, layout: ticketLayout)
                    .padding(.top, fold.ticketsGap)
            }
            continueButton
                .padding(.top, fold.continueGap)
            perks
                .padding(.top, fold.perksGap)
        }
        .padding(.horizontal, 20)
        .padding(.vertical, fold.cardVerticalPadding)
        .frame(maxWidth: .infinity, alignment: .leading)
        .overlay(alignment: .topTrailing) {
            if isGold {
                AppIcon.gold.image
                    .resizable()
                    .frame(width: 52, height: 52)
                    .padding(18)
            }
        }
        .background(
            isGold ? PlusPalette.goldCard : Color(.secondarySystemGroupedBackground),
            in: .rect(cornerRadius: DS.Radii.cardFrame)
        )
        .shadow(color: .black.opacity(0.06), radius: 1.5, y: 1)
        .opacity(status == .waiting ? 0.4 : 1)
        .disabled(status != .ready)
        .animation(DS.Motion.snappy, value: status)
    }

    // MARK: - Parts

    private var summary: some View {
        VStack(alignment: .leading, spacing: 0) {
            PlusBadge(text: Text(badge), isGold: isGold)
            Text(title)
                .font(.system(size: titleSize, weight: .black))
                .padding(.top, DS.Space.card)
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text(verbatim: offer.price)
                    .font(.system(size: priceSize, weight: .black))
                    .monospacedDigit()
                    .contentTransition(.numericText())
                if let period {
                    Text(period)
                        .font(.system(size: periodSize, weight: .heavy))
                        .foregroundStyle(.secondary)
                }
            }
            .lineLimit(1)
            .minimumScaleFactor(0.7)
            .padding(.top, 6)
            HStack(spacing: DS.Space.s) {
                subtitle
                if let savings = offer.savingsPercent, savings > 0 {
                    Text(verbatim: "−\(savings)%")
                        .font(.system(size: badgeSize, weight: .black))
                        .foregroundStyle(PlusPalette.ctaInk)
                        .padding(.vertical, 2)
                        .padding(.horizontal, DS.Space.s)
                        .background(PlusPalette.cta, in: .rect(cornerRadius: DS.Radii.pill))
                }
            }
            .font(.system(size: detailSize, weight: .bold))
            .foregroundStyle(.secondary)
            .padding(.top, 2)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(accessibilitySummary)
    }

    private var continueButton: some View {
        Button(action: onContinue) {
            ZStack {
                Text("Continue")
                    .opacity(status == .purchasing ? 0 : 1)
                if status == .purchasing {
                    ProgressView()
                        .tint(isGold ? PlusPalette.goldCTAInk : PlusPalette.ctaInk)
                        .accessibilityLabel("Purchasing")
                }
            }
        }
        .buttonStyle(PrimaryButtonStyle(
            fill: isGold ? PlusPalette.goldCTA : PlusPalette.cta,
            ink: isGold ? PlusPalette.goldCTAInk : PlusPalette.ctaInk
        ))
        .accessibilityHint(Text(title))
    }

    private var perks: some View {
        VStack(alignment: .leading, spacing: DS.Space.m) {
            ForEach(Array(rows.enumerated()), id: \.offset) { _, row in
                HStack(spacing: 10) {
                    Image(systemName: row.symbol)
                        .foregroundStyle(isGold ? PlusPalette.goldInk : PlusPalette.accent)
                        .frame(width: 22)
                        .accessibilityHidden(true)
                    row.text
                }
            }
        }
        .font(.system(size: detailSize, weight: .bold))
        .foregroundStyle(.secondary)
    }

    // MARK: - Copy

    private var badge: LocalizedStringKey {
        switch offer.plan {
        case .yearly: "Best value"
        case .monthly: "Most flexible"
        case .lifetime: "One payment"
        }
    }

    private var title: LocalizedStringKey {
        switch offer.plan {
        case .yearly: "Yearly"
        case .monthly: "Monthly"
        case .lifetime: "Lifetime"
        }
    }

    private var period: LocalizedStringKey? {
        switch offer.plan {
        case .yearly: "/year"
        case .monthly: "/month"
        case .lifetime: nil
        }
    }

    @ViewBuilder
    private var subtitle: some View {
        switch offer.plan {
        case .yearly:
            if let perMonth = offer.pricePerMonth {
                Text("\(perMonth) a month")
            }
        case .monthly: Text("Cancel anytime.")
        case .lifetime: Text(verbatim: " ") // keeps the line so the cards stay level
        }
    }

    private var rows: [(symbol: String, text: Text)] {
        let check = "checkmark.circle.fill"
        let widgets = (check, Text("Widgets and Live Activities"))
        switch offer.plan {
        case .yearly:
            var rows = [widgets, (check, Text("App icons"))]
            if let months = offer.monthsOfMonthly {
                rows.append((check, Text("12 months for the price of \(months)")))
            }
            return rows
        case .monthly:
            return [widgets, (check, Text("App icons")), (check, Text("Switch to Yearly whenever you like"))]
        case .lifetime:
            return [
                widgets,
                ("star.fill", Text("App icons, the gold one too")),
                (check, Text("And what I add next")),
                ("cup.and.saucer.fill", Text("Coffee in Cluj, my treat"))
            ]
        }
    }

    private var accessibilitySummary: Text {
        switch offer.plan {
        case .yearly:
            Text("Yearly, \(offer.price) a year, \(offer.pricePerMonth ?? offer.price) a month")
        case .monthly:
            Text("Monthly, \(offer.price) a month")
        case .lifetime:
            Text("Lifetime, \(offer.price), one payment")
        }
    }
}
