import Foundation

enum Config {
    #if DEBUG
        static let convexUrl = "https://api.dev.busu-cluj.app"
    #else
        static let convexUrl = "https://api.busu-cluj.app"
    #endif
}
