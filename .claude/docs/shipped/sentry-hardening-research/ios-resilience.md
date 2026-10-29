# iOS data resilience and Sentry signal research

> **Status:** in-review · **Updated:** 2026-10-26

Research handoff for a separately reviewed implementation plan. No application or backend implementation was changed. Checkout: `e00676ec1ac43d1c6fa2e7f2dee6ae43b6a1b86b` (`develop` worktree). App Store availability of 1.0.0 (361) is supplied task context, not independently checked here.

The recommended scope is a small retry helper for the six read-only actions, recovery of failed loads on foreground/reconnect, explicit failure versus empty-result state, and Sentry filtering after recovery has failed. Keep the singleton. Replace legacy Sentry frame-based hang detection with MetricKit diagnostics; retain development crash/error reporting and alerts.

## Evidence and versions

Read `CLAUDE.md`, `.claude/docs/design-ios.md`, the iOS and planning skills, the iOS call sites and consumers, backend action wrappers, pinned third-party sources, and the three Sentry issues through read-only MCP tools.

`project.yml:10–18` specifies minimum versions, not exact pins. This worktree initially had no generated project/lock. `mise run ios:generate && mise run ios:build` succeeded and generated `apps/ios/Busu.xcodeproj/project.xcworkspace/xcshareddata/swiftpm/Package.resolved`:

| Package | Resolved version | Revision / evidence |
| --- | --- | --- |
| ConvexMobile | 0.8.1 | `125b71b2f8725931a5b0e8252f0799ef2adad120`; lock lines 5–10 |
| Sentry Cocoa | 9.31.0 | `2f64c77f77514acd01780d1aac86ae75b7fccd04`; lock lines 23–28 |
| PostHog | 3.92.5 | `f16284d53bb43c2277c1f861a14bb3536d8087cf`; lock lines 14–19 |
| Embedded Rust Convex | 0.10.3 | `convex-mobile` release-source Cargo.lock:415–418; matching `convex-0.10.3` source paths embedded in the 0.8.1 static library |
| Tokio | 1.48.0 | Same lock:1677–1680 and embedded static-library source paths |

Rust source mapping: `convex-mobile` commit `720a79a752e76297cc8c905d4f6e2dfbbc82bae7` updates its iOS submodule to the exact Swift pin above. Its `rust/src/lib.rs` and Cargo.lock are unchanged versus the current mobile checkout examined. The published convex 0.10.3 crate's `.cargo_vcs_info.json` identifies `convex-rs` commit `9fef2d7b81435a8d9324951efed6d46a43d960fb`. This is source/provenance correlation, not a reproducible rebuild of the shipped static library.

Sentry event queries independently returned **9.31.0 for BUSU-IOS-2**, **9.30.2 for BUSU-IOS-3 and BUSU-IOS-4**. Do not assume the generated lock describes older uploaded binaries. The lock lives inside the ignored generated project, so fresh builds can drift within the `from:` constraints. Consider retaining a canonical lock as release hygiene in the implementation plan.

## Q1 — What `channel closed` means

It is an internal Rust message-passing channel error, surfaced as `UniFFI.ClientError.InternalError`, rather than a typed indication that the websocket was closed or the Swift singleton was destroyed.

The relevant chain is:

1. Swift `ConvexClient.action` calls the FFI method, then JSON-decodes its result. [convex-swift 0.8.1, ConvexMobile.swift:118–151](https://github.com/get-convex/convex-swift/blob/125b71b2f8725931a5b0e8252f0799ef2adad120/Sources/ConvexMobile/ConvexMobile.swift#L118).
2. The mobile wrapper lazily initializes and retains a Rust client in an `async_once_cell::OnceCell`; actions run on its Tokio runtime. Any `anyhow::Error` becomes `InternalError { msg: error.to_string() }`. [convex-mobile, rust/src/lib.rs:36–40, 98–168, 274–292](https://github.com/get-convex/convex-mobile/blob/720a79a752e76297cc8c905d4f6e2dfbbc82bae7/rust/src/lib.rs#L36).
3. Rust `action` sends a worker request and awaits two Tokio oneshot receivers: one hands back the operation's result receiver, the second supplies the result. A dropped sender yields `channel closed`. Sending into a closed request channel can also produce that text. [convex-rs 0.10.3, client/mod.rs:298–312](https://github.com/get-convex/convex-rs/blob/9fef2d7b81435a8d9324951efed6d46a43d960fb/src/client/mod.rs#L298).

There is a concrete transient path that does **not** require either worker to die: the action branch creates its result receiver, calls `communicate(...).await?`, and only afterward sends the receiver to the caller. A protocol failure handled inside `communicate` returns early and drops the handoff sender. The outer worker catches the protocol error, backs off and reconnects. [client/worker.rs:79–122, 188–202, 234–273](https://github.com/get-convex/convex-rs/blob/9fef2d7b81435a8d9324951efed6d46a43d960fb/src/client/worker.rs#L188).

The websocket layer also has a send-acknowledgement oneshot; its failure path drains queued messages until reconnect. [sync/web_socket_manager.rs:117–122, 163–209, 280–286](https://github.com/get-convex/convex-rs/blob/9fef2d7b81435a8d9324951efed6d46a43d960fb/src/sync/web_socket_manager.rs#L117). The literal alone cannot identify which channel closed in BUSU-IOS-4; that event has no exception stacktrace.

| Proposed cause | Evidence-based answer |
| --- | --- |
| Client dropped / runtime aborted / worker panic | Could close internal channels. Final Rust client drop aborts its worker (`client/mod.rs:109–119`). The message alone does not establish this. |
| Websocket connection attempt or reconnect failed | Confirmed reachable path. The isolated probe reproduced the exact error and later succeeded on the same client; see Q5. |
| Request made before the initial websocket connected | Supported operation: construction returns before the websocket connects; the mobile client initializes lazily. A connection failure during that work can produce the error. A mandatory application-side `connect()` or arbitrary startup sleep is not required. |
| App backgrounded / network changed / Low Power Mode | Backgrounding can suspend transport and a network transition can force reconnect, but there is no iOS lifecycle or Low Power Mode branch that directly raises this string. None is established as the cause of IOS-4. |

Our singleton is never reset: `ConvexService.swift:4–12` has a static `shared`, private initializer and immutable `client`. Repository, SyncManager and arrivals model retain that same client (`TransitDataRepository.swift:24–30`, `SyncManager.swift:19–22`, `StopArrivalsModel.swift:17`). Foreground/background only starts/stops the heartbeat task (`BusuApp.swift:89–96`). Cancelling a subscription cancels its subscription handle, not the shared client.

**Retryability:** retry the failed operation when it is safe to repeat. All six current iOS actions are read-only wrappers around `ctx.runQuery` (`packages/backend/convex/actions.ts:30–71,94–98`), so retry is safe. Do not generalize that to arbitrary actions or mutations: the SDK also replays outstanding requests on reconnect (`base_client/request_manager.rs:156–165`), so transport failure does not prove the server never executed an operation. Repeated failures after reconnection remain actionable and should be reported.

## Q2 — Complete iOS Convex call-site audit

There are six distinct one-shot action calls, one mutation call and two subscription call sites. No direct one-shot query, auth call, separate HTTP Convex client or extra `ConvexClient` construction exists in `apps/ios/Sources`.

| Call and location | Current failure behavior / user impact | Existing recovery trigger |
| --- | --- | --- |
| `actions:getAllStops`, `TransitDataRepository.swift:91–98` | Reports immediately; `allStops` stays empty, so the map's physical-station layer is missing. Memory-only cache. | `start()` schedules it once. No foreground/reachability reload. A new repository/app launch retries; another explicit `start()` would too. |
| `actions:getAllRoutes`, `SyncManager.swift:41–91` | Reports immediately and retains persistent cache. On a fresh install routes/search/schedules can stay empty. **Cached routes are not published until the network sync returns**, because startup awaits sync before `refreshLocalRoutes` (`TransitDataRepository.swift:37–40`). An offline call that remains pending therefore delays even available local routes. | The 120-second timestamp is a freshness guard, not a timer. Only repository startup currently invokes it; no periodic or foreground route refresh exists. |
| `actions:getRouteBundle`, `TransitDataRepository.swift:102–117` | Returns nil and reports. Map detail stops/shapes disappear; full-screen line detail has nil bundle. `StopsSection.swift:16–33` removes the section once loading ends with no stops. | Map re-selection runs again (`MapViewModel.swift:230–257,271–329`). Shape-miss refetch is a cache fallback, not a network retry. Full-screen detail uses `didLoad = true` **before** the fetch (`LineDetailView.swift:14–30`), so it needs a new model/presentation to retry. Other-direction requests can independently fail. |
| `actions:getRouteSchedule`, `TransitDataRepository.swift:125–142` | Serves fresh seven-day cache, otherwise calls once; on error returns stale/empty cache and reports. Detail timetable can be absent; uncached schedule rows can look like legitimate “no schedule”. | Reopening/reselecting detail can call again. Schedule fallback marks each route loaded even after failed empty fetch (`SchedulesViewModel.swift:45–54`), suppressing per-row retry for that model. |
| `actions:getDaySchedules`, `TransitDataRepository.swift:148–157` | Reports and returns []; Schedules tab tries per-line cache/fetch fallback. | Bulk `didLoadAll` resets on empty (`SchedulesViewModel.swift:25–31`), so a future `.task`/tab lifecycle can retry. No timer or connectivity trigger; per-row failure flags still matter. |
| `actions:getStopRoutes`, `TransitDataRepository.swift:167–184` | Reports; returns available cached subset. Missing connection chips/lines. Failed IDs are not cached as successes. | A later line-detail/map-detail load requests missing IDs again (`MapViewModel.swift:334–340`, `LineDetailView.swift:42–43`). Current open detail does not automatically recover. |
| `activity:heartbeat` mutation, `ConvexService.swift:16–29` | Error discarded. Backend activity-gated real-time ingestion can remain unarmed until a later heartbeat; no individual user-visible error or Sentry issue. | Repeats every 60 seconds while active and fires on next foreground. Existing behavior already supplies a retry cadence. |
| `queries:liveVehicles` subscription, `TransitDataRepository.swift:54–74` | Rust reconnects transport internally; a surfaced publisher failure is reported immediately, then the app subscribes again after 2 seconds. Last vehicle array stays visible, or empty at startup. No stale/error indication. | Existing outer loop, independent of later UI activity. `start()` lacks an idempotency guard and can start duplicate loops if called again; do not use it as the new generic recovery hook. |
| `queries:stopArrivals`, `StopArrivalsModel.swift:14–37` | Same 2-second loop and immediate reporting. Before first update, spinner can remain indefinitely; after an update, old arrivals remain without stale indication (`StopArrivalsView.swift:21–29`). | Existing loop while view `.task(id: stopId)` lives; new stop/presentation starts a new subscription. |

### Recommended small recovery approach

Keep the current service/repository/SyncManager split and the two subscription loops. Add one short `ConvexService` read-action helper and one shared failure classifier; no generalized networking framework or new repository protocol hierarchy.

1. Route only the six read-only actions through the helper. Use three total attempts with cancellation-aware waits, for example 0.5 and 2 seconds, with small jitter. Retry only known transient failures. Preserve the existing cache fallback at each caller and report only after the helper returns a final failure. Check cancellation before calls, after their awaits, and before reporting or updating UI.
2. Publish cached local routes **before** attempting remote sync, then refresh after successful sync. Add in-flight coalescing for routes/stops so simultaneous activation, reconnect and launch do not duplicate work. Record successful empty results separately from “never loaded/failed”; `allStops.isEmpty` alone cannot express that distinction.
3. Add a repository recovery entry point separate from `start()`: initial startup, `.active`, and a genuine reconnect call it to retry missing/failed reference data and stale route sync. Observe `watchWebSocketState()` (already available in 0.8.1) and a small `NWPathMonitor` in the service; debounce/coalesce triggers and require foreground activity. Reachability is a hint, not a guarantee of backend connectivity. Never gate the initial load on reachability. The SDK's state publisher is a `PassthroughSubject`, so late observers can miss the current state (`ConvexMobile.swift:156–158,387–398`).
4. For visible details and schedules, use a small recovery generation/observable trigger to rerun only failed loads. Reset the full-screen `didLoad` guard on failure and avoid marking an uncached failed schedule as loaded. A failed fetch must be distinguishable from valid nil/[]; a small explicit outcome/loaded-state flag is sufficient. Keep successful content and existing caches. Do not prefetch every line on each reconnect.
5. Keep subscription retry loops for publisher failure/termination; classify errors before reporting and use increasing capped backoff for persistent failures (reset on successful update). Ordinary transport disconnects already reconnect inside Rust and need no new subscription per state change. Show a modest offline/reconnecting or stale status where loading otherwise becomes indefinite; keep retry available for final failures. Stop duplicate subscriptions and retain ownership of startup/recovery tasks.

**Cancellation limitation:** this is an attempt budget, not a hard elapsed-time bound. The generated UniFFI 0.8.1 async wrapper polls Rust through a continuation with no Swift cancellation handler (`Sources/UniFFI/convexmobile.swift:1500–1529`); its cancelled call status is not supported (`304–305`). An outstanding read can wait through a long outage. Do not promise a hard timeout implemented as a cancelling task-group race without proving it returns: task groups wait for non-cooperative children. Retain/coalesce pending work, ignore cancelled or superseded results, and show recoverable UI state. A true abort/deadline API or SDK change is a separate, higher-risk follow-up if physical-device tests require it.

| Error | Retry / Sentry policy |
| --- | --- |
| Swift `CancellationError`, cancelled owning task, `NSURLErrorCancelled` | Stop retries; no issue. Test post-await cancellation because FFI may still complete. |
| Typed `ClientError.InternalError(msg: "channel closed")` | Retry reads; recovered failures become diagnostic breadcrumbs/counters. On exhaustion while not known offline, capture one degraded-load error with context, attempts and elapsed time. Do not globally discard this string. |
| Known `NSURLErrorDomain` offline/connection-lost/timeout/cannot-connect codes, including a bounded underlying-error chain | Retry safe reads where useful; known offline is normal operational state and should not create an issue. Reconnect must recover the UI. Repeated online timeout/unreachable-host failures can indicate deployment/configuration failure and should remain visible after exhaustion. |
| Decode/encoding failure; server argument validation; `ConvexError`; unrecognized internal/server error; SwiftData save failure | No blind transport retry; report with context. Subscription decode failures are wrapped as `InternalError`, so suppressing the entire enum case would hide schema defects (`ConvexMobile.swift:357–383`). |
| Auth denied, TLS/certificate failure, wrong deployment URL | Treat as configuration/security/application failures, not generic offline noise. Keep alerts. |

Rust websocket failures usually surface through FFI as internal strings, not Foundation `URLError`. A URL-error filter alone will not address IOS-4. Start with the exact verified channel message; add further patterns only with captured evidence.

## Q3 — App hang assessment and launch audit

Read-only Sentry evidence:

| Issue | Event / onset UTC | Build / SDK | Additional evidence |
| --- | --- | --- | --- |
| [BUSU-IOS-2](https://mihais-org-c0.sentry.io/issues/BUSU-IOS-2) | `aeb724d3a3934f368baefcb47922baea`, 2026-10-23 21:33:21.963 | TestFlight 358, Cocoa 9.31.0 | App start 21:33:08; low-memory warning 21:33:12.356; cellular breadcrumb 21:33:16.432; idle main run loop. Sampled Tokio worker 9 is parked in a condition-variable wait, not executing main-thread work. |
| [BUSU-IOS-3](https://mihais-org-c0.sentry.io/issues/BUSU-IOS-3) | `9fd86d7b97af415aa82e72f63fe10e1d`, 2026-10-23 21:33:21.771 | Dev debug 1, Cocoa 9.30.2 | App start 21:33:09; low-memory warning 21:33:12.251; cellular breadcrumb 21:33:16.216; same idle main-thread stack. |

**Assessment: suspected detector/system-lifecycle artifacts, not established application deadlocks.** The two events are 192 ms apart and memory warnings 105 ms apart. Given the supplied same-phone context, shared OS pressure/suspension is more plausible than two independently blocked main threads. Jetsam/OS termination is a hypothesis, not a finding; free-memory snapshots and warnings do not prove why the processes ended. There is no application blocking frame in either event. Nor does an idle sample rule out an earlier real stall: a detector may sample after the blocking work stopped.

The “Fatal” label is inferred on a subsequent launch from a persisted hang that never received its stopped callback; it is not an Apple watchdog termination report. The SDK marks it fatal if it finds a stored hang without a recorded crash (`SentryHangTrackingIntegration.swift:176–201`). It also explicitly supplies `in_foreground=true` and `is_active=true` for these hang events (`166–172`), so those fields do not independently exclude a lifecycle false positive. [Sentry Cocoa 9.31.0 source](https://github.com/getsentry/sentry-cocoa/blob/9.31.0/Sources/Swift/Integrations/AppHangTracking/SentryHangTrackingIntegration.swift#L166).

V2 is the default on iOS, confirmed by `SentryDependencyContainer.swift:563–576`. It measures delayed frames, not a proof that a particular main-thread frame is blocked (`SentryANRTrackerV2.swift:79–109,157–180`). Known relevant history:

- Sentry deprecated legacy App Hang tracking in **9.29.0** because of false positives and poor stack relevance, recommending MetricKit. Both event SDK versions already include this guidance. [Maintainer PR #8944](https://github.com/getsentry/sentry-cocoa/pull/8944), [9.31.0 Options.swift:633–675](https://github.com/getsentry/sentry-cocoa/blob/9.31.0/Sources/Swift/Options.swift#L633).
- [Issue #5907](https://github.com/getsentry/sentry-cocoa/issues/5907) describes invalid V2 durations around background launch. Earlier fixes for foreground frame-delay resets and high durations are recorded in the current changelog (#6381 and #7354); upgrading from 9.30.2 to the already-used 9.31.0 is not evidence of a fix for these events.
- [Issue #8317](https://github.com/getsentry/sentry-cocoa/issues/8317) reports the same idle-run-loop signature and fatal variants around scenes/background location. Its CarPlay scenario does not match Busu; the location/lifecycle similarity is supporting context, not a reproduction. The live issue is closed as not planned.
- The iOS 27 simulator deadlock discussed in [Flutter #193440](https://github.com/flutter/flutter/issues/193440) concerns Cocoa **8.58.x** with debug symbolication/duplicate-SDK checking. It does not establish a Cocoa 9.30/9.31 defect in this native SwiftUI app. No verified iOS-27-specific fix explaining these three events was found. Do not filter all iOS 27 events.

Launch audit:

- `BusuApp.swift:16–38`: synchronous PostHog/Sentry startup, navigation font setup, schema/disk-backed `ModelContainer` initialization; fatal error if container creation fails. Container migration/opening is a plausible cold-launch main-thread cost and deserves a measured launch trace, not a speculative rewrite.
- Favorites initialization performs a synchronous SwiftData fetch (`FavoritesManager.swift:11–21`). App settings reads UserDefaults. Convex client creation creates a Tokio runtime but establishes transport lazily; six Tokio worker threads in an event are expected runtime machinery.
- Repository network loading is asynchronous from `AppTabView.swift:43–46`; there is no explicit semaphore, synchronous network call or `DispatchQueue.main.sync` in this inspected launch path. Slow awaited networking can stall content loading without blocking the main thread.
- AppDelegate may start CLLocation visit monitoring when enabled (`AppDelegate.swift:10–18`, `HomeInferenceService.swift:18–26`); launch start itself does not synchronously run the home-inference history calculation.

**Recommendation:** set `enableAppHangTracking = false` and `enableMetricKit = true` for consented dev and production sessions. Keep crash capture, error capture and production watchdog tracking. MetricKit is **false by default in Cocoa 9.31.0** (`Options.swift:738–759`); disabling the old detector alone would lose hang diagnostics. System diagnostics have different timing/coverage and do not provide guaranteed immediate alerts or definitive attribution of every fatal hang; physical-device validation is required.

Alternative (small effort, moderate residual noise): retain the old detector temporarily, raise `appHangTimeoutInterval` from 2 to 5 seconds and set `enableReportNonFullyBlockingAppHangs = false`. This loses shorter hang coverage and **does not remove either reported event class**, because both are fully blocking. Setting timeout to zero is not a disable switch: the current SDK resets it to 2 seconds. There is no current `enableAppHangTrackingV2` switch to fall back to V1. The experimental watchdog-V2 option is a different feature. Avoid broad `beforeSend` filters based on `mach_msg` frames, fatal severity, or all hang types.

Watchdog tracking is a separate inferred-termination mechanism (`SentryWatchdogTerminationLogic.swift:43–124`), not an Apple crash report. Consider disabling just this heuristic in local debug builds if force-stop/reinstall testing creates noise, while retaining dev exceptions, crashes and MetricKit. This is not necessary to fix IOS-2/3's legacy AppHang mechanism.

## Q4 — Sentry hygiene

Current configuration is in `Telemetry.swift:45–53`: shared DSN, environment selected by build, privacy protections, and 100% transaction sampling. `report` only drops Swift `CancellationError`, then consumes a once-per-context-per-launch slot (`64–75`).

- **Sampling:** use `tracesSampleRate = 0.1` in production as an initial policy and retain 1.0 in development for deliberate performance testing. 10% is a proposed starting value, not a quota calculation; confirm actual traffic/cost with Mihai. It samples transactions, not errors/crashes. Keep error `sampleRate` at its default 1.0. At very low traffic, temporarily keeping 1.0 is reasonable if Mihai explicitly prefers complete performance data. Ensure first-bus timing spans finish/cancel on teardown as well as success (`TransitDataRepository.swift:51–65`).
- **Environments:** retain `production` and `development` (`project.yml:80–87`, `AppConfig.swift:5–19`). The existing event tags confirm both work. Keep the same project for dev; maintain a development-specific alert rule alongside production alerts, rather than suppressing dev events. No alert rules were changed or audited here.
- **Release/dist:** the SDK's automatic `bundleIdentifier@version+build` is already correct: prod `com.mihaicrisan.busucluj@1.0.0+358`, dev `.dev@1.0.0+1`, with dist 358/1. [SentryReleaseName.swift:5–16](https://github.com/getsentry/sentry-cocoa/blob/9.31.0/Sources/Swift/Helper/SentryReleaseName.swift#L5). Explicitly setting the same values is optional; do not introduce a competing naming convention. Dev build 1 is reused, so add a non-secret `git_sha` build tag and, ideally, unique dev build identity. Add a build/distribution tag if separating TestFlight from App Store within production is desired; `build_type=test` versus release is evidence already available. Verify dSYM upload/matching for future builds; IOS-3's unsymbolicated entry frames reduce debugging value, but dSYM upload configuration was not audited.
- **Filter at the call site first:** check consent and cancellation, retry, then classify, then deduplicate, then capture. A transient success must not consume the context's error slot. Today a report attempted while Sentry is disabled can still consume that slot, hiding a later error after opt-in. Add `isEnabled` before recording the dedupe key. Separate at least stable transport/decode/server/storage categories so an exhausted transient does not suppress a later schema/storage defect in the same context.
- **Global filter as a backstop:** use typed cancellation and a narrow NSError domain/code allowlist, inspecting a bounded underlying-error chain. `beforeSendWithHint` exposes `hint.originalError` in this resolved SDK and takes precedence over `beforeSend`; it is a transitional/deprecated API in 9.x (`Options.swift:175–188`, `Protocol/SentryHint.swift:23–29`). The implementation plan can use it deliberately with a version note, or keep typed filtering in `report` and use stable event domain/code fields in `beforeSend`. Test the actual serialized NSError shape. Avoid English message substring filters such as “cancel”, “network”, or all `InternalError`.
- **Signal after exhaustion:** expected offline/cancellation gets local status and bounded breadcrumbs; recovered `channel closed` gets no issue. Persistent read loss while apparently connected gets one issue with context, failure category, attempt count, elapsed duration, foreground and transport state, and cache availability. Preserve server, validation, decode and storage failures. Do not attach request arguments, precise location or secrets.
- **Consent:** preserve default-off behavior before the onboarding choice (`Telemetry.swift:15–17,30–32`) and the shared usage-data switch; keep privacy options. Development alerts require opt-in too. No simulator consent was enabled in this investigation.

## Q5 — Reproduction and its limits

The requested environment-specific failure was **not reproduced in the iOS simulator**. The current app built successfully, installed and launched on an iPhone 17 / iOS 26.5 simulator; after Home/background and reopen, it was responsive and its accessibility snapshot contained live vehicle groups. Onboarding remained unfinished, so no analytics/Sentry opt-in was submitted. No iOS 27 runtime or Low Power Mode test was available/performed. Simulator Wi-Fi controls do not establish loss of the host's Rust socket connectivity; host networking was not disrupted.

A stronger bounded transport experiment did reproduce the **exact SDK exception** using the **same ConvexMobile 0.8.1 package on macOS**, including its bundled Rust core, without Sentry or any real backend:

1. Retain one `ConvexClient` pointing at unused `http://127.0.0.1:18763`.
2. Call a read action. A local fake websocket server begins listening after three seconds.
3. Retry reads on that same instance. The fake server sends correctly shaped `ActionResponse` values containing [].

Observed output:

```text
STATE connecting
STATE connecting
ATTEMPT 1 ERROR UniFFI.ClientError.InternalError(msg: "channel closed")
...
STATE connected
ATTEMPT 2 SUCCESS []
ATTEMPT 3 SUCCESS []
ATTEMPT 4 SUCCESS []
ATTEMPT 5 SUCCESS []
ATTEMPT 6 SUCCESS []
PROBE_EXIT 0
```

This proves initial connection failure is sufficient and same-client recovery is possible. It does not reproduce IOS-4's physical-device scheduling, memory pressure or Low Power Mode, nor prove which channel failed in that event. The server observed an extra action message relative to successful returned reads, consistent with outstanding request replay; do not apply this retry policy to side-effectful actions.

The probe and evidence are retained under `.research/convex-channel-repro/`; its `Package.swift` references this worktree's resolved SDK. The first fake-server attempt omitted required `logLines`, so its recovery phase timed out; that was corrected and the successful evidence above comes from the second run. No claim of recovery relies on the malformed fixture. Native probe linking warned that the bundled library's macOS minimum was newer than the probe target; the executable nevertheless ran successfully on this host.

## Alternatives, effort and risk

| Option | Effort | Risk / tradeoff |
| --- | --- | --- |
| **Recommended:** shared safe-read helper, failed-load recovery on activation/reconnect, truthful load state, reporting classification, MetricKit + legacy detector off | Medium, roughly 1–2 focused engineering days plus physical-device QA | Main risks are duplicate triggers, cancellation/stale results and treating valid empty data as failure. Does not provide a hard FFI request deadline. |
| Only retry `loadAllStops` and lower transaction sampling | Small, hours | Leaves route startup, visible details, schedules and hang noise unresolved. Suitable only for an explicitly reduced hotfix scope. |
| Add persistent all-stops cache | Medium additional scope | Useful offline station layer, but adds SwiftData migration/invalidation choices. Existing memory cache + recovery is the smaller initial change. |
| Replace action wrappers with subscribe-first one-shot reads or upgrade/fork the Rust SDK | Large | Can change lifecycle/cancellation and numeric decoding behavior; existing action payload models use plain JSON. Investigate only if the small fix fails measured tests. |
| Rebuild the singleton on `channel closed` | Medium-to-large | Unnecessary for the reproduced failure. Existing repositories retain the old immutable client, so replacement alone leaves consumers/subscriptions stranded. Reserve for proven persistent worker death and a separate design. |
| Keep legacy hangs at 5 seconds, exclude non-fully-blocking | Small | Retains known detector limitations; excludes genuine short stalls and does not eliminate these fully-blocking false-positive candidates. |

## Test plan for the implementation

Use the existing `BusuTests` target (`project.yml:89–100`), despite the iOS skill's older note that no target exists. Keep tests focused on recovery behavior, not helper internals.

1. **Retry/classification units:** a narrow injected operation fails once/twice with typed channel-closed and then returns data; verify attempts, one cache update and zero captured issue. Exhaustion captures once when appropriate. Validate cancellation before/during backoff and post-await; offline/cancel suppression; permanent decode/server/validation/storage errors still captured. Verify a transient cannot consume the later permanent-error dedupe slot, and opt-out cannot consume an opt-in slot. Use a test capture hook, not a real DSN.
2. **Repository/view-model units:** load cached routes before a blocked remote read; route/stops calls coalesce when launch, `.active`, network-restored and websocket-connected arrive together. Successful [] does not cause repeated reload. Failed stops recover without app restart. Failed detail `didLoad` and per-row schedule flags permit recovery. Valid “no schedule” stays distinct. Changing selection while a request finishes cannot publish stale results. Startup/recovery never duplicates vehicle subscriptions.
3. **SDK probe:** repeat the retained unavailable-localhost/delayed-server fixture against the resolved package; then use a test-only simulator endpoint or isolated transparent proxy to drop/reset the websocket during a read. Do not switch host network services off. Verify later calls and subscriptions recover on the same client and no recovered-error issue is sent.
4. **Simulator matrix:** clean install online; clean install offline then restore without relaunch; warm launch with cached routes and no network; transient failure while opening route/details/schedules; background during first fetch, foreground; repeated foreground/reconnect bursts; long outage with pending FFI call; tab/sheet cancellation. Confirm stops/routes/current visible content recover, valid empty data remains valid, offline/stale states are accurate and UI stays responsive. Build with `mise run ios:generate && mise run ios:build`; run `BusuTests` on the available simulator. No JS implementation is proposed; if backend files change later, run `mise run check`.
5. **Physical iPhone 13 / iOS 27.0.1:** with and without Low Power Mode, Wi-Fi→cellular→offline→online transitions, lock/unlock, background for 30+ minutes, memory warning/pressure where safe, and both installed bundle IDs. Record exact UTC interaction times, network state, per-app launch time and OS diagnostics. Test detached from debugger for hang behavior; the SDK disables legacy hang tracking when debugger-attached. Keep data sharing off for ordinary QA; any deliberate test event delivery needs its own explicit authorization because this research allowed Sentry reads only.
6. **Hang validation:** instrument cold/warm launch on device, including existing-cache and migration cases, and inspect Time Profiler/Organizer hang evidence. Use a local test build that intentionally blocks main for >5 seconds and one that only awaits networking, background then resumes, and force-quits/relaunches. Observe capture through a local test transport. Verify MetricKit callback/conversion on physical device and accept its delivery limitations; simulator response alone cannot certify it. Compare with Apple watchdog/jetsam diagnostics before declaring IOS-2/3 genuine hangs or confirmed false positives.
7. **Telemetry acceptance:** production transaction sampling set to reviewed rate; dev errors still tagged `development` and alertable; release/dist match app binary; consent off captures nothing; fatal crash events are never dropped by the network-noise filter. No Sentry settings or real test events need changing during unit/simulator validation.

## Open questions for Mihai

- Were both apps intentionally started around 2026-10-23 21:33:08–09 UTC, and was there a lock, force-quit, phone reboot, memory-pressure event or test automation at 21:33:21? Can Apple `.ips`/jetsam/watchdog diagnostics from that interval be supplied? This would distinguish termination from detector noise.
- For IOS-4, did the station layer stay absent until restart, and did buses/routes load afterward? The event establishes the failed read but gives no recovery timeline.
- Accept 10% production transaction sampling as the initial rate, or retain 100% temporarily while live traffic is small? Keep 100% dev performance sampling?
- Is reference-data recovery plus a retry/offline state sufficient for the first patch, or is persistent offline access to all stations a release requirement?
- Keep production watchdog heuristics and disable only legacy frame hangs as recommended? Optionally disable watchdog heuristics in local dev while preserving dev crashes/errors and MetricKit.

## Execution and cleanup

- `mise run ios:generate && mise run ios:build`: **Build Succeeded**. No worktree setup/env-copy task was needed. No `.env` or secret files were read.
- Read-only Sentry issue/event/SDK/breadcrumb/thread queries only; no issue status, alert, project or release changes.
- Only new research report/probe artifacts are intended git changes. No application/backend tracked-source diff, commits, pushes, PRs, archives or uploads.
- Local fake server terminated after the probe; localhost port 18763 checked for a remaining listener. Simulator app/session closed; the previously-off test simulator is shut down at handoff. Shared already-running simulators and the main checkout were left untouched.
- Evidence: `.research/convex-channel-repro/evidence/ios-build.log`, `sdk-probe.log`, `fake-server.log`, and `Package.resolved.json`. Probe source is intentionally experimental, not proposed production implementation.
