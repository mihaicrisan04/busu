import SwiftUI

/// After a purchase: thanks, what's now theirs, and for Nașul lui Busu the
/// gold icon and the coffee.
struct PlusThanksView: View {
    let plan: PlusPlan
    let onDone: () -> Void

    @ScaledMetric(relativeTo: .largeTitle) private var titleSize: CGFloat = 36
    @ScaledMetric(relativeTo: .body) private var lineSize: CGFloat = 18

    private var isLifetime: Bool {
        plan == .lifetime
    }

    var body: some View {
        VStack(spacing: 0) {
            ScrollView {
                VStack(spacing: 0) {
                    art
                        .accessibilityHidden(true)
                    Text("Thank you!")
                        .font(.system(size: titleSize, weight: .black))
                        .padding(.top, 40)
                        .padding(.bottom, DS.Space.m)
                        .accessibilityAddTraits(.isHeader)
                    VStack(spacing: DS.Space.xs) {
                        ForEach(Array(lines.enumerated()), id: \.offset) { _, line in
                            line
                        }
                    }
                    .font(.system(size: lineSize, weight: .semibold))
                    .foregroundStyle(.secondary)
                    .frame(maxWidth: 340)
                }
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity)
                .padding(.top, 72)
            }
            .scrollBounceBehavior(.basedOnSize)
            actions
        }
        .padding(.horizontal, 32)
        .padding(.bottom, DS.Space.l)
        .background(Color(.systemGroupedBackground))
    }

    @ViewBuilder
    private var art: some View {
        if isLifetime {
            Image(decorative: "PlusNasulCoffee")
                .resizable()
                .frame(width: 230, height: 230)
                .overlay(alignment: .bottomTrailing) {
                    Image(decorative: "PlusIconGold")
                        .resizable()
                        .frame(width: 92, height: 92)
                        .rotationEffect(.degrees(8))
                        .shadow(color: .black.opacity(0.2), radius: 7, y: 6)
                        .offset(x: 22, y: 6)
                }
        } else {
            Image(decorative: "PlusIconPurple")
                .resizable()
                .frame(width: 150, height: 150)
                .shadow(color: .black.opacity(0.2), radius: 7, y: 6)
                .padding(.vertical, 40)
        }
    }

    private var lines: [Text] {
        switch plan {
        case .lifetime:
            [
                Text("Busu+ is yours for life, and so is the gold icon."),
                Text("Write to me when you’re in Cluj. The coffee’s on me.")
            ]
        case .yearly:
            [Text("Busu+ is on for the whole year."), Text("The widgets, the Lock Screen and the icons are yours.")]
        case .monthly:
            [Text("Busu+ is on."), Text("The widgets, the Lock Screen and the icons are yours.")]
        }
    }

    @ViewBuilder
    private var actions: some View {
        if isLifetime {
            VStack(spacing: DS.Space.l) {
                // the icon switch itself is BUSU-60; for now it closes like Done
                Button("Use the gold icon", action: onDone)
                    .buttonStyle(PrimaryButtonStyle(fill: PlusPalette.goldCTA, ink: PlusPalette.goldCTAInk))
                Button("Done", action: onDone)
                    .font(.title3.weight(.bold))
                    .foregroundStyle(PlusPalette.accent)
            }
        } else {
            Button("Done", action: onDone)
                .buttonStyle(PrimaryButtonStyle(fill: PlusPalette.cta, ink: PlusPalette.ctaInk))
        }
    }
}
