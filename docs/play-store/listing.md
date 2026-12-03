# Google Play listing — Busu Cluj (Android)

Source of truth for everything typed into Play Console. Edit here first, then paste. `bun scripts/check-listings.ts` checks the length limits (also part of `mise run check`). Plan and timeline: BUSU-6.

Default language **Romanian – ro-RO**, plus the translation **English (United States) – en-US**. The copy is the App Store listing (`docs/app-store/listing.md`) minus what's iOS-only: Live Activities, "App Store" and the leave-home Friday reminder. On Android the Vinerea Verde reminder is a local notification every Friday at 07:30 (`FridayTrigger.fallbackTime`), with no background location.

## Create app

**Home → Create app**

| Field | Value |
|---|---|
| App name | `Busu Cluj` |
| Default language | Romanian – ro-RO |
| App or game | App |
| Free or paid | Free (permanent; Busu+ is in-app purchases from 1.3) |
| Declarations | tick Developer Program Policies and US export laws |

## Busu+ products (1.3)

**Monetize with Play → Products.** Ids are permanent (BUSU-16). RevenueCat entitlement `plus`, offering `default`.

| Product | Type | Price |
|---|---|---|
| `plus`, base plan `yearly` | subscription | 49.99 RON/year |
| `plus`, base plan `monthly` | subscription | 9.99 RON/month |
| `lifetime` | one-time product | 249.99 RON |

Grace period and account hold on. Everyone has Busu+ free through 2027-03-08: it ends 2027-03-09, 00:00 Cluj (`Plus.SHIPPING_GIFT_ENDS_AT`), and the apps show 8 March.

## Store settings

**Grow users → Store presence → Store settings**

| Field | Value |
|---|---|
| App category | Maps & Navigation |
| Tags | up to 5 from Play's list, transit and navigation ones |
| Email | `mihai@busu-cluj.app` |
| Phone | optional, leave empty |
| Website | `https://busu-cluj.app` |
| External marketing | leave on |

## Main store listing — Romanian (ro-RO)

**Grow users → Store presence → Main store listing**

<!-- listing:ro:title -->
```
Busu Cluj
```

<!-- listing:ro:short -->
```
Autobuze, tramvaie și troleibuze din Cluj, live pe hartă, cu sosiri și orare.
```

<!-- listing:ro:full -->
```
Busu îți arată fiecare autobuz, tramvai și troleibuz din Cluj-Napoca, live pe hartă. Poziții reale, actualizate la câteva secunde, nu estimări.

CE POȚI FACE
• Harta live: toate vehiculele din oraș. Atingi unul și vezi linia și traseul.
• Sosiri în stație: cine vine, în câte minute și la câte stații distanță e.
• Orarul complet: plecările de luni–vineri, sâmbătă și duminică, cu următoarea cursă evidențiată.
• Stațiile pe traseu: toate opririle unei linii și legăturile din fiecare stație.
• Favorite: salvezi liniile pe care le folosești și le ai mereu primele, cu minutele până la următoarea plecare.
• Căutare rapidă: tastezi numărul liniei și ajungi direct la ea.
• Bilet prin SMS sau 24pay: deschizi SMS-ul de bilet sau aplicația 24pay direct de pe ecranul liniei.
• Vinerea Verde: vinerea, transportul în comun din Cluj e gratuit. Dacă vrei, îți trimit un reminder vineri la 7:30 să lași mașina acasă.
• Mod întunecat, în română și engleză.

FĂRĂ CONT, FĂRĂ RECLAME
Busu e gratuită, nu-ți cere cont și nu are reclame. Locația ta rămâne pe telefon. Statisticile de utilizare sunt anonime și le poți opri oricând din Setări.

Busu e făcută de un singur om, din Cluj. Dacă ceva nu merge sau ai o idee, scrie-mi din Setări → Trimite feedback.

Aplicație neoficială și independentă, nu este afiliată cu CTP Cluj-Napoca. Folosește date oficiale open-data prin platforma Tranzy.
```

## Main store listing — English (en-US)

**Main store listing → Manage translations → Add your own translations → English (United States)**

<!-- listing:en:title -->
```
Busu Cluj
```

<!-- listing:en:short -->
```
Live buses, trams and trolleybuses in Cluj, with arrivals and timetables.
```

<!-- listing:en:full -->
```
Busu shows every bus, tram and trolleybus in Cluj-Napoca, live on the map. Real positions, updated every few seconds, not estimates.

WHAT YOU CAN DO
• Live map: every vehicle in the city. Tap one to see its line and route.
• Stop arrivals: what's coming, in how many minutes, and how many stops away it is.
• Full timetable: departures for weekdays, Saturday and Sunday, with the next one highlighted.
• Stops along the route: every stop on a line, plus the connections at each one.
• Favorites: save the lines you ride and keep them on top, with minutes to the next departure.
• Quick search: type the line number and jump straight to it.
• Tickets by SMS or 24pay: open the ticket SMS or the 24pay app right from the line sheet.
• Vinerea Verde: on Fridays, public transport in Cluj is free. If you want, I'll remind you at 7:30 on Friday morning to leave the car at home.
• Dark mode, in English and Romanian.

NO ACCOUNT, NO ADS
Busu is free, needs no account and has no ads. Your location stays on your phone. Usage stats are anonymous and you can turn them off anytime in Settings.

Busu is made by one person, in Cluj. If something's off or you have an idea, write to me from Settings → Send feedback.

Unofficial, independent app, not affiliated with CTP Cluj-Napoca. Uses official open data via the Tranzy platform.
```

## Graphics

Rendered by `apps/composer` (`STORE=play mise run store:render`) into the iCloud media folder, not git. Specs and sources: `assets/app-store/README.md` → Google Play.

| Slot | File | Spec it meets |
|---|---|---|
| App icon | `assets/app-store/promo/play/icon.png` | 512×512, 32-bit PNG with alpha, 21 KB, full-bleed square (Play applies the mask) |
| Feature graphic (ro-RO) | `assets/app-store/promo/play/ro/feature-graphic.png` | 1024×500, 24-bit PNG, no alpha |
| Feature graphic (en-US) | `assets/app-store/promo/play/en/feature-graphic.png` | same |
| Phone screenshots (ro-RO) | `assets/app-store/play/ro/01-live-map.png` … `07-vinerea-verde.png` | 7 × 1080×1920 (9:16), 24-bit PNG, no alpha. Upload in file order |
| Phone screenshots (en-US) | `assets/app-store/play/en/01-live-map.png` … `07-vinerea-verde.png` | same |

Skip the 7- and 10-inch tablet, Chromebook and Android XR slots: the app is phone-only for now. `contact-sheet.png` in each folder is a review aid, never upload it.

## App content

**Policy → App content.** One card per declaration, in the order Play lists them. Answers are checked against the code at `35cd5c3` (2026-10-31); re-check after changes to `telemetry/`, `map/`, the manifest or `build.gradle.kts`.

### Privacy policy

- Privacy policy URL: `https://busu-cluj.app/privacy` (RO; `https://busu-cluj.app/en/privacy` is the English page). It already covers Android, Mapbox, PostHog, Sentry and the fixed-time Friday reminder.

### App access

- **All functionality is available without any access restrictions.** No login, no location needed (the map opens on Cluj-Napoca). From 1.3 the Busu+ features (widgets, the live lock screen notification, app icons) are in-app purchases, not a login, and everything is unlocked for everyone through 2027-03-08.

### Ads

- **No, my app does not contain ads.**

### Content rating

**Start questionnaire**

| Question | Answer |
|---|---|
| Email address | `mihai@busu-cluj.app` |
| Category | **All Other App Types** (not a game, not social, not entertainment) |
| Violence, sexuality, language, controlled substances, crude humor, fear | No to every question |
| Gambling (real or simulated) | No |
| Users interact or exchange content (chat, UGC, sharing) | No |
| Shares the user's current location with other users | No |
| Lets users purchase digital goods | **Yes for 1.3**: Busu+ through Play Billing. Tickets still hand off to the SMS app (7479) or the 24pay app |
| Unrestricted internet access (web browser or search engine) | No |
| Promotes or sells age-restricted products (alcohol, tobacco, …) | No |

Expected result: PEGI 3, IARC 3+, ESRB Everyone, USK 0. **Submit**, then **Apply rating**.

### Target audience and content

| Question | Answer |
|---|---|
| Target age groups | **13–15**, **16–17** and **18 and over**. Nothing under 13, which keeps the app out of the Families policy |
| Could the store listing unintentionally appeal to children? | No |

### Data safety

See the dedicated section below.

### Advertising ID

- **Does your app use advertising ID? No.** The merged manifest has no `com.google.android.gms.permission.AD_ID` (checked in the debug build; `docs/compliance/permissions.json` matches) and no ad SDK is linked.

### Government apps

- **No.** Busu is not developed by or on behalf of a government. Covered in the listing by the "unofficial, not affiliated with CTP Cluj-Napoca" line.

### Financial features

- **My app doesn't provide any financial features.** No loans, banking or crypto. Busu+ is a Play Billing in-app purchase, which isn't a financial feature. Tickets are bought outside the app (SMS or 24pay).

### Health apps

- **My app doesn't provide any health features.** (This card is mandatory for every app.)

### News apps

- **No**, Busu is not a news app.

### Foreground service permissions (1.3)

- Type **special use**, for `live/LiveWatchService.kt` (subtype in the manifest): live arrivals for a station or bus the user chose to watch, in an ongoing notification for up to 30 minutes.
- For 1.3 the declaration and its video also cover the automatic start: opening a station starts the notification while "Lock screen" is on in Settings (on by default, BUSU-111). It ends from the notification, the bell, or after 30 minutes.

### Cards that should not appear

The manifest needs none of these, so Play shouldn't ask: full-screen intent, exact alarm (`setAndAllowWhileIdle` is inexact, no `SCHEDULE_EXACT_ALARM`), background location, photo and video permissions. If one shows up, a dependency added a permission: run `bun scripts/check-permissions.ts android` after `mise run android:build`.

Merged manifest (debug) permissions, as in `docs/compliance/permissions.json`: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` and `WAKE_LOCK` (from dependencies), `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION` (foreground only), `POST_NOTIFICATIONS`, `POST_PROMOTED_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `com.android.vending.BILLING` (RevenueCat), plus the app-internal `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.

## Data safety

**Policy → App content → Data safety.** Questions in Play's form order. Sources: PostHog (EU) for usage stats, Sentry (EU) for crashes and performance. Both start only after the user turns on "Share anonymous usage data" (`Telemetry.kt`: PostHog `optOut = true` and no Sentry init until then) and stop when it's turned off in Settings.

**For 1.3**, Busu+ adds RevenueCat (US, a processor under its DPA), which runs whatever the analytics choice (`plus/PlusStore.kt`). It gets an anonymous app user id and the Play purchase tokens to check what was bought. The tables below already include it.

### 1. Data collection and security

| Question | Answer | Why |
|---|---|---|
| Does your app collect or share any of the required user data types? | **Yes** | usage events, search queries, crash and performance reports, a random install id; from 1.3 purchase history and the RevenueCat app user id |
| Is all of the user data collected by your app encrypted in transit? | **Yes** | PostHog (`https://eu.i.posthog.com`), Sentry (`*.ingest.de.sentry.io`) and RevenueCat are HTTPS only |
| Which methods of account creation does your app support? | **My app does not allow users to create an account** | no accounts at all |
| Data deletion | **OPEN QUESTION 1**, see below | |

### 2. Data types

Tick only these. Every other category (Location, Personal info, Health and fitness, Messages, Photos and videos, Audio, Files and docs, Calendar, Contacts, Web browsing) stays unticked, and so does Financial info except Purchase history from 1.3.

| Category | Data type | Ticked |
|---|---|---|
| Location | Approximate location | **no** (default, see OPEN QUESTION 2) |
| Location | Precise location | no. Used on the device for the map dot and nearby stops, never sent |
| Financial info | Purchase history | **yes, from 1.3** (Busu+ through RevenueCat) |
| App activity | App interactions | **yes** |
| App activity | In-app search history | **yes** |
| App activity | Installed apps, Other user-generated content, Other actions | no |
| App info and performance | Crash logs | **yes** |
| App info and performance | Diagnostics | **yes** |
| App info and performance | Other app performance data | no (Sentry traces are covered by Diagnostics) |
| Device or other IDs | Device or other IDs | **yes** |

### 3. Data usage and handling

Same three answers for every ticked type:

- **Is this data collected, shared, or both?** **Collected.** Not shared: PostHog and Sentry process it on my behalf, and Google doesn't count service providers as sharing.
- **Is this data processed ephemerally?** **No.** It's stored: usage stats up to 12 months, crash reports up to 90 days (privacy policy).
- **Is this data required for your app, or can users choose whether it's collected?** **Users can choose whether this data is collected.** The onboarding toggle and Settings → "Share anonymous usage data".

From 1.3, Purchase history and Device or other IDs are **Collected**, not shared (RevenueCat is a service provider), stored, and **required**: RevenueCat needs them to deliver what was bought, with or without the analytics toggle.

Purposes:

| Data type | Why is it collected? | Source in the code |
|---|---|---|
| App interactions | **Analytics** | `AnalyticsEvent.kt` (tabs, lines, stops, favourites, tickets, settings, What's New) and PostHog's app lifecycle events |
| In-app search history | **Analytics** | `search_line_selected` and `search_no_results` carry the typed `query` (`SearchScreen.kt`) |
| Crash logs | **App functionality**, **Analytics** | Sentry, Java and native (NDK) crashes, `Telemetry.report` errors |
| Diagnostics | **App functionality**, **Analytics** | Sentry performance traces (`tracesSampleRate` 0.2 in release) and device/OS/app version on every event |
| Device or other IDs | **App functionality**, **Analytics** | the random install ids: PostHog's anonymous distinct id and Sentry's installation id (`user.id` on the events), and from 1.3 RevenueCat's anonymous app user id. Declared even though iOS says "not collected": Google's definition includes app-scoped ids |
| Purchase history (1.3) | **App functionality**, **Analytics** | RevenueCat checks Busu+ purchases; with the analytics toggle on, `paywall_shown`, `purchase_completed` and the rest reach PostHog (`AnalyticsEvent.kt`) |

### 4. Preview

Check the preview matches: "No data shared with third parties", "Data is encrypted in transit", collected: App activity, App info and performance, Device or other IDs, and from 1.3 Financial info. **Save**.

### What the "location not collected" answer rests on

Google counts location inferred from the IP address as collection, so the answer holds only while all of this stays true:

| Claim | Checked |
|---|---|
| PostHog doesn't geolocate the IP | `PostHog.register("$geoip_disable", true)` in `Telemetry.kt`; the PostHog project (Busu Cluj, id 310607) also has `anonymize_ips: true` (discard client IP data) |
| Sentry doesn't store the IP | `isSendDefaultPii = false` in `Telemetry.kt`, so the SDK doesn't send `{{auto}}` as the IP. The project setting *Prevent storing of IP addresses* on `busu-android` isn't readable through the Sentry MCP; recent `busu-android` spans carry `user.id` and no `user.ip_address`. Turn the setting on by hand to be sure (Project Settings → Security & Privacy) |
| Mapbox telemetry is off | `MapTelemetryImpl(...).setUserTelemetryRequestState(false)` in `MapboxTransitMap.kt`, and the telemetry/geofencing opt-ins are filtered out of the attribution dialog. It runs when the map is first composed, not at app start, so the very first map load of a fresh install happens before it's applied |
| No other SDK sends location | merged manifest: no background location, no ad or location SDKs |

### Open questions (Mihai)

1. **Data deletion requests.** No account means no account-deletion URL. Play still asks whether users can request deletion of the collected data. Facts: the privacy policy already offers GDPR deletion by email to `mihai@busu-cluj.app`, but the app never shows the install id, so a request can't be matched to PostHog or Sentry data today. Options: answer **No** (data isn't linked to a person and is retention-limited), or **Yes, by email** (then the app has to show or send the install id, for example in the feedback email, and PostHog/Sentry deletion by id needs a runbook). Not decided.
2. **Mapbox and approximate location.** Default answer: **location not collected**. Mapbox still sees the IP, device details and the loaded map area to serve tiles, with telemetry off. Google's text doesn't say whether that counts, and I found no Mapbox Play Data safety guidance. The alternative is declaring "Approximate location · App functionality · collected, not shared, required". Not decided.
