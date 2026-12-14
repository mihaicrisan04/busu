#if DEBUG
    @testable import Busu
    import Foundation
    import Testing

    @MainActor
    struct MapPerformanceTests {
        @Test func aNewTapEndsThePreviousWindowAndExportsItsOwnOptions() throws {
            let recorder = MapPerformance()
            recorder.begin("Ignored")
            recorder.recording = true
            recorder.options.camera = false
            recorder.begin("Bus 5")
            recorder.mark("Map update")
            recorder.count("Stops added", 3)
            recorder.options.camera = true
            recorder.begin("Close", closing: true)
            recorder.recording = false

            let data = try JSONEncoder().encode(recorder.sessions)
            let sessions = try JSONDecoder().decode([MapPerformance.Session].self, from: data)
            #expect(sessions.map(\.action) == ["Close", "Bus 5"])
            let first = try #require(sessions.last)
            #expect(!first.options.camera)
            #expect(first.counts["Stops added"] == 3)
            #expect(first.events.map(\.name) == ["Map update", "Interrupted"])
            #expect(sessions.first?.options.camera == true)
            #expect(sessions.first?.events.last?.name == "Stopped")
        }

        @Test func theLimitKeepsNewestAndClearDoesNotStopRecording() {
            let recorder = MapPerformance()
            recorder.recording = true
            for index in 0 ..< 22 {
                recorder.begin("Line \(index)")
            }
            #expect(recorder.sessions.count == 20)
            #expect(recorder.sessions.last?.action == "Line 1")
            #expect(recorder.sessions.first?.action == "Line 20")
            recorder.clear()
            #expect(recorder.sessions.isEmpty)
            #expect(recorder.recording)
            recorder.options.slow = true
            recorder.reset()
            #expect(recorder.isDefault)
        }

        @Test func gapsUseTheCurrentDisplayInterval() {
            var session = MapPerformance.Session(id: UUID(), started: .now, action: "Line 5", options: .init())
            session.sample(delta: 0.016, interval: 1 / 60)
            session.sample(delta: 0.016, interval: 1 / 120)
            session.sample(delta: 0.032, interval: 1 / 60)
            session.sample(delta: 0.100, interval: 0)
            #expect(session.callbackIntervals == 3)
            #expect(session.gaps == 2)
            #expect(session.longestIntervalMS == 32)
        }

        @Test func anInterruptedTimerCannotFinishTheNextSession() async throws {
            let recorder = MapPerformance()
            defer { recorder.reset() }
            recorder.recording = true
            recorder.begin("Close", closing: true)
            recorder.begin("Line 5")
            try await Task.sleep(for: .milliseconds(1200))
            #expect(recorder.sessions.map(\.action) == ["Close"])
            recorder.finish("Done")
            #expect(recorder.sessions.first?.events.last?.name == "Done")
        }
    }
#endif
