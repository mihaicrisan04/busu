import SwiftUI

/// Monochrome glyph + title (+ optional footnote): the label of every Settings
/// row. The tint (`.primary` by default) is set on the whole label so Button
/// rows don't pick up the accent tint.
struct SettingsRowLabel: View {
    let icon: String
    let title: LocalizedStringKey
    var subtitle: LocalizedStringKey?
    var tint: Color = .primary
    /// A Busu+ chip after the title: the setting needs Busu+ (BUSU-122).
    var needsPlus = false

    var body: some View {
        HStack(spacing: DS.Space.m) {
            Image(systemName: icon)
                .font(.title3.weight(.medium))
                .frame(width: 28)
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: DS.Space.s) {
                    Text(title)
                    if needsPlus {
                        PlusBadge(text: Text(verbatim: "Busu+"))
                    }
                }
                if let subtitle {
                    Text(subtitle)
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .foregroundStyle(tint)
        .padding(.vertical, DS.Space.xs)
    }
}

extension View {
    /// Flighty row treatment on a grouped list: no card fill (the row sits
    /// straight on the sheet) and the hairline runs from the glyph's leading
    /// edge, not from the title.
    func settingsRow() -> some View {
        listRowBackground(Color.clear)
            .alignmentGuide(.listRowSeparatorLeading) { _ in 0 }
    }
}

/// Settings' Busu+ row: the PLUS chip, then Busu+ and where it stands, all in
/// trolleybus purple.
struct PlusSettingsRow: View {
    let status: LocalizedStringKey

    var body: some View {
        HStack(spacing: DS.Space.l) {
            VStack(alignment: .leading, spacing: 2) {
                PlusLockup(size: 22)
                Text(status)
                    .font(.subheadline.weight(.semibold))
            }
            Spacer(minLength: DS.Space.s)
            Image(systemName: "chevron.right")
                .font(.body.weight(.bold))
                .accessibilityHidden(true)
        }
        .foregroundStyle(PlusPalette.accent)
        .padding(.vertical, DS.Space.s)
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
    }
}
