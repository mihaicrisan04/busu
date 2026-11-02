import SwiftUI

extension View {
    /// Shows `board` full screen while the phone is held sideways, in an app
    /// that's otherwise portrait-only. The system rotation lock still wins: with
    /// it on, the device never reports landscape.
    func sidewaysBoard(isEnabled: Bool, @ViewBuilder board: @escaping () -> some View) -> some View {
        modifier(SidewaysBoard(isEnabled: isEnabled, board: board))
    }
}

/// The board is presented before landscape unlocks and portrait comes back
/// before it leaves, so the screen underneath never lays out sideways.
private struct SidewaysBoard<Board: View>: ViewModifier {
    let isEnabled: Bool
    let board: () -> Board

    @State private var isPresented = false
    @State private var isWatching = false

    func body(content: Content) -> some View {
        content
            .fullScreenCover(isPresented: $isPresented) {
                board()
                    .onAppear { OrientationLock.set(.landscape) }
            }
            .onAppear(perform: watch)
            // a full-screen cover takes the presenter off screen too
            .onDisappear {
                if !isPresented {
                    stopWatching()
                }
            }
            .onReceive(NotificationCenter.default.publisher(for: UIDevice.orientationDidChangeNotification)) { _ in
                follow(UIDevice.current.orientation)
            }
    }

    private func watch() {
        guard isEnabled, !isWatching else {
            return
        }
        isWatching = true
        UIDevice.current.beginGeneratingDeviceOrientationNotifications()
    }

    private func stopWatching() {
        guard isWatching else {
            return
        }
        isWatching = false
        UIDevice.current.endGeneratingDeviceOrientationNotifications()
        OrientationLock.set(.portrait)
    }

    private func follow(_ orientation: UIDeviceOrientation) {
        guard isWatching else {
            return
        }
        if orientation.isLandscape {
            present(true)
        } else if orientation == .portrait {
            OrientationLock.set(.portrait)
            present(false)
        }
    }

    private func present(_ shown: Bool) {
        var transaction = Transaction()
        transaction.disablesAnimations = true
        withTransaction(transaction) { isPresented = shown }
    }
}
