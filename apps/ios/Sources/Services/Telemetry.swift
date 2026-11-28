import ConvexMobile
import Foundation
import os
import PostHog
import Sentry

/// Anonymous product analytics (PostHog, EU cloud) and crash + error reporting
/// (Sentry), behind the single Settings → "Share anonymous usage data" switch.
/// No identify calls, person profiles, screenshots or session replay: events
/// carry a random install id and nothing that links them to a person.
enum Telemetry {
    static let enabledKey = "pref.shareUsageData"

    /// Unset until the user answers the toggle on onboarding's usage data
    /// page, so nothing is sent before they've chosen.
    static var isEnabled: Bool {
        UserDefaults.standard.object(forKey: enabledKey) as? Bool ?? false
    }

    static func start() {
        let config = PostHogConfig(apiKey: AppConfig.postHogKey, host: "https://eu.i.posthog.com")
        config.personProfiles = .never
        config.captureApplicationLifecycleEvents = true
        config.captureScreenViews = false
        config.sessionReplay = false
        config.disableGeoIp = true
        config.optOut = !isEnabled
        PostHogSDK.shared.setup(config)
        PostHogSDK.shared.register(["environment": AppConfig.environment.rawValue])

        if isEnabled {
            startSentry()
        }
    }

    static func apply(enabled: Bool) {
        if enabled {
            PostHogSDK.shared.optIn()
            startSentry()
        } else {
            PostHogSDK.shared.optOut()
            SentrySDK.close()
        }
        let distinctID = enabled ? PostHogSDK.shared.getDistinctId() : nil
        Task { @MainActor in PlusStore.shared.linkAnalytics(distinctID) }
    }

    /// The PostHog install id, only while the user shares usage data.
    static var analyticsID: String? {
        isEnabled ? PostHogSDK.shared.getDistinctId() : nil
    }

    /// The `plus_access` super property every event carries.
    static func register(plusAccess access: PlusAccess) {
        PostHogSDK.shared.register(["plus_access": access.analyticsValue])
    }

    private static func startSentry() {
        SentrySDK.start { options in
            options.dsn = AppConfig.sentryDSN
            options.environment = AppConfig.environment.rawValue
            options.sendDefaultPii = false
            options.attachScreenshot = false
            options.attachViewHierarchy = false
            options.tracesSampleRate = AppConfig.environment == .production ? 0.2 : 1.0
            // the frame-delay hang detector misfired on force-quits and memory
            // pressure (BUSU-IOS-2/-3); MetricKit hang diagnostics replace it
            options.enableAppHangTracking = false
            // dev builds all share build number 1, so Sentry reads each reinstall
            // over a running app as a watchdog kill (BUSU-IOS-1)
            options.enableWatchdogTerminationTracking = AppConfig.environment == .production
            options.enableMetricKit = true
            options.initialScope = { scope in
                if let sha = AppConfig.gitSHA {
                    scope.setTag(value: sha, key: "git_sha")
                }
                return scope
            }
        }
    }

    // MARK: - Product analytics

    static func track(_ event: AnalyticsEvent) {
        PostHogSDK.shared.capture(event.name, properties: event.properties)
    }

    // MARK: - Errors

    enum Category: String {
        case transport, decode, server, storage, `internal`
    }

    static func category(of error: Error) -> Category {
        switch error {
        case is DecodingError, is EncodingError: .decode
        case is ConvexService.ReadTimedOut: .transport
        case ClientError.InternalError where ConvexService.isDroppedChannel(error): .transport
        // ConvexMobile also reports a subscription update it couldn't decode this way
        case ClientError.InternalError: .internal
        case is ClientError: .server
        case is URLError: .transport
        default: .storage
        }
    }

    private static let reportedSlots = OSAllocatedUnfairLock(initialState: Set<String>())

    /// A failure the user would notice (missing buses, stops, timetable), after
    /// any retries ran out. Each context reports once per launch and category,
    /// so a load that keeps failing offline can't burn the error quota, and a
    /// transport outage can't hide a later decode or storage bug.
    static func report(_ error: Error, _ context: String) {
        guard !(error is CancellationError), !Task.isCancelled, SentrySDK.isEnabled else { return }
        let category = category(of: error)
        let isFirst = reportedSlots.withLock { $0.insert("\(context)/\(category)").inserted }
        guard isFirst else { return }
        SentrySDK.capture(error: error) { scope in
            scope.setTag(value: context, key: "context")
            scope.setTag(value: category.rawValue, key: "category")
        }
    }

    // MARK: - Performance

    /// A timed operation shown in Sentry's performance view.
    struct Timing {
        fileprivate let span: Span

        func finish() {
            span.finish()
        }
    }

    static func startTiming(_ name: String, operation: String) -> Timing {
        Timing(span: SentrySDK.startTransaction(name: name, operation: operation))
    }
}
