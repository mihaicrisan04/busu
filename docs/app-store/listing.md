# App Store listing — Busu Cluj

Source of truth for everything typed into App Store Connect. Edit here first, then paste. `bun scripts/check-listings.ts` checks the length limits (also part of `mise run check`).

Primary language **Romanian**, plus **English (U.S.)**. Screenshots: `ro/01–07` for Romanian, `en/01–07` for English, uploaded in file order (01–03 show in search results).

## App information (shared)

| Field | Value |
|---|---|
| Bundle ID | `com.mihaicrisan.busucluj` |
| SKU | `busu-cluj` |
| Primary category | Navigation |
| Secondary category | Travel |
| Content rights | Contains third-party content: **yes**, and I have the rights (Tranzy open-data terms) |
| Age rating | answer every question **No / None** → 4+ (no web browser, no user-to-user messaging, no UGC, no ads, no gambling, no medical) |
| Price | Free, all territories (Busu+ in-app purchases from 1.3) |
| DSA | non-trader today; **trader** before Busu+ sells in the EU (phone verification stuck with Apple Support, case 103025483589, BUSU-56) |
| Commission | 15%, App Store Small Business Program since 2026-12-12 |
| Copyright | 2026 Mihai Crișan |

## Busu+ in-app purchases (1.3)

Ids are permanent (BUSU-16). RevenueCat entitlement `plus`, offering `default`. Each product needs a review screenshot and has to be attached to the 1.3 version on its first submission.

| Product | Type | Price |
|---|---|---|
| `com.mihaicrisan.busucluj.yearly` | auto-renewable, group "Busu" | 49.99 RON/year |
| `com.mihaicrisan.busucluj.monthly` | auto-renewable, group "Busu", same level | 9.99 RON/month |
| `com.mihaicrisan.busucluj.lifetime` | non-consumable | 249.99 RON |

Everyone has Busu+ free through 2027-03-08: it ends 2027-03-09, 00:00 Cluj (`Plus.shippingGiftEndsAt`), compiled into the build. The apps show the last day, 8 March.

## Romanian (primary)

<!-- listing:ro:name -->
```
Busu Cluj
```

<!-- listing:ro:subtitle -->
```
Autobuze și tramvaie, live
```

<!-- listing:ro:promo -->
```
Vezi unde e autobuzul tău chiar acum. Sosiri live în fiecare stație, orare complete și un reminder pentru Vinerea Verde. Gratuită, fără cont.
```

<!-- listing:ro:keywords -->
```
mersul,autobuz,tramvai,troleibuz,statie,orar,transport,public,harta,sosiri,bilet,napoca,naveta
```

<!-- listing:ro:description -->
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
• Vinerea Verde: vinerea, transportul în comun din Cluj e gratuit. Dacă vrei, îți trimit un reminder vineri dimineața să lași mașina acasă.
• Mod întunecat, în română și engleză.

FĂRĂ CONT, FĂRĂ RECLAME
Harta, sosirile, orarele și favoritele sunt gratuite. Busu nu-ți cere cont și nu are reclame. Locația ta rămâne pe telefon. Statisticile de utilizare sunt anonime și le poți opri oricând din Setări.

Busu e făcută de un singur om, din Cluj. Dacă ceva nu merge sau ai o idee, scrie-mi din Setări → Trimite feedback.

Aplicație independentă. Folosește date oficiale open-data prin platforma Tranzy. Nu este afiliată cu CTP Cluj-Napoca.

Busu+ e opțional: widgeturi, ecranul de blocare și iconițe noi, cu abonament lunar sau anual care se reînnoiește automat, ori cu o singură plată, pe viață.
Termeni: https://busu-cluj.app/terms
Licența Apple (EULA): https://www.apple.com/legal/internet-services/itunes/dev/stdeula/
Confidențialitate: https://busu-cluj.app/privacy
```

| URL | |
|---|---|
| Support | https://busu-cluj.app/help |
| Marketing | https://busu-cluj.app |
| Privacy policy | https://busu-cluj.app/privacy |

## English (U.S.)

<!-- listing:en:name -->
```
Busu Cluj
```

<!-- listing:en:subtitle -->
```
Live buses, trams & timetables
```

<!-- listing:en:promo -->
```
See where your bus is right now. Live arrivals at every stop, full timetables and a reminder for free-transport Fridays. Free, no account needed.
```

<!-- listing:en:keywords -->
```
bus,tram,trolleybus,transit,tracker,stop,arrivals,schedule,transport,public,map,ticket,napoca,ride
```

<!-- listing:en:description -->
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
• Vinerea Verde: on Fridays, public transport in Cluj is free. If you want, I'll remind you Friday morning to leave the car at home.
• Dark mode, in English and Romanian.

NO ACCOUNT, NO ADS
The map, arrivals, timetables and favorites are free. Busu needs no account and has no ads. Your location stays on your phone. Usage stats are anonymous and you can turn them off anytime in Settings.

Busu is made by one person, in Cluj. If something's off or you have an idea, write to me from Settings → Send feedback.

Independent app. Uses official open data via the Tranzy platform. Not affiliated with CTP Cluj-Napoca.

Busu+ is optional: widgets, the Lock Screen and new app icons, as a monthly or yearly subscription that renews automatically, or a one-time Lifetime purchase.
Terms: https://busu-cluj.app/en/terms
Apple Standard EULA: https://www.apple.com/legal/internet-services/itunes/dev/stdeula/
Privacy: https://busu-cluj.app/en/privacy
```

| URL | |
|---|---|
| Support | https://busu-cluj.app/en/help |
| Marketing | https://busu-cluj.app |
| Privacy policy | https://busu-cluj.app/en/privacy |

## App privacy (nutrition labels)

Tracking: **No** (no ad SDKs, no data broker sharing, no ATT prompt).

| Data type | Purpose | Linked to user | Tracking |
|---|---|---|---|
| Usage Data → Product Interaction | Analytics | No | No |
| Search History | Analytics | No | No |
| Diagnostics → Crash Data | App Functionality, Analytics | No | No |
| Diagnostics → Performance Data | App Functionality, Analytics | No | No |
| Diagnostics → Other Diagnostic Data | App Functionality, Analytics | No | No |

Everything else **not collected**: location (stays on device, GeoIP disabled, PostHog discards IPs), contact info, identifiers (the random install id isn't a device-level ID and can't be tied to a person), purchases, user content. Sources: PostHog (EU) with `personProfiles = .never`, no replay or screen views; Sentry with `sendDefaultPii = false`, traces on.

**For 1.3**, Busu+ adds two rows. RevenueCat (US, processor under its DPA) runs whatever the analytics choice and gets an anonymous app user id and the store receipts. A running Live Activity also sends that id to the Busu server (`liveActivities:start`), so Live Activity updates stop after the gift for non-buyers.

| Data type | Purpose | Linked to user | Tracking |
|---|---|---|---|
| Purchases → Purchase History | App Functionality, Analytics | No | No |
| Identifiers → User ID | App Functionality | No | No |

## App Review information

- Sign-in required: **No**
- Contact: Mihai Crișan · mihai@busu-cluj.app · phone (set in App Store Connect, kept out of git)

Notes:

```
Busu Cluj shows real-time public transport for Cluj-Napoca, Romania. Live vehicle data comes from the official Tranzy open-data platform (tranzy.ai), through which the transit agency CTP Cluj-Napoca publishes GTFS data for third-party developers; I use it under an API key issued to me and can provide the terms on request. Timetables come from the agency's public timetables at ctpcj.ro.

Testing from outside Romania: no account and no location permission are needed. The map opens on Cluj-Napoca with live vehicles, so the app works from anywhere. Tap a vehicle or a stop, or search a line number (e.g. 25 or 35).

Location: when-in-use only shows the user's position and nearby stops. The optional "Vinerea Verde" Friday reminder (Settings, off by default) reminds users that public transport in Cluj is free on Fridays (a city programme). It can additionally use Always location with visit monitoring to send the reminder when the user leaves home; this is requested only from an explanatory sheet, runs entirely on-device, and declining falls back to a fixed-time local notification. The app is fully functional without any location permission.

Tickets: the buttons on a line's page open the operator's official ticketing channels (SMS shortcode 7479 and the 24pay app). No payment happens in the app.

Analytics: anonymous usage stats (PostHog, EU) and crash reports (Sentry), not linked to identity, no tracking. Nothing is sent until the user makes a choice with the toggle on the last onboarding page; it can be changed anytime in Settings → Privacy.
```

Add for 1.3:

```
Busu+ (in-app purchases): widgets, Lock Screen widgets, Live Activities and alternate app icons. Yearly (49.99 RON) and monthly (9.99 RON) subscriptions and a one-time Lifetime purchase (249.99 RON). Every user gets Busu+ free through March 8, 2027 (it ends March 9, 00:00 Cluj time), a date compiled into the build and shown in the app, so during review everything is unlocked. The paywall is at Settings → Busu+ → See plans (while the gift runs), with Restore purchases and Manage subscription. The map, arrivals, timetables, favorites and search stay free.
```

## TestFlight test information

- Beta app description: same as the promotional text, per language
- Feedback email: mihai@busu-cluj.app
- Privacy policy URL: https://busu-cluj.app/privacy
- Sign-in required: No

## Version 1.0 release

- "What's New" isn't shown for a first version
- Release option: **Manually release this version**

## Version 1.1 release

- Release option: phased release over 7 days; manual or automatic release after approval is decided at submission
- What's New, TestFlight "What to Test" and the Play notes come from `releases/1.1.0.yml`: `mise run release:notes 1.1.0 appstore ro` (or `play`, `testflight`, `en`)
