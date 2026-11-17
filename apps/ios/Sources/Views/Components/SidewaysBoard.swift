import SwiftUI

extension View {
    /// Shows `board` full screen while the phone is held sideways, in an app
    /// that's otherwise portrait-only. The system rotation lock still wins: with
    /// it on, the device never reports landscape.
    func sidewaysBoard(@ViewBuilder board: @escaping () -> some View) -> some View {
        modifier(SidewaysBoard(board: board))
    }
}

/// The board is presented before landscape unlocks and portrait comes back
/// before it leaves, so the screen underneath never lays out sideways. Its
/// cover is mounted only while sideways: a cover inside a sheet freezes the
/// sheet's detents at those it was presented with.
private struct SidewaysBoard<Board: View>: ViewModifier {
    let board: () -> Board

    @State private var isPresented = false
    @State private var hostsCover = false
    @State private var isWatching = false

    func body(content: Content) -> some View {
        content
            .background {
                if hostsCover {
                    Color.clear
                        .fullScreenCover(isPresented: $isPresented, onDismiss: unmountCover, content: {
                            board()
                                .onAppear { OrientationLock.set(.landscape) }
                        })
                }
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
        guard !isWatching else {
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

    /// A turn back sideways while the board was leaving keeps it up.
    private func unmountCover() {
        if !isPresented {
            hostsCover = false
        }
    }

    private func present(_ shown: Bool) {
        var transaction = Transaction()
        transaction.disablesAnimations = true
        withTransaction(transaction) {
            if shown {
                hostsCover = true
            }
            isPresented = shown
        }
    }
}
