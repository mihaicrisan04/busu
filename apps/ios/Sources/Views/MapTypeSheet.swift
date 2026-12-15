import SwiftUI

/// Picks the base map from the map's map type button: one drawn map per type,
/// the current one outlined. A pick applies at once; the sheet stays until closed.
struct MapTypeSheet: View {
    @EnvironmentObject private var settings: AppSettings
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        MapTypePicker(selection: settings.mapType, onPick: pick) { dismiss() }
            .fittedSheetDetent()
            .presentationBackground(Color(.systemGroupedBackground))
            .sensoryFeedback(.selection, trigger: settings.mapType)
    }

    private func pick(_ type: MapType) {
        guard type != settings.mapType else { return }
        settings.mapType = type
        Telemetry.track(.settingChanged(name: "map_type", value: type.rawValue))
    }
}

/// The sheet's content: its title, close button and the drawn maps.
struct MapTypePicker: View {
    let selection: MapType
    let onPick: (MapType) -> Void
    let onClose: () -> Void

    var body: some View {
        VStack(spacing: DS.Space.l) {
            ZStack {
                Text("Map type")
                    .font(.title3.bold())
                    .accessibilityAddTraits(.isHeader)
                HStack {
                    Spacer()
                    HeaderCloseButton(action: onClose)
                }
            }
            HStack(spacing: DS.Space.m) {
                ForEach(MapType.allCases) { option($0) }
            }
        }
        .padding(.top, DS.Space.l)
        .padding(.horizontal, DS.Space.sheet)
        .padding(.bottom, DS.Space.xl)
        .fontDesign(.rounded)
        .animation(DS.Motion.snappy, value: selection)
    }

    private func option(_ type: MapType) -> some View {
        let selected = selection == type
        return Button { onPick(type) } label: {
            VStack(spacing: DS.Space.s) {
                Image(type.thumbnail)
                    .resizable().scaledToFit()
                    .accessibilityHidden(true)
                    .clipShape(.rect(cornerRadius: DS.Radii.card, style: .continuous))
                    .overlay {
                        RoundedRectangle(cornerRadius: DS.Radii.card, style: .continuous)
                            .strokeBorder(selected ? Color.brandAccent : Color(.separator), lineWidth: selected ? 3 : 0.5)
                    }
                Text(type.title)
                    .font(.subheadline.weight(selected ? .bold : .medium))
                    .foregroundStyle(selected ? Color.brandAccent : .primary)
            }
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

private extension MapType {
    /// The same drawn streets for every type, with traffic on the traffic one.
    var thumbnail: String {
        switch self {
        case .simple: "MapTypeSimple"
        case .traffic: "MapTypeTraffic"
        }
    }
}
