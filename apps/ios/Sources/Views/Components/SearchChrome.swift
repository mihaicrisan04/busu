import SwiftUI

/// Search's shared frame for both modes: headerless results that dissolve at
/// both edges, and the query floating over the bottom one.
enum SearchChrome {
    static let queryFont = Font.system(size: 24, weight: .semibold, design: .rounded)
    /// The line query, free text on the page.
    static let queryBarHeight: CGFloat = 48
    /// The station query, a text field in a box.
    static let queryBoxHeight: CGFloat = 60
    /// The query bar floats over the list's bottom edge, this far above whatever
    /// is below it: the dial, the keyboard or the tab bar.
    static let queryBarInset = DS.Space.s
    /// Rows fade in over this distance below the results' top edge, which is
    /// where the first one rests.
    static let resultsTopInset: CGFloat = 40
    /// How much of a row still shows as it slides under the mode switch.
    static let topFadeFloor = 0.25

    /// Eased, so the fade has no visible line where it starts: rows dim gently
    /// at first and are still faintly there as they pass under the switch.
    static var topFadeStops: [Gradient.Stop] {
        (0 ... 6).map { step in
            let t = Double(step) / 6
            let eased = t * t * (3 - 2 * t)
            return .init(color: .black.opacity(topFadeFloor + (1 - topFadeFloor) * eased), location: t)
        }
    }

    /// Rows run under the query bar and dissolve over this distance, reaching
    /// nothing at the bar's middle.
    static let bottomFade: CGFloat = 72

    /// Where the fade lands: the bar's lower half plus its inset stay fully clear.
    static func fadeTail(barHeight: CGFloat) -> CGFloat {
        barHeight / 2 + queryBarInset
    }

    /// Bottom padding for the results, so the last row can scroll clear of the bar.
    static func resultsBottomInset(barHeight: CGFloat) -> CGFloat {
        fadeTail(barHeight: barHeight) + bottomFade + DS.Space.s
    }
}

extension View {
    /// Rows dim as they reach the opaque mode switch and slide under it; at
    /// the bottom they fade out under the query bar.
    func searchResultsFade(barHeight: CGFloat) -> some View {
        scrollClipDisabled()
            .mask {
                VStack(spacing: 0) {
                    LinearGradient(stops: SearchChrome.topFadeStops, startPoint: .top, endPoint: .bottom)
                        .frame(height: SearchChrome.resultsTopInset)
                    Color.black
                    LinearGradient(colors: [.black, .clear], startPoint: .top, endPoint: .bottom)
                        .frame(height: SearchChrome.bottomFade)
                    Color.clear
                        .frame(height: SearchChrome.fadeTail(barHeight: barHeight))
                }
            }
            // unclipped rows keep being laid out under the query bar and the tab
            // bar; the mask hides them but doesn't stop taps — this does
            .contentShape(.rect)
    }
}

struct ClearQueryButton: View {
    @Binding var query: String

    var body: some View {
        Button { query = "" } label: {
            Image(systemName: "xmark.circle.fill")
                .font(.title3)
                .foregroundStyle(.secondary)
        }
        .accessibilityLabel("Clear")
    }
}
