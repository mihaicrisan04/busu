import Foundation
import Testing
@testable import Busu

struct AppStatusTests {
    private let now = ISO8601DateFormatter().date(from: "2026-10-28T18:00:00Z")!

    private func screen(_ json: String, version: String = "1.2.0", language: String = "en") -> AppGateScreen? {
        AppStatus.screen(for: Data(json.utf8), appVersion: version, language: language, now: now)
    }

    private func status(minVersion: String = "1.0.0", active: Bool = false, until: String = "null", ro: String = "null", en: String = "null") -> String {
        """
        {
          "minVersion": { "ios": "\(minVersion)", "android": "9.9.9" },
          "maintenance": { "active": \(active), "until": \(until), "message": { "ro": \(ro), "en": \(en) } }
        }
        """
    }

    // MARK: - Version compare

    @Test func versionsCompareNumerically() throws {
        let v = { (string: String) in try #require(SemanticVersion(string)) }
        #expect(try v("1.0.0") < v("1.0.1"))
        #expect(try v("1.9.0") < v("1.10.0"))
        #expect(try v("1.2.3") < v("2.0.0"))
        #expect(try !(v("1.2.0") < v("1.2.0")))
        #expect(try v("1.2") == v("1.2.0"))
        #expect(try v("2") == v("2.0.0"))
    }

    @Test func malformedVersionsAreRejected() {
        for bad in ["", "1.", "1..0", "1.0.0.0", "v1.0.0", "1.0.0-beta", "-1.0.0", "+1.0.0", "1.a.0", " 1.0.0"] {
            #expect(SemanticVersion(bad) == nil, "\(bad)")
        }
    }

    // MARK: - Gate decision

    @Test func shippedFileGatesNothing() throws {
        let url = URL(fileURLWithPath: #filePath)
            .deletingLastPathComponent()
            .appending(path: "../../landing/public/status.json")
        #expect(try AppStatus.screen(for: Data(contentsOf: url), appVersion: "1.0.0", language: "en") == nil)
    }

    @Test func olderVersionMustUpdate() {
        #expect(screen(status(minVersion: "1.3.0")) == .updateRequired)
        #expect(screen(status(minVersion: "1.2.0")) == nil)
        #expect(screen(status(minVersion: "1.1.9")) == nil)
    }

    @Test func updateBeatsMaintenance() {
        #expect(screen(status(minVersion: "2.0.0", active: true)) == .updateRequired)
    }

    @Test func activeMaintenanceGates() {
        let until = ISO8601DateFormatter().date(from: "2026-10-28T20:30:00Z")
        #expect(
            screen(status(active: true, until: "\"2026-10-28T22:30:00+02:00\"", en: "\"Moving servers\""))
                == .maintenance(message: "Moving servers", until: until)
        )
        #expect(screen(status(active: false, en: "\"Moving servers\"")) == nil)
    }

    @Test func pastOrMalformedEtaIsDropped() {
        #expect(screen(status(active: true, until: "\"2026-10-28T17:00:00Z\"")) == .maintenance(message: nil, until: nil))
        #expect(screen(status(active: true, until: "\"22:30\"")) == .maintenance(message: nil, until: nil))
    }

    @Test func failsOpenOnBadJSON() {
        #expect(screen("") == nil)
        #expect(screen("<html>404</html>") == nil)
        #expect(screen("{ \"maintenance\": { \"active\": \"yes\" } }") == nil)
        #expect(screen("{ \"minVersion\": { \"ios\": 2 } }") == nil)
    }

    @Test func unreadableMinVersionGatesNothing() {
        #expect(screen(status(minVersion: "latest")) == nil)
        #expect(screen(status(minVersion: "9.0.0"), version: "") == nil)
        #expect(screen("{}") == nil)
    }

    // MARK: - Message language

    @Test func messageFollowsTheAppLanguage() {
        let message = AppStatus.Message(ro: "Revin imediat", en: "Back soon")
        #expect(message.text(for: "ro") == "Revin imediat")
        #expect(message.text(for: "en") == "Back soon")
        #expect(message.text(for: "de") == "Back soon")
    }

    @Test func missingOrBlankMessageFallsBackToGeneric() {
        #expect(AppStatus.Message(ro: nil, en: "Back soon").text(for: "ro") == nil)
        #expect(AppStatus.Message(ro: "  ", en: "Back soon").text(for: "ro") == nil)
        #expect(screen(status(active: true, en: "\"Back soon\""), language: "ro") == .maintenance(message: nil, until: nil))
    }
}
