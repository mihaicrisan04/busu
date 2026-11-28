import SwiftUI
import WidgetKit

/// Item 2: a Lock Screen at 9:41 on the dark wallpaper, its glassy clock cut
/// off at the top by the frame like the board's, with a followed bus's Live
/// Activity over the line 25 widgets. The followed bus goes from 2 minutes to
/// 1 on the beat.
struct LockScreenSlice: View {
    let beat: Bool

    var body: some View {
        ZStack(alignment: .topLeading) {
            PhoneWallpaper()
                .frame(width: WhatsNewGraphic.canvas.width, height: WhatsNewGraphic.canvas.height)
            clock
            followBanner
                .frame(width: 352, height: 78)
                .activityBanner()
                .overlay {
                    RoundedRectangle(cornerRadius: 24, style: .continuous)
                        .strokeBorder(.white.opacity(0.08), lineWidth: 0.5)
                }
                .offset(x: 12, y: 134)
            BoardView(entry: WidgetSamples.line25(.accessoryRectangular), family: .accessoryRectangular)
                .frame(width: 172, height: 76)
                .offset(x: 28, y: 224)
            BoardView(entry: WidgetSamples.line25(.accessoryCircular), family: .accessoryCircular)
                .frame(width: 62, height: 62)
                .background(WhatsNewSamples.lockCircle, in: .circle)
                .offset(x: 290, y: 231)
        }
        .foregroundStyle(WhatsNewSamples.lockInk, WhatsNewSamples.lockInkSecondary)
        .frame(width: WhatsNewGraphic.canvas.width, height: WhatsNewGraphic.canvas.height, alignment: .topLeading)
        .clipped()
        .environment(\.colorScheme, .dark)
    }

    /// The system's tall clock, its digits frosted toward the wallpaper's
    /// lilac. No leading zero, like the real Lock Screen.
    private var clock: some View {
        Text(verbatim: WhatsNewSamples.clock)
            .font(.system(size: 172, weight: .semibold).width(.compressed))
            .monospacedDigit()
            .fixedSize()
            .foregroundStyle(
                LinearGradient(
                    colors: [WhatsNewSamples.lockInk.opacity(0.88), WhatsNewSamples.lockGlass.opacity(0.62)],
                    startPoint: .topLeading, endPoint: .bottomTrailing
                )
            )
            .frame(width: WhatsNewGraphic.canvas.width)
            .offset(y: -42)
    }

    private var followBanner: some View {
        FollowLockScreen(
            attributes: WhatsNewSamples.follow, state: WhatsNewSamples.followState, isStale: false,
            when: WhatsNewSamples.followWhen(beat: beat)
        )
        .foregroundStyle(.white)
    }
}
