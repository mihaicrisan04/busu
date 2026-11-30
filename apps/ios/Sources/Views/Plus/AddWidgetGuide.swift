import SwiftUI
import WidgetKit

/// How to add a Busu widget, as a floating sheet: title, close, the Home Screen
/// steps and the Lock Screen row. Decorative previews are hidden from VoiceOver.
struct AddWidgetGuide: View {
    /// Defaults to the presenting sheet's dismiss.
    var onClose: (() -> Void)?

    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 0) {
            header
            AddWidgetSteps()
        }
        // under the system grabber
        .padding(.top, DS.Space.m)
        .padding(.bottom, Self.bottomMargin)
    }

    /// Keeps the last row clear of the sheet's round bottom corners (Paper 1AC5-0).
    private static let bottomMargin: CGFloat = 44

    private var header: some View {
        ZStack {
            Text("Add a widget")
                .font(.headline)
                .accessibilityAddTraits(.isHeader)
                .padding(.horizontal, HeaderGlassButton.glassSize + AddWidgetSteps.sheetMargin)
            HStack {
                Spacer()
                HeaderCloseButton(action: onClose ?? { dismiss() })
            }
            .padding(.trailing, AddWidgetSteps.sheetMargin)
        }
        .frame(minHeight: 58)
    }
}

/// The guide's two sections without the sheet chrome. Settings → Widgets lays
/// out the same rows as native list sections instead.
struct AddWidgetSteps: View {
    /// The sections' side inset in the guide's sheet.
    static let sheetMargin = DS.Space.sheet
    private let margin = Self.sheetMargin

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            SettingsSectionHeader(title: "Home Screen", minHeight: 46, margin: margin)
            Hairline()
            ForEach(AddWidgetStepRow.homeScreen.indices, id: \.self) { index in
                AddWidgetStepRow(index: index)
                    .padding(.vertical, DS.Space.card)
                    .padding(.horizontal, margin)
                Hairline()
                    .padding(.leading, margin + AddWidgetStepRow.numberColumn + DS.Space.m)
            }
            SettingsSectionHeader(title: "Lock Screen", margin: margin)
            Hairline()
            AddWidgetLockScreenRow()
                .padding(.vertical, DS.Space.card)
                .padding(.horizontal, margin)
        }
    }
}

/// One Home Screen step: its number in a disc, then what to do.
struct AddWidgetStepRow: View {
    static let homeScreen: [LocalizedStringKey] = [
        "Touch and hold an empty spot on the Home Screen.",
        "Tap Edit, then Add Widget, and search for Busu.",
        "To change the line, touch and hold the widget, then Edit Widget."
    ]
    static let numberColumn: CGFloat = 28

    let index: Int

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: DS.Space.m) {
            StepNumber(number: index + 1)
                .frame(width: Self.numberColumn)
            Text(Self.homeScreen[index])
                .frame(maxWidth: .infinity, alignment: .leading)
                .fixedSize(horizontal: false, vertical: true)
        }
        .accessibilityElement(children: .combine)
    }
}

/// The Lock Screen step: the widget as it sits under the clock, then how.
struct AddWidgetLockScreenRow: View {
    var body: some View {
        HStack(spacing: DS.Space.m) {
            BoardView(entry: WidgetSamples.line25(.accessoryRectangular), family: .accessoryRectangular)
                .frame(width: 150, height: 64)
                .background(Color(.tertiarySystemGroupedBackground), in: .rect(cornerRadius: DS.Radii.card))
                .environment(\.colorScheme, .dark)
                .accessibilityHidden(true)
            Text("Customize the Lock Screen, tap the widget area, then add Busu.")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .frame(maxWidth: .infinity, alignment: .leading)
                .fixedSize(horizontal: false, vertical: true)
        }
    }
}

/// A step's number in a disc of the text colour, inked in the page's, so it
/// inverts in dark mode.
private struct StepNumber: View {
    let number: Int
    @ScaledMetric(relativeTo: .body) private var disc: CGFloat = 22

    var body: some View {
        Text(verbatim: "\(number)")
            .font(.footnote.weight(.bold))
            .foregroundStyle(Color(.systemGroupedBackground))
            .frame(width: disc, height: disc)
            .background(.primary, in: .circle)
    }
}

/// "How to add a widget": the bold link under the gift that opens the guide,
/// in the page's colour.
struct AddWidgetGuideButton: View {
    var tint = Color.brandAccent
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text("How to add a widget")
                .font(.headline.weight(.bold))
                .foregroundStyle(tint)
                .frame(maxWidth: .infinity)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}

extension View {
    /// Presents `AddWidgetGuide` as a floating sheet sized to its content.
    func addWidgetGuide(isPresented: Binding<Bool>) -> some View {
        sheet(isPresented: isPresented) {
            AddWidgetGuide()
                .fittedSheetDetent()
                .presentationDragIndicator(.visible)
                .presentationBackground(Color(.systemGroupedBackground))
        }
    }
}
