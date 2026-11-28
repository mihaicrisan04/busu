import SwiftUI

/// Monochrome glyph + title (+ optional footnote): the label of every Settings
/// row. The tint (`.primary` by default) is set on the whole label so Button
/// rows don't pick up the accent tint.
struct SettingsRowLabel: View {
    let icon: String
    let title: LocalizedStringKey
    var subtitle: LocalizedStringKey?
    var tint: Color = .primary

    /// The glyph's column; the title starts `iconWidth + DS.Space.m` in.
    static let iconWidth: CGFloat = 28

    var body: some View {
        HStack(spacing: DS.Space.m) {
            Image(systemName: icon)
                .font(.title3.weight(.medium))
                .frame(width: Self.iconWidth)
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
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

/// A tappable row's label: the row label, then an optional value and a
/// trailing accessory, both neutral grey (a Button would tint them), and the
/// whole row hit-tests. The accessory is decorative: VoiceOver reads the
/// title and the Button's hint. Defaults to the "leaves the app" arrow.
struct SettingsActionLabel: View {
    let icon: String
    let title: LocalizedStringKey
    var subtitle: LocalizedStringKey?
    var value: String?
    var accessory = "arrow.up.right"

    var body: some View {
        HStack(spacing: DS.Space.s) {
            SettingsRowLabel(icon: icon, title: title, subtitle: subtitle)
            Spacer(minLength: DS.Space.s)
            if let value {
                Text(verbatim: value)
                    .foregroundStyle(Color(.secondaryLabel))
            }
            Image(systemName: accessory)
                .font(.footnote.weight(.semibold))
                .foregroundStyle(Color(.tertiaryLabel))
                .accessibilityHidden(true)
        }
        .contentShape(.rect)
    }
}

/// A Settings switch: the row label and a brand-tinted toggle.
struct SettingsToggle: View {
    @Binding var isOn: Bool
    let icon: String
    let title: LocalizedStringKey
    var subtitle: LocalizedStringKey?

    var body: some View {
        Toggle(isOn: $isOn) {
            SettingsRowLabel(icon: icon, title: title, subtitle: subtitle)
        }
        .tint(Color.brandAccent)
        .settingsRow()
    }
}

/// A hand-built section's header, as the grouped list draws one: the title
/// sits on the bottom of a fixed-height band, over the hairline that follows.
struct SettingsSectionHeader: View {
    let title: LocalizedStringKey
    var minHeight: CGFloat = 58
    var margin = DS.Space.sheet

    var body: some View {
        Text(title)
            .font(.headline)
            .foregroundStyle(.secondary)
            .accessibilityAddTraits(.isHeader)
            .padding(.horizontal, margin)
            .padding(.bottom, DS.Space.s)
            .frame(maxWidth: .infinity, minHeight: minHeight, alignment: .bottomLeading)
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

/// Settings' Busu+ row: Busu+ over where it stands, all in trolleybus purple.
struct PlusSettingsRow: View {
    let status: LocalizedStringKey
    /// An SF Symbol before the status: the gift while it runs.
    var symbol: String?

    var body: some View {
        HStack(spacing: DS.Space.l) {
            VStack(alignment: .leading, spacing: 2) {
                PlusLockup(size: 22)
                HStack(spacing: DS.Space.xs) {
                    if let symbol {
                        Image(systemName: symbol)
                            .accessibilityHidden(true)
                    }
                    Text(status)
                }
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
