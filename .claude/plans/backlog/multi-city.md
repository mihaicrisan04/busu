# Multiple cities — one "Busu" app or one app per city

> **Status:** parked, last in the backlog. **Trigger:** clear traction in Cluj **and** real requests from another city (Mihai, 2026-10-28). · **Updated:** 2026-10-28

Not planned work. Kept so that, if the trigger fires, the decision and the cost are already known. Until then the rule is the one in `AGENTS.md`: build so that a second city would be a config change, not a rewrite (see "Meanwhile" below).

## Goal

Launch beyond Cluj. Tranzy already exposes six agencies (dev `agencies` table, 2026-10-28):

| agencyId | Agency | City |
|---|---|---|
| 1 | SCTP Iași | Iași |
| 2 | CTP Cluj | Cluj-Napoca (today) |
| 4 | RTEC&PUA Chișinău | Chișinău, Moldova |
| 6 | Eltrans Botoșani | Botoșani |
| 9 | OTL Oradea | Oradea |
| 10 | CT BUS | Constanța |

Decide the shape: rebrand to **Busu** and pick the city in onboarding, or **clone one app per city**.

## The two options

### A. One app, "Busu", city picker (recommended)

- Onboarding gets a city step: it auto-selects from the first location fix and can be changed any time in Settings. The map, search, schedules and favourites are scoped to the selected city.
- One codebase, one release train, one review queue, one listing and screenshot set per platform, and one ratings pool, so every city's reviews lift every other city.
- A Pro purchase covers every city. That matters for students and commuters moving between Cluj, Oradea and Iași.
- Rebranding is cheap on the stores: the App Store name changes with a version update and the bundle ID and App Store ID (6826124052) stay. Existing users just get an update. Same on Google Play (package `com.mihaicrisan.busucluj` stays; nobody sees it).
- ASO cost: "Cluj" leaves the title. Mitigate with the subtitle/keywords ("Autobuze live Cluj, Iași, Oradea…"), App Store **custom product pages** per city (and ads pointing at them), and per-city pages on the landing site (`busu-cluj.app/iasi`, or a new domain).

### B. One app per city, cloned

- Strongest local ASO and identity ("Busu Iași").
- **Very likely rejected on iOS.** App Store Guideline 4.3(a) (Spam): *"Don't create multiple Bundle IDs of the same app. If your app has different versions for specific locations, sports teams, universities, etc., consider submitting a single app and provide the variations using in-app purchase."* Google Play's repetitive-content spam policy points the same way. Getting around this would need each city's transport operator to publish its own app (4.2.6 template apps), which isn't our situation.
- Even if allowed: N× releases, reviews, listings, screenshots, What's New, store accounts' metadata, crash dashboards. One person can't run that.

### Hybrid worth keeping in mind

One binary and one listing (A). Each city still gets its own local storefront: custom product pages, landing pages, social accounts. That gives the local identity of B without the 4.3 risk.

**Recommendation: A + the hybrid marketing.** B is a non-starter on iOS, and the work below has to happen for either option anyway: B would only add the cloning on top.

## What multi-city costs in code (either option)

The data model assumes one agency throughout. Investigated 2026-10-28.

**Backend (`packages/backend/convex`)**

- Agency scope is a single env var, `TRANZY_AGENCY_ID` → `X-Agency-Id` header (`tranzy/lib.ts:53-72`).
- The `agencies` table is synced (`agencies.ts`, cron in `cronManager.ts:67`) but nothing reads it.
- Only `routes` carries `agencyId` (index `by_agency`, unused). `vehicles`, `trips`, `stops`, `shapes`, `stopTimes` and `schedules` would all need an `agencyId` (or a `cityId`) field + indexes. Every query would need to filter by it, and `_generated` regenerates.
- Sync jobs loop over the enabled agencies, one `X-Agency-Id` per request. This multiplies Tranzy calls about N×. **Check Tranzy's rate limits and terms for our key first.**
- **Schedules are the big gap.** Cluj timetables are scraped from ctpcj.ro CSVs (`ctp/lib.ts`, `ctp/schedules.ts`, `syncSchedules.ts`); Tranzy has no calendar. Every other city needs its own timetable source, or the app runs without timetables for that city (live map + live ETAs only). Research per city before committing to it.
- Service hours are hard-coded in UTC for Cluj (`tranzy/vehicles.ts:7-11`), and so is the ETA speed (`queries.ts:141-146`, `AVG_SPEED_KMH = 18`). Both should become per-city config.

**Apps (iOS + Android; same list on both)**

- Hard-coded Cluj centre, region and `isInCluj` box:
  - iOS: `MapViewModel.swift:87`, `LocationService.swift:50`, `MapScreen.swift:106`, `HomeInferenceService.swift`
  - Android: `MapRegion.kt:24-33`, `MapViewModel.kt:112,264`, `MapboxTransitMap.kt:571`
  - These become a `City` config (centre, bounds, timezone, line prefixes, ticketing) delivered from the backend.
- Ticketing is Cluj-only (SMS 7479, 24pay; `BuyTicketsSection` on both apps). Per city it either becomes config or is hidden.
- Line-number prefixes B/M/N/P/S in search and the dial pad are Cluj's (`SearchView.swift:31`, `DialPad.swift:5`, Android `SearchScreen.kt:105`, `DialPad.kt:42`).
- Friday reminder (`FridayTrigger`) is a Cluj programme. Make it per-city or Cluj-only.
- CTP attribution in Settings (`SettingsView.swift:188`) becomes per agency.
- Local SwiftData / Room caches need a city key, and switching cities resyncs. Favourites are scoped per city.
- Brand: app name, icon text if any, onboarding copy (`strings_onboarding.xml:10-11`, xcstrings), landing site, privacy policy, store listing (`assets/app-store/listing.md`), the domain (`busu-cluj.app` → buy `busu.app`/`busu.ro`? keep the old one as a redirect), the email `mihai@busu-cluj.app`.
- Chișinău is in Moldova: different currency and ticketing, and another country to list in. Probably leave it out of the first wave.

## Meanwhile — keep the door open (applies now)

No multi-city work gets scheduled, but new code shouldn't make it harder:

- Don't add new Cluj literals (coordinates, bounds, timezone, phone numbers, URLs, line prefixes) inline. Put them next to the existing ones, in the one place per app that holds city facts, so a future `City` config only has one place to replace. When touching code nearby, fold the scattered ones in, opportunistically, not as a project.
- New backend tables and queries: no hard assumption that there is exactly one agency. Carry `agencyId` where it's free to do so.
- New user-facing copy says "Busu" where it doesn't need the city.

## Proposed phasing (only once the trigger fires)

1. **Phase 0 — research (S):** Tranzy limits for N agencies; timetable sources for Iași, Oradea, Constanța and Botoșani; check how good the live data is per agency (run a sync locally for each `agencyId` against dev and look at vehicles, shapes and stops).
2. **Phase 1 — backend multi-tenant (M):** `agencyId` on every table, sync loops over the enabled agencies, `cities` config table, queries take a city. Cluj stays the default, so the apps keep working unchanged.
3. **Phase 2 — apps city-aware (M–L per app):** `City` config, onboarding step plus Settings picker, scoped caches and favourites, per-city ticketing and attribution.
4. **Phase 3 — rebrand + launch city #2 (M):** name, icon, listing, landing pages, custom product pages. Pick the city with the best data (Oradea or Iași are likely candidates).

Rough total: 3–5 weeks for one person. It's a major release (2.0), not a point update.

## Open questions for Mihai

- A vs B: confirm A (recommended).
- New name: "Busu" alone, or "Busu — autobuze live"? Domain: buy `busu.app` / `busu.ro`?
- Ship a city without timetables (live only), or wait until each city has a timetable source?
- Which city goes second?
- Chișinău: in or out of the first wave?
