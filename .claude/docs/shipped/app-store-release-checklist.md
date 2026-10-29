# App Store release checklist — Busu Cluj iOS

> **Status:** done for 1.0.0 (live 2026-10-26); the reusable App Review traps are BUSU-27 · **Archived:** 2026-10-29 (last updated 2026-10-23)

Everything needed to ship Busu Cluj to the App Store without failing review, including a TestFlight beta phase before the public release. Researched 2026-07-10 from Apple docs + current (2025/2026) developer writeups. Mark items `[x]` as they're verified done. Sources at the bottom of each section.

**Current app state (verified in repo 2026-08-04):** bundle id `com.mihaicrisan.busucluj`, iOS 18.0 target, iPhone-only (`TARGETED_DEVICE_FAMILY: 1`) portrait-only, `MARKETING_VERSION 1.0.0` / build `1`, generated Info.plist merged with `Sources/Info.plist` (encryption-exempt key). Support email everywhere: `crisanmihai2004@gmail.com` (decided 2026-08-04, reconfirmed 2026-09-25 — `support@busu-cluj.app` bounces, domain has no MX). Location: **when-in-use + Always keys shipped** (map position/nearby + Vinerea Verde leave-home reminder — visit monitoring, fully on-device, no background modes; see `docs/shipped/ios-friday-free-tickets-notification.md`). Local notifications only (provisional auth), no push entitlement. **No accounts in v1** (decided 2026-08-01; Clerk deferred — `plans/backlog/clerk-auth-deferred.md`), favourites are local SwiftData. RO+EN localization shipped. Convex backend live. Landing at busu-cluj.app: `/privacy`, `/terms`, `/help` all live (deployed 2026-08-04, RO+EN) and `AppLinks.linksLive = true` — Settings rows open real pages. Also live: unlinked `/android` waitlist page (`docs/shipped/landing-android-waitlist.md`).

**Decisions locked 2026-08-01/02:** individual developer account · non-trader DSA (free v1, no IAP — `plans/backlog/monetization.md`) · no auth in v1 · location ships (when-in-use + opt-in Always) · ~~no analytics in v1~~ → **PostHog + Sentry ship in v1** (reversed 2026-10-18 — `plans/active/product-analytics.md`) · worldwide availability.

---

## Upload day (2026-10-23)

**Done:** #51/#53/#54 merged, landing + prod convex deployed from develop, `v1.0.0` tagged (merge `c928780`), membership active (team ID stayed `QJLTVSB2G4`, `project.yml` unchanged), app record created, **build 1.0.0 (322) uploaded**. Pre-launch prod snapshot in `~/Backups/busu-cluj/`. Listing copy, privacy labels and review notes are final in `docs/app-store/listing.md` (`bun docs/app-store/check-listing.ts` checks the limits).

**Learned:**
- Xcode cloud signing breaks on the "Ş" in the team name: export NFD-decomposes the cert CN in the designated requirement → "Invalid Signature" on upload. Uploads need the **local Apple Distribution cert** (created 2026-10-23 on the MacBook; on a new Mac: Xcode → Settings → Accounts → Manage Certificates → + Apple Distribution).
- Prod's first nightly `sync-shapes` failed in `pruneShapes` ("too many system operations", BUSU-BACKEND-2/3), deleting 6 orphaned shapes left by the old `initShapes`. No user impact; fix in PR #55 needs a prod deploy.
- Prod host (Hetzner 4 GB, 2 vCPU, 8 GB swap): healthy, 66% disk, ~950 MB RAM free; two OOM kills back in April. **No automated backups** of the prod Convex volume.
- Backend is IPv4-only (no AAAA). Fine for review's NAT64 network since the app only uses hostnames.

**Still open before submitting:** Tranzy evidence pack (Codex collecting), Sentry dSYMs for build 322, TestFlight smoke test on the iPhone, reviewer-simulation QA (running), consent toggle decision, 24pay logo email, legal copy read-through.

**Deferred until after release (Mihai, 2026-10-23):**
- Nightly prod Convex backups (cron on the VPS, `convex export`, keep 14 days). Until then the only copy is the pre-launch snapshot in `~/Backups/busu-cluj/`.
- Tranzy email (licensor logos + Romania/Moldova licence territory): not sent, since the data is published as open data. Availability stays worldwide; the draft is in this session's history if it's ever needed.

## Enrollment-day audit (2026-10-22)

**Verified today:** Release build + signed archive succeed on Xcode 27.1 (iOS 27 SDK; Apple has required the iOS 26 SDK since 2026-04-28 and will require iOS 27 from April 2027). Release Info.plist points at `api.busu-cluj.app`, `environment=production`, encryption key present, no background modes, `UIRequiredDeviceCapabilities` stays `arm64`. All landing pages return 200 (RO+EN privacy/terms/help) and both backends answer. PostHog project discards IPs (`anonymize_ips`) and the SDK sends `disableGeoIp`.

**Fixed today (`mihai/release-prep`):**
- privacy policy said "no analytics" — now covers PostHog + Sentry, the opt-out, legal basis, processors and retention (RO+EN). **Needs `mise run landing:deploy` after merge**; the live page still has the old copy.
- privacy manifest: added File Timestamp `C617.1` + System Boot Time `35F9.1`. The statically linked ConvexMobile Rust lib calls `stat`/`fstat`/`lstat` + `mach_absolute_time` and ships no manifest, so ITMS-91053 was likely on the first upload.
- `mise run ios:archive`: archive + upload to App Store Connect, build number = commit count, archive kept in Organizer (dSYMs). `DEVELOPMENT_TEAM` + automatic signing now in project.yml; `mise run ios:device` merged.
- `assets/app-store/README.md`: upload order + specs; `en/03` is 853×1844 and will bounce; the whole set predates the Sep–Oct UI work → recapture before App Store submission (not needed for TestFlight).

**New from the 2026-10-22 research pass:**
- **Age rating questionnaire** (the new 13+/16+/18+ one, incl. the social-media questions required since Sep 2026) must be answered before submitting; all "no" → 4+.
- **Guideline 2.5.19 (2026-10-16)**: no hidden or dormant features. Don't remote-flag anything that wasn't in the reviewed build, so Pro has to ship in a reviewed build.
- **5.1.1(ii)** says usage data needs consent "even if anonymous". Telemetry is currently on by default with a Settings opt-out. Rarely enforced, but a one-line disclosure + toggle on the last onboarding page removes the risk (also the cleaner EU ePrivacy story). **Decision for Mihai.**
- **Team ID after enrollment:** project.yml carries `QJLTVSB2G4` (the free personal team). Check Membership details after enrolling and swap it in project.yml if the paid team ID differs.
- **Sentry dSYMs:** connect App Store Connect under Sentry → Settings → Debug Files once ASC exists. Otherwise TestFlight crashes arrive unsymbolicated (`product-analytics.md` step 3).
- **Prod backend is behind develop** (function-spec diff: prod lacks `shapes:pruneShapes`, still has `tranzy/initShapes`). Deploy before the first TestFlight build so reviewers + testers hit current code and backend Sentry goes live. **Needs Mihai's go-ahead** (`./selfhost/env.sh prod bunx convex deploy`).
- Review times (runway, 2026-10-21): ~13h wait + ~1.5h in review; first external TestFlight build ~18h, sometimes days. Submit the App Store version as soon as the beta build looks good, in parallel rather than after a long beta.
- Enrolling through the Apple Developer iPhone app (charged to the Apple Account) avoids the common card-payment failures. If nothing is confirmed 24h after paying, contact support.
- iPhone Duo (foldable, ships 2026-10-23): apps not built against the iOS 27.1 SDK may be letterboxed on the inner display. We already build with it. Duo screenshots become required in April 2027.

---

## Phase 0 — Accounts & paperwork (start now, has lead time)

- [x] **Apple Developer Program enrollment — decided 2026-08-01: individual** (personal legal name as "Seller" accepted). $99/yr, same day–2 days, ID verification via the Apple Developer iPhone app. Enroll now — everything in Phase 4+ is blocked on it.
- [ ] **EU DSA trader declaration** (App Store Connect → Business → Compliance) — mandatory before any submission; without it apps can't ship to EU storefronts (Romania included). **Decided 2026-08-01: declare non-trader for v1** — v1 ships fully free with no IAP (see `plans/backlog/monetization.md`). The flip to **trader** happens with the Pro-update submission; trader status publishes your **address + phone + email** on the EU product page — solo devs commonly use a P.O. box / virtual address + dedicated number (sort this before the Pro update, not now).
- [ ] **Free app = no banking/tax paperwork.** The free-apps schedule of the license agreement is active by default. When the Pro update approaches: sign the Paid Applications Agreement early — banking/tax verification takes days-to-weeks.
- [x] **Reserve the app name early**: create the App Store Connect app record ("Busu Cluj", ≤30 chars, unique store-wide) as soon as enrollment clears. SKU is permanent; bundle ID locks after the first build upload — confirm `com.mihaicrisan.busucluj` is final before uploading anything.
- [ ] **Tranzy 5.2.2 evidence pack** — App Review can demand proof you're allowed to use third-party data ("Authorization must be provided upon request"). Log into apps.tranzy.ai and save PDFs/screenshots of: the general portal T&C, the **CTP Cluj per-agency terms** accepted at API-key creation, and the account page showing your issued key (crop/blur the key value). Check whether the terms require in-app attribution ("data provided by …") — add an about-screen credit either way. **Drop the files into `docs/compliance/tranzy/`** (scaffolded 2026-08-04, see its README). *(Login-gated SPA — manual action, Mihai.)*

Sources: [enrollment](https://developer.apple.com/help/account/membership/program-enrollment/) · [DSA trader](https://developer.apple.com/help/app-store-connect/manage-compliance-information/manage-european-union-digital-services-act-trader-requirements/) · [agreements](https://developer.apple.com/help/app-store-connect/manage-agreements/sign-and-update-agreements/) · [guidelines 5.2.2](https://developer.apple.com/app-store/review/guidelines/)

## Phase 1 — Features review will check (build/fix these before submitting)

- [x] **App usable without login** (guideline 5.1.1(v)) — resolved by design: **v1 has no accounts at all** (decided 2026-08-01). This also removes Sign in with Apple (4.8), in-app account deletion (5.1.1(v)), and the demo-account requirement entirely — the smallest possible review surface. *(When auth ships in a later 1.x: the full requirements are archived in git history of this file + `plans/backlog/clerk-auth-deferred.md` — Sign in with Apple alongside any social login with equal prominence, real in-app account deletion incl. Apple token revocation, demo account for review.)*
- [ ] **Location — shipped, needs polish** (when-in-use for map/nearby + **opt-in Always** for the Vinerea Verde leave-home reminder). The Always ask follows the approved pattern: user-initiated from an explanatory Settings sheet, purpose string states what/why/on-device, app fully functional without it. Remaining:
  - [x] **Localize both purpose strings into Romanian** — already done: `Sources/Resources/InfoPlist.xcstrings` carries proper RO translations for both location keys (verified 2026-08-04; shipped with the localization work).
  - [ ] Explain the Always usage explicitly in the review notes (draft below) — unexplained Always is the #1 trigger for a location interrogation.
- [x] **Kill the "Soon" placeholder rows before submission** (2.1 placeholder rejection) — done 2026-08-04: `/terms` + `/help` live on busu-cluj.app (RO+EN, `docs/shipped/landing-terms-help-pages.md`), `linksLive = true` flipped. Remaining sub-items:
  - [ ] Mihai reads/approves the drafted legal copy (Claude draft, flagged in PR #22).
  - [x] Support email: `crisanmihai2004@gmail.com` everywhere — landing, iOS `AppLinks.supportEmail`, Android feedback (decided 2026-09-25: `support@busu-cluj.app` bounces (no MX on the domain)). Use it for the App Store Connect support/contact fields too.
  - [ ] Verify all three Settings rows open on device once the flip commit lands.
- [x] ~~**No analytics in v1** (decided 2026-08-02)~~ **Reversed 2026-10-18:** anonymous PostHog (EU) + Sentry ship in v1 with a Settings opt-out — `plans/active/product-analytics.md`. Old rationale kept below for history. — v1 ships with zero analytics SDKs; launch signal comes from App Store Connect metrics + TestFlight. PostHog (anonymous, EU) lands with the Pro/customization update. Payoff now: nutrition labels can be full "Data Not Collected" (if the location audit below holds) and one less SDK to manifest-audit.
- [x] **No unused entitlements** — verified 2026-08-01: project.yml has no push capability and no background modes (visit-monitoring relaunches are exempt; local notifications need no entitlement). Keep it that way — re-verify before archiving.
- [x] **Privacy policy link inside the app** — Settings → About row live: `/privacy` up and `linksLive = true` (2026-08-04).

Sources: [4.8 login services](https://developer.apple.com/app-store/review/guidelines/#login-services) · [account deletion requirements](https://developer.apple.com/support/offering-account-deletion-in-your-app/) · [location best practices](https://developer.apple.com/documentation/corelocation/requesting-authorization-to-use-location-services)

## Phase 2 — Project configuration (project.yml / Info.plist)

- [x] **`ITSAppUsesNonExemptEncryption: NO`** — done 2026-08-04 via `info:` block in project.yml (`Sources/Info.plist`, committed); version keys reference `$(MARKETING_VERSION)`/`$(CURRENT_PROJECT_VERSION)` so build settings stay the source of truth.
- [x] **`PrivacyInfo.xcprivacy` privacy manifest** — done 2026-08-04: `Sources/Resources/PrivacyInfo.xcprivacy` in the Resources phase; declares UserDefaults `CA92.1` (only required-reason API in use — audited: no file-timestamp/uptime/disk/keyboard APIs), no tracking, no collected data types. ConvexMobile bundles **no** manifest (checked the SPM checkout). Still do at archive time: Organizer → **Generate Privacy Report** to confirm nothing surfaces from Convex's Rust FFI.
- [x] **Versioning discipline** — `MARKETING_VERSION` → `1.0.0` (2026-08-04). Reminder for uploads: build number strictly increases every upload; keep 1.0.0 through the whole beta, bump build only.
- [x] **App icon wired** — appiconset (default/dark/tinted) in the asset catalog, registered via `ASSETCATALOG_COMPILER_APPICON_NAME`; verified 1024×1024, sRGB, **no alpha** (2026-08-04). Remaining in `plans/active/app-assets.md`: Mihai's final visual approval of the F mark + screenshots.
- [x] **Don't touch `UIRequiredDeviceCapabilities`** (verified in the Release Info.plist 2026-10-22) — leave at default `arm64`. Adding `gps`/`location-services` permanently narrows installable devices and can never be loosened in updates (ITMS-90109).
- [x] **Signing**: automatic signing + `DEVELOPMENT_TEAM` in project.yml (2026-10-22); `mise run ios:archive` uses cloud signing via `-allowProvisioningUpdates`. Xcode → Settings → Accounts must be signed in with the enrolled Apple ID for the upload step. Swap the team ID if the paid team differs.
- [ ] Staying **iPhone-only (`TARGETED_DEVICE_FAMILY: 1`)** is the right call — it removes the iPad screenshot requirement entirely. But reviewers still run iPhone apps on iPad in compatibility mode: verify it doesn't crash there.

Sources: [ITSAppUsesNonExemptEncryption](https://developer.apple.com/documentation/bundleresources/information-property-list/itsappusesnonexemptencryption) · [privacy manifests](https://developer.apple.com/documentation/bundleresources/privacy-manifest-files) · [app icon](https://developer.apple.com/documentation/xcode/configuring-your-app-icon) · [UIRequiredDeviceCapabilities](https://developer.apple.com/documentation/bundleresources/information-property-list/uirequireddevicecapabilities)

## Phase 3 — Pre-submission QA (what review actually tests + what users will hit)

- [ ] **Full flow-path walkthrough on fresh installs** (delete the app between runs — this is the "start empty flows" pass):
  - onboarding → each permission path: location never-asked / when-in-use granted / denied; notifications provisional / denied
  - Friday-reminder degradation matrix (see `ios-friday-free-tickets-notification.md`): toggle on with notifications denied → row self-disables; Always declined → time-only mode; Always granted → simulate-departure fires and cancels the fallback
  - empty states: zero favourites, search with no results, schedules outside service hours
  - revoke a granted permission in iOS Settings mid-use → return to app → graceful degrade
- [ ] **Crash-free cold start on real devices** — crash on launch is the #1 rejection (2.1, ~40% of all rejections). Test the oldest supported iOS on real hardware, plus one small (SE/mini class) and one large (Pro Max) device. Watchdog kills slow launches (0x8badf00d) — keep launch off blocking network calls.
- [ ] **IPv6-only network test** — review runs on NAT64 Wi-Fi; app must fully work. Test via Mac Internet Sharing NAT64 mode.
- [ ] **Airplane-mode / flaky-LTE behavior** — transit users are on the street: launching offline must not crash; show cached routes/stops + a clear "no connection" state; stale vehicle positions should look stale, not silently wrong.
- [ ] **iPad compatibility mode smoke test** (reviewers use iPads even for iPhone-only apps).
- [ ] **Live-data reality check for reviewers**: reviewers sit in California/Ireland — make sure the map defaults to Cluj with visible vehicles **without** location permission, and say so in the review notes. Consider a short demo video link.
- [ ] Accessibility pass (not review-blocking, but Accessibility Nutrition Labels are coming): VoiceOver labels on map/list elements, Dynamic Type at 200% without truncation. Only claim the labels if genuinely met.
- [ ] Convex backend **stays live during the entire review window** — "backend was down" is a classic 2.1 rejection.

Sources: [guidelines 2.1](https://developer.apple.com/app-store/review/guidelines/) · [accessibility labels](https://developer.apple.com/help/app-store-connect/manage-app-accessibility/overview-of-accessibility-nutrition-labels/)

## Phase 4 — App Store Connect metadata

- [ ] **Primary language: decide before v1 — recommendation: Romanian**, plus an English (U.S.) localization. Changing primary later requires an already-approved localized version, so it's effectively locked. Cross-localization bonus: the RO storefront indexes both ro and en-US keywords.
- [ ] **Name** (≤30): "Busu Cluj". **Subtitle** (≤30): e.g. RO "autobuze în timp real în Cluj" / EN "live bus tracker for Cluj". **Keywords** (100 chars/locale, comma-separated, don't repeat name/subtitle words): RO `autobuz,tramvai,troleibuz,statie,orar,transport,cluj napoca`; EN `bus,tram,tracker,transit,timetable,cluj`. **No "CTP" in name/subtitle/keywords** (trademark, 5.2.1/2.3.7). No pricing words, no "beta/test/demo", no Android/other-platform mentions anywhere (2.3.10).
- [ ] **Description** (≤4000, not search-indexed) — must include the independence line, RO+EN: *"Aplicație independentă. Folosește date oficiale open-data prin platforma Tranzy. Nu este afiliată cu CTP Cluj-Napoca."* / *"Independent app. Uses official open data via the Tranzy platform. Not affiliated with CTP Cluj-Napoca."* This one line defuses 5.2.1 impersonation and 4.1. Be upfront that the app is for Cluj-Napoca — self-selects the right audience.
- [ ] **Promotional text** (≤170, editable without review) · **Copyright** ("2026 Mihai Crisan") · **Support URL** (busu-cluj.app/help — live since 2026-08-04) · **Privacy policy URL** (busu-cluj.app/privacy — must name Convex + Tranzy, and since 2026-10-18 PostHog (EU) + Sentry with the in-app opt-out).
- [ ] **Availability — decided 2026-08-01: worldwide.** Cluj-only usefulness is handled by the description, not availability — diaspora, tourists, and reviewers all benefit.
- [ ] **Category**: primary Navigation (or Travel). **Age rating**: run the new 2025 questionnaire (tiers 4+/9+/13+/16+/18+) — a transit app with no UGC/chat/web browser lands at 4+; don't answer "unrestricted web access" or "user-to-user communication" yes.
- [ ] **Content rights declaration**: yes, app displays third-party content, and you have rights (Tranzy terms — evidence pack from Phase 0).
- [ ] **Screenshots**: only the **6.9" iPhone size is required** (1290×2796 or 1320×2868 portrait), 1–10 per locale, first 3 show in search. Must show the **real app in use** (not splash/login), fictional user data, PNG/JPEG no alpha. Romanian-UI screenshots for the RO locale. App preview video optional (15–30s). (Deliverable lives in `plans/backlog/app-assets.md`.)
- [ ] **App privacy nutrition labels** (must match reality — mismatch found post-launch can mean removal). **Coordinate audit done 2026-08-04**:
  - **Location: "not collected" holds.** No Convex function accepts user coordinates — all coord args are GTFS vehicle/stop data; nearby departures takes client-computed `stopIds`; visit monitoring is on-device.
  - ~~Device identifier~~ **resolved 2026-08-04 (decided: local-only)**: the deviceId-keyed `userPreferences` Convex sync was removed from the app — `AppSettings` is pure `UserDefaults`, `DeviceIdentity` + `UserPreferencesDTO` deleted. Nothing identifying leaves the device; the backend `userPreferences` functions stay (uncalled) for the Clerk-era resync. Favorites are local SwiftData.
  - ~~No Usage Data~~ → since 2026-10-18: **Usage Data → Product Interaction** + **Search History** (PostHog; line-number searches) and **Diagnostics → Crash, Performance, Other** (Sentry), all *not linked*, *not tracking*. No Contact Info. **No tracking** (no ad SDKs) → no ATT prompt. "Data Not Collected" no longer applies — re-verify against the archive privacy report before filling the labels.
- [ ] **App Review Information**: contact details; **sign-in required: NO** (no accounts — no demo credentials needed); notes field — see the draft below.
- [ ] **Ticket tiles (added 2026-08-10)** — the route sheet links out to the operator's ticketing channels (SMS 7479 + the 24pay app via `payby24pay://`). Compliance posture: external purchase of real-world transit service is the *required* mechanism (3.1.5(a) — no IAP), no data leaves the app (labels unaffected). Two follow-ups:
  - [ ] **24pay logo permission** — Mihai emails PTPOnline SRL for OK to show their wordmark (nominative referral use, low risk; note we recolour the white "pay" text for light mode). Park the reply in `docs/compliance/`.
  - [x] **No Apple marks** — the SMS tile uses a green `message.fill` SF Symbol, not the Messages app icon (5.2.5/2.3.7 rejection trigger; fixed 2026-08-10, PR #26).

**Draft review notes (adapt at submission):**
> Busu Cluj shows real-time public transport for Cluj-Napoca, Romania. Live vehicle data comes from the official Tranzy Open Data platform (tranzy.ai), through which the transit agency CTP Cluj-Napoca publishes GTFS data for third-party developers; API key issued to [name], terms accepted [date] (documentation attached). The map defaults to Cluj-Napoca and shows live vehicles without any sign-in or location permission — browse the map to see the app working from anywhere. The app has no account system. Location when-in-use only shows the user's position and nearby stops. The optional "Friday free-ride reminder" (Settings, off by default) can additionally use Always location with visit monitoring to remind users when they leave home on Fridays, when public transport in Cluj is free (a city program, "Vinerea Verde"); it is requested only from an explanatory sheet, processed entirely on-device, and the app is fully functional without it — declining falls back to a fixed-time local notification. Ticket buttons on a line's page link out to the transit operator's official ticketing channels (SMS shortcode 7479 and the 24pay app); no payment is handled in-app.

Sources: [app info reference](https://developer.apple.com/help/app-store-connect/reference/app-information/) · [screenshot specs](https://developer.apple.com/help/app-store-connect/reference/app-information/screenshot-specifications/) · [privacy details](https://developer.apple.com/app-store/app-privacy-details/) · [age rating changes](https://developer.apple.com/news/?id=ks775ehf) · [localizations](https://developer.apple.com/help/app-store-connect/manage-app-information/localize-app-information/)

## Phase 5 — TestFlight beta

**Setup**
- [x] Archive + upload build 1.0.0 via `mise run ios:archive` (or Xcode Organizer) (processing: 5–30 min; "Missing Compliance" can't happen if the Info.plist key from Phase 2 is in).
- [ ] Fill **Test Information** (required before external testing): beta app description, feedback email, privacy policy URL, beta review contact; **sign-in info: not required** (no accounts).
- [ ] **Internal group** (you + any App Store Connect users, up to 100): no review needed, builds available minutes after processing. Smoke test same day. Enable automatic distribution so every upload lands in the group.
- [ ] **External group** for Cluj testers + submit the first build to **Beta App Review** immediately (runs while you keep internal-testing). Turnaround: usually <24–48h, budget 2–3 days; max 6 beta submissions per 24h.

**Running the beta**
- [ ] Recruit **20–50 engaged Cluj locals** (plenty of device/route diversity for a city transit app; small enough to act on feedback) — use the **public link** with a tester cap (~100) shared in local groups (invite emails notoriously land in spam; the link sidesteps that). Use email invites for people you know (named identity + install/session/crash stats in ASC).
- [ ] Per-build **"What to Test"** notes when adding builds to the group.
- [ ] Ship **1–2 builds/week, same version 1.0.0, bumped build number** → instant distribution, no re-review. Only these changes re-trigger beta review: version bump, entitlements, encryption answers, beta description.
- [ ] Click **"Notify Testers"** (or check the auto-notify box) when adding a build — forgetting it is the classic "testers never got the build".
- [ ] Watch **TestFlight → Feedback → Crashes / Screenshots** in App Store Connect ~2×/week; feedback also hits the feedback email. Testers: screenshot → share → TestFlight annotates; crash → automatic feedback prompt. TestFlight's sessions/crashes stats complement PostHog + Sentry, which only see Release builds as production.
- [ ] Run **2–4 weeks** of active external testing — long enough to cover real commute patterns and live-GTFS edge cases (vehicle outages, schedule changes) **and at least two real Fridays for the Vinerea Verde paths**. Builds expire **90 days after upload** (no extension) — upload fresh builds before expiry on a long beta.

**Notes**
- Beta approval does **not** pre-warm the real App Review — it's a lighter pass (launches, no crashes, strings present) and carries no weight later. Its real value is catching the top rejection causes (crashes, metadata, backend issues) before they cost you a review cycle.
- The **same build** used in TestFlight is submitted to the App Store (select it under the version's Build section) — no re-upload; TestFlight and App Store review can even run concurrently.

Sources: [TestFlight overview](https://developer.apple.com/help/app-store-connect/test-a-beta-version/testflight-overview/) · [external testers](https://developer.apple.com/help/app-store-connect/test-a-beta-version/invite-external-testers/) · [test information](https://developer.apple.com/help/app-store-connect/test-a-beta-version/provide-test-information/) · [feedback](https://developer.apple.com/help/app-store-connect/test-a-beta-version/view-tester-feedback/) · [live review times](https://www.runway.team/appreviewtimes)

## Phase 6 — Submission & launch

- [ ] Pick the final beta build as the release candidate; complete anything still missing in the version page (screenshots, labels, age rating, review notes) — re-verify the landing URLs (privacy/terms/help) resolve right before submitting.
- [ ] **v1 release notes ("What's New")** — for a first release this is intro copy, RO + EN. Drafts:
  > **EN:** Live buses, trams and trolleybuses in Cluj-Napoca on a real-time map — departures for every stop, timetables, favourites, and an optional reminder that public transport is free on Fridays.
  >
  > **RO:** Autobuze, tramvaie și troleibuze din Cluj-Napoca pe hartă în timp real — plecări pentru fiecare stație, orare, favorite și un reminder opțional că vinerea circuli gratuit.
  For every update after: notes written per release, honest and specific (no "bug fixes and improvements" filler), same casual tone in both languages.
- [ ] **Release option: "Manually release this version"** — approved app waits at Pending Developer Release until you press the button. (Phased release is **not available for v1.0** — only for updates; from v1.1 use the 7-day phased rollout, pausable, not rollbackable.)
- [ ] Submit **a few days before the target date**: ~90% of reviews finish within 24h, but first submissions get extra scrutiny (24–72h); queues spike around WWDC and the December shutdown.
- [ ] **If rejected**: Resolution Center reply — name the guideline, quote it, explain point-by-point compliance, attach screenshots/recording; or fix + resubmit with a note. Apple replies ~24h. Metadata-only rejections often don't need a new binary. **Expedited review** exists for critical fixes (use sparingly): developer.apple.com/contact/app-store → expedite.
- [ ] **Release hygiene** (the "by the book" pass):
  - tag the release commit `v1.0.0` (and every release after) so any store build maps to exact source
  - keep the Xcode archive + dSYMs for every shipped build (crash symbolication)
  - move this plan to `.claude/docs/shipped/` on release day with a filled-in record of what actually shipped
- [ ] Launch day: press Release, verify the store page in RO + EN storefronts, availability = worldwide, watch App Store Connect metrics (App Analytics is opt-in-only data but free) through the first week.
- [ ] Post-launch: `SKStoreReviewController` prompt after positive moments (ratings gate featuring — ~90% of featured apps are 4★+); self-nominate for featuring (App Store Connect → Promote → Nominations) — a polished localized city app is exactly the regional-editorial profile.

Sources: [release options](https://developer.apple.com/help/app-store-connect/manage-your-apps-availability/select-an-app-store-version-release-option/) · [phased release](https://developer.apple.com/help/app-store-connect/update-your-app/release-a-version-update-in-phases/) · [app review](https://developer.apple.com/distribute/app-review/)

---

## Top rejection traps — quick recall

1. **Crash/bug during review** (2.1) — the #1 cause; test IPv6, cold start, iPad compat mode, real devices.
2. **Backend down during review** (2.1) — keep Convex live the whole window.
3. **Vague/unlocalized location purpose strings, unexplained Always** (5.1.1(ii)) — name the feature and benefit; review notes explain the Friday reminder.
4. **"Soon" placeholder rows still visible** (2.1) — `linksLive` must be true with real pages behind it.
5. **Nutrition labels not matching actual data flows** (5.1.1) — the declared labels (usage, search history, diagnostics — not linked, not tracking) must match the archive privacy report.
6. **Screenshots not showing the real app / metadata mentioning beta, pricing, Android** (2.3.x).
7. **Third-party data authorization missing** (5.2.2) — Tranzy evidence pack ready.
8. **CTP branding/name implying official app** (5.2.1/4.1) — independence disclaimer.
9. **Missing privacy manifest / required-reason API declarations** (ITMS-91053).
10. *(When auth ships later: Sign in with Apple parity (4.8) + in-app account deletion (5.1.1(v)) + working demo account come back into play.)*

## Resolved questions

- ~~Individual vs organization account~~ → **individual** (2026-08-01); personal legal name as Seller accepted.
- ~~Clerk auth in v1?~~ → **no accounts in v1** (2026-08-01); favourites stay local. Auth requirements return with the Clerk update.
- ~~Location in v1?~~ → **yes, shipped**: when-in-use + opt-in Always (Vinerea Verde).
- ~~Trader status~~ → **non-trader for v1**, trader at the Pro update.
- ~~Analytics~~ → ~~none in v1 (2026-08-02)~~ → **PostHog + Sentry in v1** (2026-10-18, `plans/active/product-analytics.md`).
- ~~Availability~~ → **worldwide**.

## Open questions

- Exact Tranzy/CTP terms text — must be read + archived manually from apps.tranzy.ai (login-gated).
- ~~Confirm no Convex query receives user coordinates~~ → **audited 2026-08-04: confirmed, location never leaves the device.** The deviceId `userPreferences` sync surfaced by the same audit was removed same day → location stays out of every data flow (PostHog GeoIP disabled too); the labels now declare analytics + diagnostics instead of "Data Not Collected".
