# Busu Cluj: product context for copy

Facts to write from. When a fact here goes stale (a feature ships, Android goes live), update this file in the same PR.

## What it is

A free transit app for Cluj-Napoca: every bus, tram and trolleybus live on the map, arrivals at each stop, full timetables and favourite lines. It's on the App Store (since 2026-10-26) and Google Play (since 2026-11-24, package `com.mihaicrisan.busucluj`); check the latest `releases/*.yml` before claiming a feature is on both.

What a user can do today:
- See every vehicle in the city on the map, updated every few seconds, and tap one for its line and route.
- See what's coming to a stop, in how many minutes and how many stops away.
- Read a line's timetable for weekdays, Saturday and Sunday, with the next departure highlighted.
- See every stop on a line and the connections at each one.
- Star lines as favourites so they sit on top with minutes to the next departure.
- Search by line number.
- Open the SMS ticket (7479) or the 24pay app from a line.
- Vinerea Verde: public transport in Cluj is free on Fridays. Busu turns green all day (can be turned off) and can send a Friday-morning reminder.
- Dark mode, Romanian and English.

## Who writes

Mihai, alone, in Cluj. The maker speaks in the singular ("scrie-mi", "te anunț", "I"). He built Busu because the official app is hard to use, and says so plainly. He doesn't pretend to be a company.

## Audience

- **Cluj residents who ride the bus:** students, commuters, people without a car or leaving it home on Fridays. They know the official Tranzy app and its pain. They say "autobuzul", "linia 25", "stația", "orarul", "naveta", "cât mai am până vine".
- **Erasmus students and tourists** read the English. Plain English; explain local names on first use ("Vinerea Verde, Cluj's free-transport Fridays").

## Positioning

"Aplicația Tranzy pe care trebuia s-o primim" / the Tranzy app we should have got: the same official data, in an app you can actually use. Fast, native, opens straight on the map.

## Proof that exists

- Positions come from the official open data via Tranzy, updated every few seconds.
- Timetables come from ctpcj.ro.
- Live on the App Store since 2026-10-26 (ID 6826124052).
- Live on Google Play since 2026-11-24 (`com.mihaicrisan.busucluj`).
- No account, no ads, location stays on the phone; usage stats are anonymous, opt-in on the last onboarding page, and can be turned off in Settings.

There are no user counts, ratings or testimonials in the repo. Flag `[NEED: ...]` rather than writing "mii de clujeni" or a quote.

## Busu+ (ships with 1.3.0, not live yet)

The paid tier. Don't mention it on a public surface before 1.3.0 is out.

- **The promise:** free tells you when your bus comes; Busu+ shows you without opening the app.
- **The line** (Settings, What's New, store listings, landing; anywhere Busu+ is introduced without a picture):
  - RO: "Vezi în câte minute vine autobuzul, fără să deschizi Busu."
  - EN: "See how many minutes until your bus, without opening Busu."
- **What it is:** Home Screen widgets, the Lock Screen (widgets and following a bus to your stop), app icons. Check the release's `highlights` for what has shipped.
- **Stays free:** the live map, timetables, arrivals, favorites. Say so wherever Busu+ is sold, and never write as if the free app lost something.
- **Why it costs money:** one person, no ads, real servers. "Busu+ ține serverele pornite" is the closing argument, never the headline.
- **Prices** always come from the store on screen; in prose, "de la 4,17 lei pe lună" only while that is what the yearly plan works out to.
- **Avoid:** "știi când să pleci" and anything that implies exact times (see Claims to avoid); "premium", "pro", "upgrade".

## Claims to avoid

- **Exact arrivals.** Vehicle positions are real; arrival times are estimates (the app says "Orele de sosire sunt estimative"). "Vezi unde e autobuzul" is safe, "știi exact când vine" is not.
- **Affiliation.** Busu is independent and not affiliated with CTP Cluj-Napoca. Never imply it's official.
- **Platforms or features that haven't shipped.** Copy describes the build users can install.
- **Ticket sales.** Busu opens the official SMS and 24pay channels; nothing is paid in the app.
- **Superlatives** ("cea mai bună", "cea mai precisă") with nothing to back them.

## Glossary

One word per thing, in every surface.

| RO | EN | Notes |
|---|---|---|
| Busu (feminine: "Busu e gratuită") | Busu | "Busu Cluj" for the store name and the first mention on the landing |
| linia 25 | line 25 | |
| stație, stații | stop, stops | not "oprire" / "station" |
| autobuz, tramvai, troleibuz | bus, tram, trolleybus | "autobuz" alone is fine in casual copy |
| vehicul | vehicle | only when all three types matter |
| orar, Orare (tab) | timetable, Schedules (tab) | |
| ecranul liniei, ecranul stației | the line's sheet, the station's sheet | not "foaia" or "fișa"; better still, say what you do ("deschide o linie") |
| favorite, Adaugă la favorite | favorites, Add favorite | |
| sosiri | arrivals | |
| plecare, următoarea plecare | departure, next departure | |
| bilet, bilet prin SMS | ticket, SMS ticket | SMS to 7479; "24pay" stays lowercase |
| Vinerea Verde | Vinerea Verde | never translated; gloss it once in EN |
| reminder | reminder | never "memento" |
| live | live | |
| Setări → Trimite feedback | Settings → Send feedback | menu paths with "→" |
| atingi | tap | "apeși" for buttons and the star |
