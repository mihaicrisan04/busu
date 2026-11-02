import UIKit

/// The app is portrait-only (`project.yml`); this is the one way into
/// landscape. `AppDelegate` answers the system with `mask`, so a screen that
/// wants to turn sideways sets it and the scenes rotate to match.
@MainActor
enum OrientationLock {
    private(set) static var mask: UIInterfaceOrientationMask = .portrait

    static func set(_ mask: UIInterfaceOrientationMask) {
        guard mask != self.mask else {
            return
        }
        self.mask = mask
        for scene in UIApplication.shared.connectedScenes.compactMap({ $0 as? UIWindowScene }) {
            for window in scene.windows {
                window.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations()
            }
            scene.requestGeometryUpdate(.iOS(interfaceOrientations: mask))
        }
    }
}
