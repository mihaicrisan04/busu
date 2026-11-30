import SwiftUI

/// The gift's header, the same on the onboarding page and Settings → Busu+:
/// the "Free until" chip, "Busu+ is already on", then the caller's message.
struct PlusGiftIntro: View {
    /// `Plus.giftEndsAt`: the chip's date.
    let until: Date
    /// The text under the title: the onboarding subtitle or the Settings details body.
    let message: Text
    /// False holds the three back; turning it true brings them in one after
    /// another, starting `revealDelay` seconds later.
    var isRevealed = true
    var revealDelay: Double = 0

    var body: some View {
        VStack(spacing: DS.Space.s) {
            PlusGiftChip(until: until)
                .padding(.bottom, DS.Space.s)
                .reveal(isRevealed, delay: revealDelay)
            Text("Busu+ is already on")
                .font(.largeTitle.weight(.heavy))
                .accessibilityAddTraits(.isHeader)
                .reveal(isRevealed, delay: revealDelay + 0.1)
            message
                .font(.body.weight(.medium))
                .foregroundStyle(.secondary)
                .reveal(isRevealed, delay: revealDelay + 0.2)
        }
        .multilineTextAlignment(.center)
    }
}

/// The gift's purple chip: "Free until 8 March" by default, or the caller's
/// text about the gift.
struct PlusGiftChip: View {
    let text: Text

    init(until: Date) {
        text = Text("Free until \(Plus.day(until))")
    }

    init(_ text: Text) {
        self.text = text
    }

    var body: some View {
        PlusBadge(text: text, symbol: "gift.fill", size: 15)
    }
}
