import SwiftUI

/// Settings → Busu+ while the gift runs: what the gift is, everything in
/// Busu+, the widgets to start with, and the plans for after it. Pops back to
/// Settings once access stops being the gift (it ended, or a plan was bought),
/// where the Busu+ row shows the new state. Laid out by hand on Paper's rhythm
/// (1AV1-0), with the grouped list's headers, rows and hairlines.
struct PlusGiftView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var showsWidgetGuide = false
    @State private var revealed = false

    var body: some View {
        // the gift's own end for the moment before the pop
        let until = PlusStore.shared.access.giftEndsAt ?? Plus.giftEndsAt
        ScrollView {
            VStack(spacing: 0) {
                PlusGiftIntro(
                    until: until,
                    message: Text(
                        """
                        I turned it on for everyone until \(Plus.day(until)). \
                        There’s no subscription behind it, so there’s nothing to cancel.
                        """
                    )
                )
                .padding(.horizontal, DS.Space.xl)
                features
                    .padding(.top, DS.Space.m)
                widgets
                    .padding(.top, Self.sectionGap)
                if PlusPaywallPresenter.isAvailable {
                    plans(until: until)
                        .padding(.top, 40)
                }
            }
            .padding(.top, Self.topMargin)
            .padding(.bottom, 2 * DS.Space.xl)
        }
        .toolbarTopFade()
        .background(Color(.systemGroupedBackground))
        .navigationTitle(Text(verbatim: "Busu+"))
        .navigationBarTitleDisplayMode(.inline)
        .addWidgetGuide(isPresented: $showsWidgetGuide)
        .onChange(of: PlusStore.shared.access) { _, access in
            if access.giftEndsAt == nil {
                dismiss()
            }
        }
    }

    /// Under the navigation bar, before the gift chip.
    private static let topMargin = DS.Space.xl
    private static let sectionGap: CGFloat = 20

    /// Busu+ as the paywall's slides list it, as plain rows: nothing here is tappable.
    private var features: some View {
        VStack(alignment: .leading, spacing: 0) {
            SettingsSectionHeader(title: "Everything in Busu+")
            Hairline()
            ForEach(PlusHeroSlide.allCases) { slide in
                SettingsRowLabel(icon: slide.symbol, title: slide.title, subtitle: slide.line)
                    .padding(.vertical, DS.Space.s)
                    .padding(.horizontal, DS.Space.sheet)
                    .accessibilityElement(children: .combine)
                Hairline()
                    .padding(.leading, slide == PlusHeroSlide.allCases.last ? DS.Space.sheet : Self.rowTextInset)
            }
            Text("The live map, timetables, arrivals and favorites **stay free, forever**.")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .padding(.top, 10)
                .padding(.horizontal, DS.Space.sheet)
        }
    }

    /// Where a row's title starts, and its hairline with it.
    private static let rowTextInset = DS.Space.sheet + SettingsRowLabel.iconWidth + DS.Space.m

    private var widgets: some View {
        VStack(alignment: .leading, spacing: 0) {
            SettingsSectionHeader(title: "Start with the widgets")
            Hairline()
            Text("I really recommend them. See how many minutes until your bus, without opening Busu.")
                .padding(.top, DS.Space.card)
                .padding(.bottom, 18)
                .padding(.horizontal, DS.Space.sheet)
            StationWidgetPreview(width: 330)
                .widgetShadow()
                .reveal(revealed)
                .frame(maxWidth: .infinity)
                .onAppear { revealed = true }
            AddWidgetGuideButton(tint: PlusPalette.accent) { showsWidgetGuide = true }
                .padding(.top, DS.Space.xl)
        }
    }

    private func plans(until: Date) -> some View {
        VStack(spacing: 6) {
            Text("Want to keep it after \(Plus.day(until)), or support Busu?")
                .font(.subheadline.weight(.medium))
                .foregroundStyle(.secondary)
            Button {
                PlusPaywallPresenter.present(.settings)
            } label: {
                HStack(spacing: DS.Space.xs) {
                    Text("See plans")
                    Image(systemName: "chevron.right")
                        .accessibilityHidden(true)
                }
                .font(.body.weight(.bold))
                .foregroundStyle(PlusPalette.accent)
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityHint("Opens Busu+")
        }
        .multilineTextAlignment(.center)
        .frame(maxWidth: .infinity)
        .padding(.horizontal, DS.Space.xl)
    }
}
