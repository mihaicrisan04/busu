<a href="https://busu-cluj.app/en">
  <picture>
    <source media="(max-width: 1279px)" srcset="docs/images/readme/en/hero-s.svg">
    <img align="right" width="100%" src="docs/images/readme/en/hero.svg" alt="Every bus in Cluj, live. A bus line starts here and runs down the page.">
  </picture>
</a>

<picture>
  <source media="(max-width: 543px)" srcset="docs/images/readme/en/line-start-s.svg">
  <source media="(max-width: 1279px)" srcset="docs/images/readme/en/line-start-m.svg">
  <img align="left" src="docs/images/readme/en/line-start.svg" alt="">
</picture>
<br clear="right">

# Busu Cluj

See every bus, tram and trolleybus in Cluj-Napoca live on the map, what’s coming to your stop, and every timetable. Native on iPhone and Android, free, with no account and no ads.

[Website](https://busu-cluj.app/en) · [What’s new](https://busu-cluj.app/en/changelog) · [Help](https://busu-cluj.app/en/help) · [Română](README.ro.md)

<picture>
  <source media="(max-width: 1279px)" srcset="docs/images/readme/joint-s.svg">
  <img align="right" width="100%" src="docs/images/readme/joint.svg" alt="">
</picture>

<picture>
  <source media="(max-width: 543px)" srcset="docs/images/readme/en/line-board-s.svg">
  <source media="(max-width: 1279px)" srcset="docs/images/readme/en/line-board-m.svg">
  <img align="left" src="docs/images/readme/en/line-board.svg" alt="">
</picture>
<br clear="right">

## Get on

[App Store](https://apps.apple.com/app/id6826124052), iOS 18 or newer

[Google Play](https://play.google.com/store/apps/details?id=com.mihaicrisan.busucluj), Android 8 or newer

[Timetables](https://busu-cluj.app/en/timetables), in any browser

<picture>
  <source media="(max-width: 1279px)" srcset="docs/images/readme/joint-s.svg">
  <img align="right" width="100%" src="docs/images/readme/joint.svg" alt="">
</picture>

<picture>
  <source media="(max-width: 543px)" srcset="docs/images/readme/en/line-map-s.svg">
  <source media="(max-width: 1279px)" srcset="docs/images/readme/en/line-map-m.svg">
  <img align="left" src="docs/images/readme/en/line-map.svg" alt="">
</picture>
<br clear="right">

## Live map

Real positions, updated every few seconds. Tap a bus to see its route, or a stop to see what’s coming, in how many minutes and how many stops away. Arrival times are estimates.

<a href="https://busu-cluj.app/en">
  <picture>
    <source media="(max-width: 1279px)" srcset="docs/images/readme/en/map-s.svg">
    <img align="right" width="100%" src="docs/images/readme/en/map.svg" alt="See where your bus is. Busu’s map on an iPhone, with buses all over the center of Cluj.">
  </picture>
</a>

<picture>
  <source media="(max-width: 543px)" srcset="docs/images/readme/en/line-timetable-s.svg">
  <source media="(max-width: 1279px)" srcset="docs/images/readme/en/line-timetable-m.svg">
  <img align="left" src="docs/images/readme/en/line-timetable.svg" alt="">
</picture>
<br clear="right">

## Full timetables

Weekdays, Saturday and Sunday, with the next departure highlighted. Star the lines you ride and they stay on top.

<a href="https://busu-cluj.app/en/timetables">
  <picture>
    <source media="(max-width: 1279px)" srcset="docs/images/readme/en/timetable-s.svg">
    <img align="right" width="100%" src="docs/images/readme/en/timetable.svg" alt="Every departure, all week. The timetable of line 25 on an iPhone.">
  </picture>
</a>

<picture>
  <source media="(max-width: 543px)" srcset="docs/images/readme/en/line-friday-s.svg">
  <source media="(max-width: 1279px)" srcset="docs/images/readme/en/line-friday-m.svg">
  <img align="left" src="docs/images/readme/en/line-friday.svg" alt="">
</picture>
<br clear="right">

## Vinerea Verde

Public transport in Cluj is free on Fridays, so Busu turns green for the day. If you want, it reminds you in the morning to leave the car at home.

<a href="https://busu-cluj.app/en">
  <picture>
    <source media="(max-width: 1279px)" srcset="docs/images/readme/en/friday-s.svg">
    <img align="right" width="100%" src="docs/images/readme/en/friday.svg" alt="Fridays are free. Tram 102 on the map, all in green.">
  </picture>
</a>

<picture>
  <source media="(max-width: 543px)" srcset="docs/images/readme/en/line-more-s.svg">
  <source media="(max-width: 1279px)" srcset="docs/images/readme/en/line-more-m.svg">
  <img align="left" src="docs/images/readme/en/line-more.svg" alt="">
</picture>
<br clear="right">

## Also on this line

- **Stop by stop.** Open a line and watch the bus move down its list of stops.
- **Traffic.** Turn it on from the map button.
- **Quick search.** Type the line number and you’re there.
- **Tickets.** Open the SMS ticket or the 24pay app right from a line.
- **Busu+.** Optional and paid: widgets, your bus on the Lock Screen and new app icons. The map, arrivals, timetables and favorites stay free.

<picture>
  <source media="(max-width: 1279px)" srcset="docs/images/readme/joint-s.svg">
  <img align="right" width="100%" src="docs/images/readme/joint.svg" alt="">
</picture>

<picture>
  <source media="(max-width: 543px)" srcset="docs/images/readme/en/line-build-s.svg">
  <source media="(max-width: 1279px)" srcset="docs/images/readme/en/line-build-m.svg">
  <img align="left" src="docs/images/readme/en/line-build.svg" alt="">
</picture>
<br clear="right">

## Build it

```bash
mise install            # bun, Node, JDK 21, Swift tools
bun install
bun dev                 # website and dev backend
mise run ios:build      # iPhone app, for the simulator
mise run android:build  # Android app, debug APK
```

- [`apps/ios`](apps/ios): SwiftUI
- [`apps/android`](apps/android): Kotlin and Jetpack Compose
- [`apps/landing`](apps/landing): the website and timetables, in Astro
- [`apps/composer`](apps/composer): store screenshots, social posts and the pictures on this page
- [`packages/backend`](packages/backend): Convex, self-hosted from [`infra`](infra)
- [`packages/history`](packages/history): past arrivals, in DuckDB

[`AGENTS.md`](AGENTS.md) has the rules for each area and how to check a change.

<picture>
  <source media="(max-width: 1279px)" srcset="docs/images/readme/joint-s.svg">
  <img align="right" width="100%" src="docs/images/readme/joint.svg" alt="">
</picture>

<picture>
  <source media="(max-width: 543px)" srcset="docs/images/readme/en/line-end-s.svg">
  <source media="(max-width: 1279px)" srcset="docs/images/readme/en/line-end-m.svg">
  <img align="left" src="docs/images/readme/en/line-end.svg" alt="">
</picture>
<br clear="right">

## Last stop

[Report a bug or share an idea](https://github.com/mihaicrisan04/busu/issues). I don’t take code from others yet, and [CONTRIBUTING.md](CONTRIBUTING.md) says why.

Vehicle positions are open data from [Tranzy](https://tranzy.ai), timetables come from [CTP Cluj-Napoca](https://ctpcj.ro). Busu is independent and not affiliated with either.

[AGPL-3.0](LICENSE), with extra permissions for app stores and closed SDKs. The name, logo and transit data aren’t included: see [NOTICE.md](NOTICE.md).

Made by one person, in Cluj.

<br clear="all">
