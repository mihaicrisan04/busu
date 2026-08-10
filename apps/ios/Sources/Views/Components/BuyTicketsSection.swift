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
                TicketTile(image: "TicketIMessage", brand: Self.iMessageGreen, label: "SMS ticket", action: openSMS)
                TicketTile(image: "Ticket24Pay", brand: Self.pay24Yellow, label: "24pay", action: open24Pay)
            }
        }
    }

    /// CTP Cluj SMS ticketing: text the line number to 7479.
    private func openSMS() {
        guard let url = URL(string: "sms:7479&body=\(shortName)") else { return }
        UIApplication.shared.open(url)
    }

    /// Opens 24pay if installed, otherwise its App Store page.
    private func open24Pay() {
        guard let appURL = URL(string: "twentyfourpay://"),
              let storeURL = URL(string: "https://apps.apple.com/ro/app/24pay/id1282006921")
        else { return }
        UIApplication.shared.open(appURL) { opened in
            if !opened {
                UIApplication.shared.open(storeURL)
            }
        }
    }
}

/// One ticket option: the app's logo on a card surface with a brand-coloured
/// border and the litCard rim. Pressing flashes a brand-tinted fill, scales the
/// whole tile down, and taps out a haptic.
private struct TicketTile: View {
    let image: String
    let brand: Color
    let label: LocalizedStringKey
    let action: () -> Void

    @State private var tapFeedback = false

    var body: some View {
        Button {
            tapFeedback.toggle()
            action()
        } label: {
            Image(image)
                .resizable()
                .scaledToFit()
                .frame(height: 34)
                .frame(maxWidth: .infinity)
                .frame(height: 64)
                .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
                .overlay {
                    RoundedRectangle(cornerRadius: DS.Radii.card)
                        .strokeBorder(brand.opacity(0.8), lineWidth: 1.5)
                }
                .litCard(cornerRadius: DS.Radii.card, shadow: true)
                .contentShape(.rect(cornerRadius: DS.Radii.card))
        }
        .buttonStyle(TicketPressStyle(brand: brand))
        .sensoryFeedback(.impact, trigger: tapFeedback)
        .accessibilityLabel(label)
    }
}

/// Press state for a ticket tile: brand-tinted wash over the surface plus the
/// standard scale-down, so the touch clearly lands on that tile.
private struct TicketPressStyle: ButtonStyle {
    let brand: Color

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .overlay {
                RoundedRectangle(cornerRadius: DS.Radii.card)
                    .fill(brand.opacity(configuration.isPressed ? 0.16 : 0))
            }
            .scaleEffect(configuration.isPressed ? 0.96 : 1)
            .animation(.snappy(duration: 0.2), value: configuration.isPressed)
    }
}
