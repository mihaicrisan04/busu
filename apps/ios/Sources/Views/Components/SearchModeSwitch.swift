import SwiftUI

/// How far Search's pager has moved: 0 on Lines, 1 on Stations, in between
/// mid-swipe. Only the switch reads it.
@Observable
final class PagerProgress {
    var value: CGFloat

    init(_ value: CGFloat) {
        self.value = value
    }
}

/// Search's Lines | Stations switch, drawn like the system segmented control
/// so its thumb can follow the pager under the finger.
struct SearchModeSwitch: View {
    let progress: PagerProgress
    let onSelect: (SearchView.Mode) -> Void

    private static let height: CGFloat = 32
    private static let thumbInset: CGFloat = 2
    /// The system control's thumb: white in light, a lighter grey in dark.
    private static let thumb = Color(UIColor { trait in
        trait.userInterfaceStyle == .dark ? .tertiaryLabel : .white
    })

    var body: some View {
        let position = min(max(progress.value, 0), 1)
        let selected: SearchView.Mode = position < 0.5 ? .lines : .stations
        HStack(spacing: 0) {
            segment("Lines", mode: .lines, selected: selected)
            segment("Stations", mode: .stations, selected: selected)
        }
        .frame(height: Self.height)
        .background(alignment: .leading) {
            GeometryReader { proxy in
                let width = proxy.size.width / 2
                Capsule()
                    .fill(Self.thumb)
                    .padding(Self.thumbInset)
                    .frame(width: width)
                    .offset(x: width * position)
            }
        }
        .background(Color(.tertiarySystemFill), in: .capsule)
        // the system control's face, not the app's rounded one
        .fontDesign(.default)
    }

    private func segment(_ title: LocalizedStringKey, mode: SearchView.Mode, selected: SearchView.Mode) -> some View {
        Button { onSelect(mode) } label: {
            Text(title)
                .font(.system(size: 13, weight: mode == selected ? .semibold : .medium))
                .foregroundStyle(.primary)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .contentShape(.capsule)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(mode == selected ? .isSelected : [])
    }
}
