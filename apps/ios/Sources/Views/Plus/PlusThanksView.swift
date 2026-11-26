import StoreKit
import SwiftUI

/// After a purchase: thanks and what's now theirs. A subscription opens on
/// the bus's windows, its passengers facing you; Lifetime on the gold
/// icon and the coffee.
struct PlusThanksView: View {
    let plan: PlusPlan
    /// Lifetime was bought while a subscription still renews: one tap opens
    /// Apple's sheet to turn the renewal off, since the app can't.
    var renewingSubscription = false
    let onDone: () -> Void

    @State private var isManagingSubscription = false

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
                    .padding(.horizontal, 32)
                    if renewingSubscription {
                        renewalNote
                    }
                }
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity)
                .padding(.top, isLifetime ? 72 : 48)
            }
            .scrollBounceBehavior(.basedOnSize)
            actions
                .padding(.horizontal, 32)
        }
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
                    AppIcon.gold.image
                        .resizable()
                        .frame(width: 92, height: 92)
                        .rotationEffect(.degrees(8))
                        .shadow(color: .black.opacity(0.2), radius: 7, y: 6)
                        .offset(x: 22, y: 6)
                }
        } else {
            PlusBusArt.windows.image
                .resizable()
                .scaledToFit()
                .frame(maxWidth: .infinity)
        }
    }

    private var renewalNote: some View {
        VStack(spacing: DS.Space.m) {
            Text("Lifetime already covers you. Your subscription only needs its renewal turned off.")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.secondary)
            Button("Turn off renewal") {
                Telemetry.track(.manageSubscriptionOpened)
                isManagingSubscription = true
            }
            .font(.headline.weight(.bold))
            .foregroundStyle(PlusPalette.accent)
            .buttonStyle(PressScaleStyle())
        }
        .padding(.vertical, DS.Space.m)
        .padding(.horizontal, DS.Space.card)
        .frame(maxWidth: 340)
        .background(PlusPalette.chip, in: .rect(cornerRadius: DS.Radii.card))
        .padding(.top, DS.Space.xl)
        .padding(.horizontal, 28)
        .manageSubscriptionsSheet(isPresented: $isManagingSubscription)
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
                Button("Use the gold icon") {
                    Task {
                        await AppIconStore.shared.select(.gold)
                        onDone()
                    }
                }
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
