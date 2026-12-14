#if DEBUG

    import CoreTransferable
    import SwiftUI
    import UniformTypeIdentifiers

    /// Settings → Developer → Map performance: records what opening a line or a
    /// station costs, switches parts of that work off to isolate a stutter, and
    /// exports the sessions as JSON.
    struct MapPerformanceView: View {
        @State private var performance = MapPerformance.shared

        private var recent: [MapPerformance.Session] {
            performance.sessions
        }

        var body: some View {
            List {
                recordingSection
                optionsSection
                sessionsSection
            }
            .navigationTitle(Text(verbatim: "Map performance"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    ShareLink(
                        item: MapPerformanceExport(sessions: recent),
                        preview: SharePreview(Text(verbatim: "Map performance.json"))
                    )
                    .disabled(recent.isEmpty)
                }
            }
        }

        private var recordingSection: some View {
            Section {
                Toggle(isOn: $performance.recording) {
                    Text(verbatim: "Record interactions")
                }
                .tint(Color.brandAccent)
            } footer: {
                Text(verbatim: """
                Records 4 s on open and 1 s on close. A new tap ends the last session.
                Later events are excluded. Quit to clear.
                """)
            }
        }

        private var optionsSection: some View {
            Section {
                ForEach(MapPerformanceOption.all) { option in
                    Toggle(isOn: Binding(
                        get: { performance.options[keyPath: option.keyPath] },
                        set: { performance.options[keyPath: option.keyPath] = $0 }
                    )) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(verbatim: option.title)
                            Text(verbatim: option.subtitle)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .tint(Color.brandAccent)
                }
                Button {
                    performance.reset()
                } label: {
                    Text(verbatim: "Reset and clear recordings")
                }
                .disabled(performance.isDefault)
            } header: {
                Text(verbatim: "Isolate")
            } footer: {
                Text(verbatim: "Set these before opening a line. Live updates stay paused until you turn them back on.")
            }
        }

        private var sessionsSection: some View {
            Section {
                if recent.isEmpty {
                    let prompt = performance.recording ? "Open a line or station." : "Turn on recording first."
                    Text(verbatim: prompt)
                        .foregroundStyle(.secondary)
                }
                ForEach(recent) { session in
                    NavigationLink {
                        MapPerformanceSessionView(session: session)
                    } label: {
                        MapPerformanceSessionRow(session: session)
                    }
                }
                if !recent.isEmpty {
                    Button(role: .destructive) {
                        performance.clear()
                    } label: {
                        Text(verbatim: "Clear")
                    }
                }
            } header: {
                Text(verbatim: "Last 20")
            } footer: {
                Text(verbatim: MapPerformanceOption.gapsNote)
            }
        }
    }

    private struct MapPerformanceSessionRow: View {
        let session: MapPerformance.Session

        var body: some View {
            VStack(alignment: .leading, spacing: 2) {
                HStack {
                    Text(verbatim: session.action).lineLimit(1)
                    Spacer()
                    Text(verbatim: ms(session.durationMS))
                        .monospacedDigit()
                        .foregroundStyle(.secondary)
                }
                let time = session.started.formatted(date: .omitted, time: .standard)
                Text(verbatim: "\(time) · first callback \(session.firstCallbackMS.map(ms) ?? "–")")
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(.secondary)
                Text(verbatim: "Gaps: \(session.gaps) · longest interval \(ms(session.longestIntervalMS))")
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(session.gaps > 0 ? Color.orange : .secondary)
            }
        }
    }

    private struct MapPerformanceSessionView: View {
        let session: MapPerformance.Session

        var body: some View {
            List {
                Section {
                    value("Started", session.started.formatted(date: .omitted, time: .standard))
                    value("Duration", ms(session.durationMS))
                    if let first = session.firstCallbackMS {
                        value("Tap to first callback", ms(first))
                    }
                    value("Callback intervals", "\(session.callbackIntervals)")
                    if let interval = session.expectedIntervalMS {
                        value("Initial interval", ms(interval))
                    }
                    value("Callback gaps", "\(session.gaps)")
                    value("Longest interval", ms(session.longestIntervalMS))
                    value("Changed", MapPerformanceOption.changed(in: session.options))
                } header: {
                    Text(verbatim: "Metrics")
                } footer: {
                    Text(verbatim: MapPerformanceOption.gapsNote)
                }
                Section {
                    ForEach(Array(session.events.enumerated()), id: \.offset) { _, event in
                        value(event.name, ms(event.elapsedMS))
                    }
                } header: {
                    Text(verbatim: "Timeline")
                }
                Section {
                    ForEach(session.counts.sorted { $0.value > $1.value }, id: \.key) { entry in
                        value(entry.key, "\(entry.value)")
                    }
                } header: {
                    Text(verbatim: "Redraws and map changes")
                }
            }
            .navigationTitle(Text(verbatim: session.action))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    ShareLink(
                        item: MapPerformanceExport(sessions: [session]),
                        preview: SharePreview(Text(verbatim: "\(session.action).json"))
                    )
                }
            }
        }

        private func value(_ label: String, _ value: String) -> some View {
            LabeledContent {
                Text(verbatim: value).monospacedDigit().textSelection(.enabled)
            } label: {
                Text(verbatim: label)
            }
        }
    }

    private func ms(_ value: Double) -> String {
        "\(value.formatted(.number.precision(.fractionLength(0)))) ms"
    }

    private struct MapPerformanceOption: Identifiable {
        let keyPath: WritableKeyPath<MapPerformance.Options, Bool>
        let title: String
        let subtitle: String

        var id: String {
            title
        }

        static let all: [MapPerformanceOption] = [
            .init(keyPath: \.camera, title: "Camera", subtitle: "Fly the map to the line or station."),
            .init(keyPath: \.draw, title: "Route draw", subtitle: "Animate the line as it opens."),
            .init(keyPath: \.chevrons, title: "Chevrons", subtitle: "Direction arrows along the route."),
            .init(keyPath: \.stops, title: "Stops", subtitle: "Show stops along the line."),
            .init(keyPath: \.vehicles, title: "Marker transitions", subtitle: "Animate vehicle markers."),
            .init(keyPath: \.sheet, title: "Sheet content", subtitle: "Show the full sheet."),
            .init(keyPath: \.live, title: "Live updates", subtitle: "Update map vehicles and the selected bus’s ETAs. Station arrivals stay live."),
            .init(keyPath: \.slow, title: "Slow route draw", subtitle: "Draw at half speed.")
        ]

        static func changed(in options: MapPerformance.Options) -> String {
            let defaults = MapPerformance.Options()
            let names = all.filter { options[keyPath: $0.keyPath] != defaults[keyPath: $0.keyPath] }.map(\.title)
            return names.isEmpty ? "nothing" : names.joined(separator: ", ")
        }

        static let gapsNote = """
        A gap exceeds 1.5× the expected callback interval. The first wait is separate.
        Use Instruments to confirm dropped frames.
        """
    }

    /// The sessions as a JSON file for the share sheet.
    struct MapPerformanceExport: Transferable {
        let sessions: [MapPerformance.Session]

        static var transferRepresentation: some TransferRepresentation {
            DataRepresentation(exportedContentType: .json) { export in
                let encoder = JSONEncoder()
                encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
                encoder.dateEncodingStrategy = .iso8601
                return try encoder.encode(export.sessions)
            }
            .suggestedFileName("map-performance.json")
        }
    }

#endif
