# App Store release checklist — Busu Cluj iOS

> **Status:** in-review · **Updated:** 2026-07-10

Everything needed to ship Busu Cluj to the App Store without failing review, including a TestFlight beta phase before the public release. Researched 2026-07-10 from Apple docs + current (2025/2026) developer writeups. Mark items `[x]` as they're verified done. Sources at the bottom of each section.

**Current app state (verified in repo):** bundle id `com.mihaicrisan.busucluj`, iOS 17.0 target, iPhone-only (`TARGETED_DEVICE_FAMILY: 1`) portrait-only, `MARKETING_VERSION 0.1.0` / build `1`, generated Info.plist, no location permission requested yet (map is fixed on Cluj), no Clerk auth yet (planned — `plans/backlog/clerk-auth.md`), Convex backend live, landing at busu-cluj.app with privacy pages.

---

## Phase 0 — Accounts & paperwork (start now, has lead time)

- [ ] **Apple Developer Program enrollment** — $99/yr. Individual = fastest (same day–2 days, ID verification via the Apple Developer iPhone app); organization needs a D-U-N-S number (+3–10 business days). Note: individual enrollment publishes your **personal legal name as "Seller"** on the store — decide if that's acceptable or enroll a company.
- [ ] **EU DSA trader declaration** (App Store Connect → Business → Compliance) — mandatory before any submission; without it apps can't ship to EU storefronts (Romania included). If declared **trader** (required once monetization exists — see `plans/backlog/monetization.md`), your **address + phone + email get published** on the EU product page; solo devs commonly use a P.O. box / virtual address + dedicated number. Pure free/hobby can declare non-trader for now, but switching later is the moment monetization lands.
- [ ] **Free app = no banking/tax paperwork.** The free-apps schedule of the license agreement is active by default. (When IAP comes later: sign the Paid Applications Agreement early — banking/tax verification takes days-to-weeks.)
- [ ] **Reserve the app name early**: create the App Store Connect app record ("Busu Cluj", ≤30 chars, unique store-wide) as soon as enrollment clears. SKU is permanent; bundle ID locks after the first build upload — confirm `com.mihaicrisan.busucluj` is final before uploading anything.
- [ ] **Tranzy 5.2.2 evidence pack** — App Review can demand proof you're allowed to use third-party data ("Authorization must be provided upon request"). Log into apps.tranzy.ai and save PDFs/screenshots of: the general portal T&C, the **CTP Cluj per-agency terms** accepted at API-key creation, and the account page showing your issued key. Check whether the terms require in-app attribution ("data provided by …") — add an about-screen credit either way. *(Couldn't be read non-interactively — login-gated SPA; this is a manual action.)*

Sources: [enrollment](https://developer.apple.com/help/account/membership/program-enrollment/) · [DSA trader](https://developer.apple.com/help/app-store-connect/manage-compliance-information/manage-european-union-digital-services-act-trader-requirements/) · [agreements](https://developer.apple.com/help/app-store-connect/manage-agreements/sign-and-update-agreements/) · [guidelines 5.2.2](https://developer.apple.com/app-store/review/guidelines/)

## Phase 1 — Features review will check (build these before submitting)

- [ ] **App usable without login** (guideline 5.1.1(v)): map + live vehicles + departures must work logged-out. Gate only favorites/sync behind Clerk. Requiring login for core functionality is itself a rejection — and it removes a whole class of review failures.
- [ ] **Sign in with Apple** (guideline 4.8): the moment Clerk exposes Google (or any social) login, an Apple-quality option is **mandatory** (limits data to name+email, hides email). Clerk supports Sign in with Apple natively. Give the Apple button equal-or-greater prominence — burying it below Google has caused rejections. Email/password-only via Clerk = exempt (counts as "your own account system").
- [ ] **In-app account deletion** (guideline 5.1.1(v), mandatory for any account creation): easy to find (Settings → Delete Account), deletes the **whole** account (Clerk user + Convex data), not deactivation. No mailto/support-page flows. If Sign in with Apple is added, deletion must also call Apple's **token revocation REST API**. Applies to social-login accounts too.
- [ ] **Location permission** (when you add nearby-stops/user-dot): **when-in-use only**, never Always/background. Purpose string must be specific — vague ones ("Location is needed for the app to function") get rejected. Use: EN *"Your location is used to show your position on the map and find nearby stops."* / RO *"Locația ta este folosită pentru a-ți afișa poziția pe hartă și stațiile din apropiere."* Localize via InfoPlist.strings. If v1 ships without any location feature, don't include the key at all.
- [ ] **No unused entitlements**: no push notification capability, no background modes unless actually used at launch (guideline 4.5.4 — push must never be required to function). Trivial to add later; they draw review questions now.
- [ ] **Account deletion + privacy policy link also inside the app** (about/settings screen), not just in store metadata.
- [ ] **No placeholder anywhere**: no "coming soon" empty screens, lorem ipsum, or dead buttons — 2.1 rejection.

Sources: [4.8 login services](https://developer.apple.com/app-store/review/guidelines/#login-services) · [account deletion requirements](https://developer.apple.com/support/offering-account-deletion-in-your-app/) · [Clerk Apple connection](https://clerk.com/docs/guides/configure/auth-strategies/social-connections/apple)

## Phase 2 — Project configuration (project.yml / Info.plist)

- [ ] **`ITSAppUsesNonExemptEncryption: NO`** in the generated Info.plist (add under an `info:` block in project.yml). App uses only standard HTTPS → exempt encryption; this key permanently skips the export-compliance question on every upload (a missing answer leaves TestFlight builds stuck at "Missing Compliance", uninstallable). Since the 2021 EAR change, exempt-only apps also don't need the annual self-classification report.
- [ ] **`PrivacyInfo.xcprivacy` privacy manifest** in the app target: declare collected data types, tracking domains (none), and **required-reason APIs** — UserDefaults (`CA92.1`), file timestamps, etc. Missing declarations → ITMS-91053 upload rejections. Then audit SPM deps: SDKs on Apple's "commonly used" list must ship their own manifest + signature (ConvexMobile and Clerk iOS aren't on the list, but verify they bundle a manifest). Run Xcode Organizer → **Generate Privacy Report** on the archive to see the aggregate — use it to fill the nutrition labels.
- [ ] **Versioning discipline**: `MARKETING_VERSION` → `1.0.0` for the release; `CURRENT_PROJECT_VERSION` (build number) must strictly increase on **every** upload. Strategy: keep 1.0.0 through the whole beta and only bump the build number — each new build of an already-beta-approved version skips beta review; bumping the version string re-triggers it.
- [ ] **App icon**: 1024×1024 asset-catalog single-size, sRGB, **no alpha channel** (alpha = ITMS-90717 validation error). Optional: Icon Composer `.icon` for iOS 26 Liquid Glass variants; static icon still fine.
- [ ] **Don't touch `UIRequiredDeviceCapabilities`** — leave at default `arm64`. Adding `gps`/`location-services` permanently narrows installable devices and can never be loosened in updates (ITMS-90109).
- [ ] **Signing**: Xcode "Automatically manage signing" handles distribution cert + App ID + provisioning (cloud signing) — no manual certificate work needed for a solo setup. XcodeGen note: set the development team in project.yml settings.
- [ ] Staying **iPhone-only (`TARGETED_DEVICE_FAMILY: 1`)** is the right call — it removes the iPad screenshot requirement entirely. But reviewers still run iPhone apps on iPad in compatibility mode: verify it doesn't crash there.

Sources: [ITSAppUsesNonExemptEncryption](https://developer.apple.com/documentation/bundleresources/information-property-list/itsappusesnonexemptencryption) · [privacy manifests](https://developer.apple.com/documentation/bundleresources/privacy-manifest-files) · [app icon](https://developer.apple.com/documentation/xcode/configuring-your-app-icon) · [UIRequiredDeviceCapabilities](https://developer.apple.com/documentation/bundleresources/information-property-list/uirequireddevicecapabilities)

## Phase 3 — Pre-submission QA (what review actually tests + what users will hit)

- [ ] **Crash-free cold start on real devices** — crash on launch is the #1 rejection (2.1, ~40% of all rejections). Test the oldest supported iOS on real hardware, plus one small (SE/mini class) and one large (Pro Max) device. Watchdog kills slow launches (0x8badf00d) — keep launch off blocking network calls.
- [ ] **IPv6-only network test** — review runs on NAT64 Wi-Fi; app must fully work. Test via Mac Internet Sharing NAT64 mode.
- [ ] **Airplane-mode / flaky-LTE behavior** — transit users are on the street: launching offline must not crash; show cached routes/stops + a clear "no connection" state; stale vehicle positions should look stale, not silently wrong.
- [ ] **iPad compatibility mode smoke test** (reviewers use iPads even for iPhone-only apps).
- [ ] **Live-data reality check for reviewers**: reviewers sit in California/Ireland — make sure the map defaults to Cluj with visible vehicles **without** location permission, and say so in the review notes. Consider a short demo video link.
- [ ] Accessibility pass (not review-blocking, but Accessibility Nutrition Labels are coming): VoiceOver labels on map/list elements, Dynamic Type at 200% without truncation. Only claim the labels if genuinely met.
- [ ] Convex backend + Clerk instance **stay live during the entire review window** — "backend was down" is a classic 2.1 rejection.

Sources: [guidelines 2.1](https://developer.apple.com/app-store/review/guidelines/) · [accessibility labels](https://developer.apple.com/help/app-store-connect/manage-app-accessibility/overview-of-accessibility-nutrition-labels/)

## Phase 4 — App Store Connect metadata

- [ ] **Primary language: decide before v1 — recommendation: Romanian**, plus an English (U.S.) localization. Changing primary later requires an already-approved localized version, so it's effectively locked. Cross-localization bonus: the RO storefront indexes both ro and en-US keywords.
- [ ] **Name** (≤30): "Busu Cluj". **Subtitle** (≤30): e.g. RO "autobuze în timp real în Cluj" / EN "live bus tracker for Cluj". **Keywords** (100 chars/locale, comma-separated, don't repeat name/subtitle words): RO `autobuz,tramvai,troleibuz,statie,orar,transport,cluj napoca`; EN `bus,tram,tracker,transit,timetable,cluj`. **No "CTP" in name/subtitle/keywords** (trademark, 5.2.1/2.3.7). No pricing words, no "beta/test/demo", no Android/other-platform mentions anywhere (2.3.10).
- [ ] **Description** (≤4000, not search-indexed) — must include the independence line, RO+EN: *"Aplicație independentă. Folosește date oficiale open-data prin platforma Tranzy. Nu este afiliată cu CTP Cluj-Napoca."* / *"Independent app. Uses official open data via the Tranzy platform. Not affiliated with CTP Cluj-Napoca."* This one line defuses 5.2.1 impersonation and 4.1.
- [ ] **Promotional text** (≤170, editable without review) · **Copyright** ("2026 Mihai Crisan") · **Support URL** (working page — busu-cluj.app contact) · **Privacy policy URL** (busu-cluj.app privacy — must name all collected data, third parties incl. Clerk/Convex/Tranzy, retention/deletion).
- [ ] **Category**: primary Navigation (or Travel). **Age rating**: run the new 2025 questionnaire (tiers 4+/9+/13+/16+/18+) — a transit app with no UGC/chat/web browser lands at 4+; don't answer "unrestricted web access" or "user-to-user communication" yes.
- [ ] **Content rights declaration**: yes, app displays third-party content, and you have rights (Tranzy terms — evidence pack from Phase 0).
- [ ] **Screenshots**: only the **6.9" iPhone size is required** (1290×2796 or 1320×2868 portrait), 1–10 per locale, first 3 show in search. Must show the **real app in use** (not splash/login), fictional user data, PNG/JPEG no alpha. Romanian-UI screenshots for the RO locale. App preview video optional (15–30s).
- [ ] **App privacy nutrition labels** (must match reality — mismatch found post-launch can mean removal): Location (precise, app functionality; only if coordinates leave the device — if nearby-stops filtering stays on-device, it's "not collected", worth architecting for), Contact Info + Identifiers from Clerk (email, name, user ID — linked to identity), Diagnostics if any crash reporting. **No tracking** (no ad SDKs) → no ATT prompt.
- [ ] **App Review Information**: contact details; **working demo account** (Clerk email+password — OTP/magic-link-only logins are a review problem: keep a password path or fixed test OTP for the review account); notes field — see the draft below.

**Draft review notes (adapt at submission):**
> Busu Cluj shows real-time public transport for Cluj-Napoca, Romania. Live vehicle data comes from the official Tranzy Open Data platform (tranzy.ai), through which the transit agency CTP Cluj-Napoca publishes GTFS data for third-party developers; API key issued to [name], terms accepted [date] (documentation attached). The map defaults to Cluj-Napoca and shows live vehicles without any sign-in or location permission — browse the map to see the app working from anywhere. Location (when-in-use) is only used to show the user's position and nearby stops. Demo account: [email] / [password]. Account deletion: Settings → Delete Account.

Sources: [app info reference](https://developer.apple.com/help/app-store-connect/reference/app-information/) · [screenshot specs](https://developer.apple.com/help/app-store-connect/reference/app-information/screenshot-specifications/) · [privacy details](https://developer.apple.com/app-store/app-privacy-details/) · [age rating changes](https://developer.apple.com/news/?id=ks775ehf) · [localizations](https://developer.apple.com/help/app-store-connect/manage-app-information/localize-app-information/)

## Phase 5 — TestFlight beta

**Setup**
- [ ] Archive + upload build 1.0.0 (1) via Xcode Organizer (processing: 5–30 min; "Missing Compliance" can't happen if the Info.plist key from Phase 2 is in).
- [ ] Fill **Test Information** (required before external testing): beta app description, feedback email, privacy policy URL, beta review contact, sign-in info (demo account if any flow is auth-gated; otherwise mark not required).
- [ ] **Internal group** (you + any App Store Connect users, up to 100): no review needed, builds available minutes after processing. Smoke test same day. Enable automatic distribution so every upload lands in the group.
- [ ] **External group** for Cluj testers + submit the first build to **Beta App Review** immediately (runs while you keep internal-testing). Turnaround: usually <24–48h, budget 2–3 days; max 6 beta submissions per 24h.

**Running the beta**
- [ ] Recruit **20–50 engaged Cluj locals** (plenty of device/route diversity for a city transit app; small enough to act on feedback) — use the **public link** with a tester cap (~100) shared in local groups (invite emails notoriously land in spam; the link sidesteps that). Use email invites for people you know (named identity + install/session/crash stats in ASC).
- [ ] Per-build **"What to Test"** notes when adding builds to the group.
- [ ] Ship **1–2 builds/week, same version 1.0.0, bumped build number** → instant distribution, no re-review. Only these changes re-trigger beta review: version bump, entitlements, encryption answers, beta description.
- [ ] Click **"Notify Testers"** (or check the auto-notify box) when adding a build — forgetting it is the classic "testers never got the build".
- [ ] Watch **TestFlight → Feedback → Crashes / Screenshots** in App Store Connect ~2×/week; feedback also hits the feedback email. Testers: screenshot → share → TestFlight annotates; crash → automatic feedback prompt.
- [ ] Run **2–4 weeks** of active external testing — long enough to cover real commute patterns and live-GTFS edge cases (vehicle outages, schedule changes). Builds expire **90 days after upload** (no extension) — upload fresh builds before expiry on a long beta.

**Notes**
- Beta approval does **not** pre-warm the real App Review — it's a lighter pass (launches, no crashes, strings present) and carries no weight later. Its real value is catching the top rejection causes (crashes, demo account, metadata) before they cost you a review cycle.
- The **same build** used in TestFlight is submitted to the App Store (select it under the version's Build section) — no re-upload; TestFlight and App Store review can even run concurrently.

Sources: [TestFlight overview](https://developer.apple.com/help/app-store-connect/test-a-beta-version/testflight-overview/) · [external testers](https://developer.apple.com/help/app-store-connect/test-a-beta-version/invite-external-testers/) · [test information](https://developer.apple.com/help/app-store-connect/test-a-beta-version/provide-test-information/) · [feedback](https://developer.apple.com/help/app-store-connect/test-a-beta-version/view-tester-feedback/) · [live review times](https://www.runway.team/appreviewtimes)

## Phase 6 — Submission & launch

- [ ] Pick the final beta build as the release candidate; complete anything still missing in the version page (screenshots, labels, age rating, review notes + demo account **re-tested right before submitting** — expired demo creds are a classic rejection).
- [ ] **Release option: "Manually release this version"** — approved app waits at Pending Developer Release until you press the button. (Phased release is **not available for v1.0** — only for updates; from v1.1 use the 7-day phased rollout, pausable, not rollbackable.)
- [ ] Submit **a few days before the target date**: ~90% of reviews finish within 24h, but first submissions get extra scrutiny (24–72h); queues spike around WWDC and the December shutdown.
- [ ] **If rejected**: Resolution Center reply — name the guideline, quote it, explain point-by-point compliance, attach screenshots/recording; or fix + resubmit with a note. Apple replies ~24h. Metadata-only rejections often don't need a new binary. **Expedited review** exists for critical fixes (use sparingly): developer.apple.com/contact/app-store → expedite.
- [ ] Launch day: press Release, verify the store page in RO + EN storefronts, availability set (worldwide is fine for a free app — diaspora + tourists are real users).
- [ ] Post-launch: `SKStoreReviewController` prompt after positive moments (ratings gate featuring — ~90% of featured apps are 4★+); self-nominate for featuring (App Store Connect → Promote → Nominations) — a polished localized city app is exactly the regional-editorial profile.

Sources: [release options](https://developer.apple.com/help/app-store-connect/manage-your-apps-availability/select-an-app-store-version-release-option/) · [phased release](https://developer.apple.com/help/app-store-connect/update-your-app/release-a-version-update-in-phases/) · [app review](https://developer.apple.com/distribute/app-review/)

---

## Top rejection traps — quick recall

1. **Crash/bug during review** (2.1) — the #1 cause; test IPv6, cold start, iPad compat mode, real devices.
2. **Demo account broken / backend down** (2.1) — re-test creds at every submission; keep Convex live.
3. **Vague location purpose string** (5.1.1(ii)) — name the feature and benefit.
4. **Google login without Sign in with Apple** (4.8).
5. **No in-app account deletion** (5.1.1(v)).
6. **Nutrition labels not matching actual data flows** (5.1.1) — audit Clerk/Convex collection.
7. **Screenshots not showing the real app / metadata mentioning beta, pricing, Android** (2.3.x).
8. **Third-party data authorization missing** (5.2.2) — Tranzy evidence pack ready.
9. **CTP branding/name implying official app** (5.2.1/4.1) — independence disclaimer.
10. **Missing privacy manifest / required-reason API declarations** (ITMS-91053).

## Open questions

- Individual vs organization developer account (seller name = personal legal name vs company; trader status publishes contact info in EU either way once monetization lands).
- Does v1 ship with Clerk auth at all, or fully logged-out (favorites local-only)? Shipping without auth removes 4.8, account deletion, and demo-account requirements entirely — smallest possible review surface. Auth can come in 1.1.
- Does v1 request location, or launch with the fixed Cluj map only (current state)? Same logic — every permission dropped shrinks the review surface.
- Exact Tranzy/CTP terms text — must be read + archived manually from apps.tranzy.ai (login-gated).
