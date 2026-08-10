import SwiftUI
import UIKit

/// Quick ticket purchase for the viewed line — two flat tiles: an SMS ticket
/// (iMessage to CTP's 7479 with the line number prefilled) and the 24pay app.
/// Each tile is bordered in the brand colour of the app it opens.
struct BuyTicketsSection: View {
    let shortName: String
    let color: Color
    let routeType: Int

    private static let iMessageGreen = Color(red: 0.24, green: 0.78, blue: 0.35)
    private static let pay24Yellow = Color(red: 0.93, green: 0.85, blue: 0.16)

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.s) {
            LeadInSubtitle {
                Text("Buy a ticket for")
                LineChip(shortName: shortName, color: color, routeType: routeType)
            }
            HStack(spacing: DS.Space.m) {
                TicketTile(brand: Self.iMessageGreen, label: "SMS ticket", action: openSMS) {
                    HStack(spacing: DS.Space.s) {
                        Image("TicketIMessage")
                            .resizable()
                            .scaledToFit()
                            .frame(height: 30)
                        VStack(alignment: .leading, spacing: 1) {
                            Text("SMS ticket")
                                .font(.subheadline.weight(.bold))
                            Text("Send \(shortName) to 7479")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                    }
                }
                TicketTile(brand: Self.pay24Yellow, label: "24pay", action: open24Pay) {
                    Image("Ticket24PayFull")
                        .resizable()
                        .scaledToFit()
                        .frame(height: 28)
                }
            }
        }
    }

    /// CTP Cluj SMS ticketing: text the line number to 7479.
    private func openSMS() {
        guard let url = URL(string: "sms:7479&body=\(shortName)") else { return }
        UIApplication.shared.open(url)
    }

    /// Opens 24pay if installed, otherwise its App Store page. The app's URL
    /// scheme is undocumented, so a few likely candidates (declared in
    /// LSApplicationQueriesSchemes) are probed and the first registered one wins.
    private func open24Pay() {
        let candidates = ["24pay://", "twentyfourpay://", "ro.24pay://", "com.twentyfourpay://"]
        if let appURL = candidates.lazy
            .compactMap(URL.init)
            .first(where: UIApplication.shared.canOpenURL)
        {
            UIApplication.shared.open(appURL)
        } else if let storeURL = URL(string: "https://apps.apple.com/ro/app/24pay/id1282006921") {
            UIApplication.shared.open(storeURL)
        }
    }
}

/// One ticket option on a card surface with a brand-coloured border and the
/// litCard rim. Pressing flashes a brand-tinted wash and taps out a haptic.
private struct TicketTile<Content: View>: View {
    let brand: Color
    let label: LocalizedStringKey
    let action: () -> Void
    @ViewBuilder var content: () -> Content

    @State private var tapFeedback = false

    var body: some View {
        Button {
            tapFeedback.toggle()
            action()
        } label: {
            content()
                .frame(maxWidth: .infinity)
                .frame(height: 64)
                .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
                .overlay {
                    RoundedRectangle(cornerRadius: DS.Radii.card)
                        .strokeBorder(brand.opacity(0.8), lineWidth: 1.5)
                }
                .litCard(cornerRadius: DS.Radii.card, intensity: 1.8)
                .contentShape(.rect(cornerRadius: DS.Radii.card))
        }
        .buttonStyle(TicketPressStyle(brand: brand))
        .sensoryFeedback(.impact, trigger: tapFeedback)
        .accessibilityLabel(label)
    }
}

/// Press state for a ticket tile: a brand-tinted wash over the surface, so the
/// touch clearly lands on that tile (no scale — the tiles stay planted).
private struct TicketPressStyle: ButtonStyle {
    let brand: Color

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .overlay {
                RoundedRectangle(cornerRadius: DS.Radii.card)
                    .fill(brand.opacity(configuration.isPressed ? 0.16 : 0))
            }
            .animation(.snappy(duration: 0.2), value: configuration.isPressed)
    }
}
