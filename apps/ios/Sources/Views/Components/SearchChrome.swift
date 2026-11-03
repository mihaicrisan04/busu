import SwiftUI

/// Search's shared frame for both modes: headerless results that dissolve at
/// both edges, and the query as free text floating over the bottom one.
enum SearchChrome {
    static let queryBarHeight: CGFloat = 48
    /// The query bar floats over the list's bottom edge, this far above whatever
    /// is below it: the dial, the keyboard or the tab bar.
    static let queryBarInset = DS.Space.s
    /// How far above the results' top edge rows stay visible while fading,
    /// under the mode switch and the status bar.
    static let topFade: CGFloat = 64
    /// Rows run under the query bar and dissolve over this distance, reaching
    /// nothing at the bar's middle.
    static let bottomFade: CGFloat = 72
    /// Where the fade lands: the bar's lower half plus its inset stay fully clear.
    static var fadeTail: CGFloat {
        queryBarHeight / 2 + queryBarInset
    }

    /// Bottom padding for the results, so the last row can scroll clear of the bar.
    static var resultsBottomInset: CGFloat {
        fadeTail + bottomFade + DS.Space.s
    }
}

extension View {
    /// Rows keep drawing above the top edge and dissolve there instead of
    /// hard-clipping; at the bottom they fade out under the query bar.
    func searchResultsFade() -> some View {
        scrollClipDisabled()
            .mask {
                VStack(spacing: 0) {
                    LinearGradient(colors: [.clear, .black], startPoint: .top, endPoint: .bottom)
                        .frame(height: SearchChrome.topFade)
                    Color.black
                    LinearGradient(colors: [.black, .clear], startPoint: .top, endPoint: .bottom)
                        .frame(height: SearchChrome.bottomFade)
                    Color.clear
                        .frame(height: SearchChrome.fadeTail)
                }
                .padding(.top, -SearchChrome.topFade)
            }
            // unclipped rows keep being laid out under the query bar and the tab
            // bar; the mask hides them but doesn't stop taps — this does
            .contentShape(.rect)
    }
}

/// The query as large centred text on the page, no box, with a clear button
/// once there's something to clear.
struct SearchQueryBar<Field: View>: View {
    @Binding var query: String
    @ViewBuilder let field: Field

    var body: some View {
        field
            .font(.system(size: 24, weight: .semibold, design: .rounded))
            .multilineTextAlignment(.center)
            .padding(.horizontal, 44)
            .frame(maxWidth: .infinity)
            .frame(height: SearchChrome.queryBarHeight)
            .overlay(alignment: .trailing) {
                if !query.isEmpty {
                    Button { query = "" } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.title3)
                            .foregroundStyle(.secondary)
                    }
                    .accessibilityLabel("Clear")
                }
            }
            .padding(.horizontal)
            .padding(.bottom, SearchChrome.queryBarInset)
    }
}
