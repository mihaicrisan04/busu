import SwiftUI

/// As the host of the unit tests the app starts nothing of its own (no sync,
/// SDKs or screens), so a test only measures what it mounts.
@main
enum AppLauncher {
    static func main() {
        #if DEBUG
            if NSClassFromString("XCTestCase") != nil {
                return TestHostApp.main()
            }
        #endif
        BusuApp.main()
    }
}

#if DEBUG
    private struct TestHostApp: App {
        var body: some Scene {
            WindowGroup { Color.clear }
        }
    }
#endif
