import ConvexMobile
import Foundation
import os
import PostHog
import Sentry
import UIKit

/// Anonymous product analytics (PostHog, EU cloud) and crash + error reporting
/// (Sentry), behind the single Settings → "Share anonymous data" switch.
/// No identify calls, person profiles, screenshots or session replay: events
/// carry a random install id and nothing that links them to a person.
enum Telemetry {
    static let enabledKey = "pref.shareUsageData"

    /// Unset until the user answers the toggle on onboarding's usage data
    /// page, so nothing is sent before they've chosen.
    static var isEnabled: Bool {
        UserDefaults.standard.object(forKey: enabledKey) as? Bool ?? false
    }

    static func postHogConfig() -> PostHogConfig {
        let config = PostHogConfig(apiKey: AppConfig.postHogKey, host: "https://eu.i.posthog.com")
        config.personProfiles = .never
        config.captureApplicationLifecycleEvents = true
        config.captureScreenViews = false
        config.sessionReplay = false
        // unused, and on by default: they refetch without a pause while PostHog is blocked (posthog-ios#1177)
        config.surveys = false
        config.disableGeoIp = true
        config.optOut = !isEnabled
        return config
    }

    static func start() {
        PostHogSDK.shared.setup(postHogConfig())
        PostHogSDK.shared.register(["environment": AppConfig.environment.rawValue])
        watchForeground()
        _ = NetworkPath.shared // a reading before any read can time out

        if isEnabled {
            startSentry()
        }
    }

    /// Opting in or out waits for the events tracked before it. PostHog stays on
    /// `trackQueue`: `optIn()` can wait on SwiftUI's update lock (BUSU-187).
    static func apply(enabled: Bool) {
        if enabled {
            startSentry()
        } else {
            SentrySDK.close()
        }
        trackQueue.async {
            let distinctID: String?
            if enabled {
                PostHogSDK.shared.optIn()
                distinctID = PostHogSDK.shared.getDistinctId()
            } else {
                PostHogSDK.shared.optOut()
                distinctID = nil
            }
            Task { @MainActor in PlusStore.shared.linkAnalytics(distinctID) }
        }
    }

    /// The PostHog install id, only while the user shares usage data.
    static var analyticsID: String? {
        isEnabled ? PostHogSDK.shared.getDistinctId() : nil
    }

    /// The `plus_access` super property every event carries.
    static func register(plusAccess access: PlusAccess) {
        PostHogSDK.shared.register(["plus_access": access.analyticsValue])
    }

    /// The widget census super properties, read again on every return to the foreground.
    static func registerWidgetCensus() async {
        guard let census = await WidgetCensus.current() else { return }
        PostHogSDK.shared.register(census.properties)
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

    /// PostHog writes each event to disk before sending it, so events leave the main thread.
    private static let trackQueue = DispatchQueue(label: "busu.telemetry.track", qos: .utility)

    static func track(_ event: AnalyticsEvent) {
        let name = event.name
        let properties = event.properties
        trackQueue.async {
            PostHogSDK.shared.capture(name, properties: properties)
        }
    }

    // MARK: - Errors

    enum Category: String {
        case transport, decode, server, storage, `internal`
    }

    static func category(of error: Error) -> Category {
        switch error {
        case is DecodingError, is EncodingError: .decode
        case is ConvexService.ReadTimedOut: .transport
        case _ where ConvexService.isDroppedChannel(error): .transport
        // ConvexMobile also reports a subscription update it couldn't decode this way
        case ClientError.InternalError: .internal
        case is ClientError: .server
        case is URLError: .transport
        default: .storage
        }
    }

    /// Sends each failure once per launch, context and category, so a load that
    /// keeps failing offline can't burn the error quota and a transport outage
    /// can't hide a later decode or storage bug. A transport failure while the app
    /// can't reach the network (no network, or not in front of the user) says
    /// nothing about the backend and isn't sent. A slot is only taken when the
    /// error is actually sent.
    final class ErrorReporter: Sendable {
        private let isEnabled: @Sendable () -> Bool
        private let canReachNetwork: @Sendable () -> Bool
        private let capture: @Sendable (Error, String, Category) -> Void
        private let sent = OSAllocatedUnfairLock(initialState: Set<String>())

        init(
            isEnabled: @escaping @Sendable () -> Bool,
            canReachNetwork: @escaping @Sendable () -> Bool,
            capture: @escaping @Sendable (Error, String, Category) -> Void
        ) {
            self.isEnabled = isEnabled
            self.canReachNetwork = canReachNetwork
            self.capture = capture
        }

        func report(_ error: Error, _ context: String) {
            guard !(error is CancellationError), !Task.isCancelled, isEnabled() else { return }
            let category = Telemetry.category(of: error)
            guard category != .transport || canReachNetwork() else { return }
            if sent.withLock({ $0.insert("\(context)/\(category)").inserted }) {
                capture(error, context, category)
            }
        }
    }

    /// Background launches (a widget, a Live Activity, a location wake-up) run
    /// reads nobody is waiting for, and a timeout there says nothing about the
    /// backend. False until the first activation: `start()` runs before it.
    private static let isInForeground = OSAllocatedUnfairLock(initialState: false)

    private static func watchForeground() {
        let center = NotificationCenter.default
        center.addObserver(forName: UIApplication.didBecomeActiveNotification, object: nil, queue: nil) { _ in
            isInForeground.withLock { $0 = true }
        }
        center.addObserver(forName: UIApplication.didEnterBackgroundNotification, object: nil, queue: nil) { _ in
            isInForeground.withLock { $0 = false }
        }
    }

    /// Before the first path reading the network is unknown, not missing.
    static func canReachNetwork(inForeground: Bool, networkSatisfied: Bool?) -> Bool {
        inForeground && networkSatisfied != false
    }

    private static let errors = ErrorReporter(
        isEnabled: { SentrySDK.isEnabled },
        canReachNetwork: {
            canReachNetwork(
                inForeground: isInForeground.withLock { $0 },
                networkSatisfied: NetworkPath.shared.isSatisfied.value
            )
        },
        capture: { error, context, category in
            SentrySDK.capture(error: error) { scope in
                scope.setTag(value: context, key: "context")
                scope.setTag(value: category.rawValue, key: "category")
                if category == .transport {
                    TransportWatch.shared.annotate(scope)
                }
            }
        }
    )

    /// A failure the user would notice (missing buses, stops, timetable), after
    /// any retries ran out.
    static func report(_ error: Error, _ context: String) {
        errors.report(error, context)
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
