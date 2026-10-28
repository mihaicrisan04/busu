# App Store listing — Busu Cluj 1.0

Source of truth for everything typed into App Store Connect. Edit here first, then paste. `bun assets/app-store/check-listing.ts` checks the length limits.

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
| Price | Free, all territories |
| DSA | non-trader |
| Copyright | 2026 Mihai Crișan |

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
• Bilet prin SMS sau 24pay: deschizi SMS-ul de bilet sau aplicația 24pay direct din foaia liniei.
• Vinerea Verde: vinerea, transportul în comun din Cluj e gratuit. Dacă vrei, îți trimit un reminder vineri dimineața să lași mașina acasă.
• Mod întunecat, în română și engleză.

FĂRĂ CONT, FĂRĂ RECLAME
Busu e gratuită, nu-ți cere cont și nu are reclame. Locația ta rămâne pe telefon. Statisticile de utilizare sunt anonime și le poți opri oricând din Setări.

Busu e făcută de un singur om, din Cluj. Dacă ceva nu merge sau ai o idee, scrie-mi din Setări → Trimite feedback.

Aplicație independentă. Folosește date oficiale open-data prin platforma Tranzy. Nu este afiliată cu CTP Cluj-Napoca.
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
Busu is free, needs no account and has no ads. Your location stays on your phone. Usage stats are anonymous and you can turn them off anytime in Settings.

Busu is made by one person, in Cluj. If something's off or you have an idea, write to me from Settings → Send feedback.

Independent app. Uses official open data via the Tranzy platform. Not affiliated with CTP Cluj-Napoca.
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

## App Review information

- Sign-in required: **No**
- Contact: Mihai Crișan · mihai@busu-cluj.app · phone (fill in)

Notes:

```
Busu Cluj shows real-time public transport for Cluj-Napoca, Romania. Live vehicle data comes from the official Tranzy open-data platform (tranzy.ai), through which the transit agency CTP Cluj-Napoca publishes GTFS data for third-party developers; I use it under an API key issued to me and can provide the terms on request. Timetables come from the agency's public timetables at ctpcj.ro.

Testing from outside Romania: no account and no location permission are needed. The map opens on Cluj-Napoca with live vehicles, so the app works from anywhere. Tap a vehicle or a stop, or search a line number (e.g. 25 or 35).

Location: when-in-use only shows the user's position and nearby stops. The optional "Vinerea Verde" Friday reminder (Settings, off by default) reminds users that public transport in Cluj is free on Fridays (a city programme). It can additionally use Always location with visit monitoring to send the reminder when the user leaves home; this is requested only from an explanatory sheet, runs entirely on-device, and declining falls back to a fixed-time local notification. The app is fully functional without any location permission.

Tickets: the buttons on a line's page open the operator's official ticketing channels (SMS shortcode 7479 and the 24pay app). No payment happens in the app.

Analytics: anonymous usage stats (PostHog, EU) and crash reports (Sentry), not linked to identity, no tracking. Nothing is sent until the user makes a choice with the toggle on the last onboarding page; it can be changed anytime in Settings → Privacy.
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
- What's New, RO:

```text
- Apasă pe butonul de localizare și harta te duce direct pe strada ta. Autobuzele din jur apar separat, nu grupate.
- Stațiile sunt mai mari și mai ușor de atins.
- Steaua de favorite stă acum lângă orar.
- Poți alege limba aplicației din Setări.
- Ecrane clare când n-ai ce vedea: nu vine niciun autobuz, linia n-are orar, autobuzele dorm noaptea („primul pleacă la 05:12”) sau n-ai conexiune.
- Când o linie nu circulă într-o zi, îți spun în ce zile circulă.
- Vinerea îți amintesc că transportul public din Cluj e gratuit (Vinerea Verde).
- Orarele stau aliniate, chiar și la orele aglomerate.
- Setările sunt acum complet în română.
```

- What's New, EN:

```text
- Tap the location button and the map zooms right to your street. Buses near you show up one by one instead of in bubbles.
- Stops are bigger and easier to tap.
- The favourite star now sits next to the timetable.
- Pick the app language in Settings.
- Clear screens when there's nothing to show: no buses coming, no timetable, buses asleep at night ("the first one leaves at 05:12"), or no connection.
- When a line doesn't run on a given day, Busu tells you which days it does.
- On Fridays, a quick reminder that public transport in Cluj is free (Vinerea Verde).
- Timetables line up neatly, even in the busiest hours.
```
