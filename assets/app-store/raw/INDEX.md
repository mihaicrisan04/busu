# Busu Cluj — raw App Store screenshot library

Captured **2026-10-22, 14:59–15:21 Europe/Bucharest**, during live service. **90 untouched PNGs, all 1320×2868**, individually checked with `sips -g pixelWidth -g pixelHeight` and visually reviewed.

**Source:** supplied prebuilt Release simulator app from commit `6de2839`, installed from `/tmp/busu-shots-check/Build/Products/Release-iphonesimulator/Busu.app`. App version shown in Settings: **1.0.0 (1)**. Bundle: `com.mihaicrisan.busucluj`; production backend. No rebuild or app-code changes were needed.

**Device:** iPhone 17 Pro Max, iOS 26.5, UDID `C0DFAD77-EEFC-4471-8DD9-DC5D7F507665`. Every capture uses `xcrun simctl io <udid> screenshot --type=png <file>`. No crops, retouching, resizing, mock data, debug overlays, or macOS screenshots. Onboarding illustrations are the app’s shipped UI.

**Setup:** fresh install for each language; `pref.shareUsageData=false` written after each install and before first launch. The final defaults check returned `0`; privacy-off switches are visible in both languages. Status bar overridden to 9:41, Wi-Fi, full cellular bars and charged 100% battery. App languages/locales: `(ro)` / `ro_RO`, `(en)` / `en_US`. Light and dark use the simulator appearance setting.

**Locations:** the requested `46.7712,23.6236` seed is around Iulius Mall/Gheorgheni, so centre variants also use Piața Unirii / Mihai Viteazul (`46.7700,23.5900`, `46.7748,23.5906`, `46.7723,23.5918`). Additional RO map scenes use Mănăștur (`46.7580,23.5530`) and Mărăști (`46.7795,23.6200`). All vehicle positions, routes, timetables and arrival estimates are real app data. Favourites 24B, 25 and 35 were set through the UI. No backend mutations or purchases were performed.

| Locale | Light | Dark | Total |
|---|---:|---:|---:|
| RO | 37 | 7 | 44 |
| EN | 37 | 9 | 46 |

## Coverage and limitations

- Four fresh-install onboarding pages in both languages, including the location primer. Main screens include live maps, clusters, selected buses, opposite-direction fading, all three route-sheet detents, direction choices, ticket tiles, weekday/weekend timetables, stop rails, favourites, search, settings and Friday reminder explanations. Sora captures open the station directly from its map pin; Central captures drill into the station from a live route sheet.
- This Release build has **no duration-format setting**. Its floating actions are a toolbar (Next bus / direction / map / favourite), and direction information lives in the header; there is no separate direction-card screen. The News tab is hidden in the shipping app. These unavailable screens were not invented.
- Some Romanian Settings ticket labels remain English in the supplied build. Dense timetable rows can overlap after a direction change or a highlighted next departure; a connection chip also wraps into the next stop in one outbound rail capture. Affected files are marked **Reference** below. They remain raw evidence, not hero recommendations.
- Dark selected vehicle badges have the contrast limitation already documented in `docs/design.md`. Native sheet toolbars can cover the ticket tiles at the lowest detent; medium-detent shots show both tiles clearly.
- The overridden 9:41 status bar is for presentation; timetable highlighting and countdowns use the actual afternoon capture time. Map labels and vehicles may run behind the transparent status/tab bars, and long route names may truncate, as in the real UI.

## Top 10 hero candidates

| Pick | File | Why |
|---:|---|---|
| 1 | [ro/light/13-live-35-medium.png](ro/light/13-live-35-medium.png) | Detailed selected bus, faded opposite direction, tickets and map in one frame |
| 2 | [en/dark/09-live-9-low.png](en/dark/09-live-9-low.png) | Clear route arrows and selected live bus against the dark map |
| 3 | [ro/light/28-schedules-favourites.png](ro/light/28-schedules-favourites.png) | Three useful saved lines with large countdowns above all lines |
| 4 | [en/dark/07-schedules-favourites.png](en/dark/07-schedules-favourites.png) | Bold countdowns and purple line identities on a clean dark screen |
| 5 | [en/light/16-central-arrivals.png](en/light/16-central-arrivals.png) | Many real destinations with now, minutes and stops-away information |
| 6 | [ro/light/20-search-25.png](ro/light/20-search-25.png) | Distinctive line keypad with a useful set of matching route cards |
| 7 | [en/light/31-search-favourites.png](en/light/31-search-favourites.png) | Three favourite cards and the number keypad clearly explain the search flow |
| 8 | [ro/dark/07-line-25-saturday.png](ro/dark/07-line-25-saturday.png) | Readable weekend timetable with both SMS and 24pay ticket shortcuts |
| 9 | [en/light/24-line-25-stops-lower.png](en/light/24-line-25-stops-lower.png) | Long purple stop rail with connecting lines across central Cluj |
| 10 | [en/light/33-map-central-markers.png](en/light/33-map-central-markers.png) | Detailed bus badges, clusters and station pins show the live network |

## All captures

★ marks the ten hero candidates above. Other clean variants are useful alternatives; **Reference** marks visible limitations.

### RO · light

| File | Screen / feature | What is visible | Quality note |
|---|---|---|---|
| [ro/light/01-onboarding-welcome.png](ro/light/01-onboarding-welcome.png) | Onboarding — welcome | App identity and Romanian promise | Clean opening page |
| [ro/light/02-onboarding-live.png](ro/light/02-onboarding-live.png) | Onboarding — live map | Three transport modes, live tracking explanation | Clean feature illustration |
| [ro/light/03-onboarding-schedules.png](ro/light/03-onboarding-schedules.png) | Onboarding — schedules | Illustrated countdowns and favourites | Clean feature illustration |
| [ro/light/04-onboarding-location.png](ro/light/04-onboarding-location.png) | Onboarding — location primer | Location benefit and allow/later choices | Clean permission primer; no system alert |
| [ro/light/05-map-gheorgheni.png](ro/light/05-map-gheorgheni.png) | Live map — Gheorgheni | Live vehicles and clusters by Iulius Mall | Wide neighbourhood variant |
| [ro/light/06-map-centre-clusters.png](ro/light/06-map-centre-clusters.png) | Live map — city clusters | Central Cluj with clustered live vehicles | Wide overview |
| [ro/light/07-settings-overview.png](ro/light/07-settings-overview.png) | Settings — overview | Detailed pins, ticket shortcut, theme, privacy off | Some ticket labels remain English in shipping UI |
| [ro/light/08-vinerea-verde.png](ro/light/08-vinerea-verde.png) | Settings — Vinerea Verde | Free Friday rides, reminder explanation, on-device privacy note | Clean explanatory page |
| [ro/light/09-friday-location-explainer.png](ro/light/09-friday-location-explainer.png) | Vinerea Verde — location explanation sheet | On-device home learning and leave-home reminder benefit | Clean medium sheet |
| [ro/light/10-settings-privacy-about.png](ro/light/10-settings-privacy-about.png) | Settings — privacy and about | Privacy opt-out, support, version and attribution | Clean lower settings page |
| [ro/light/11-map-centre-wide.png](ro/light/11-map-centre-wide.png) | Live map — wide centre | Cluster markers across central Cluj | Overview variant |
| [ro/light/12-map-centre-detailed.png](ro/light/12-map-centre-detailed.png) | Live map — detailed markers | Individual vehicles and stop pins in central Cluj | Close map crop with one detailed 35 marker and a vehicle cluster |
| [ro/light/13-live-35-medium.png](ro/light/13-live-35-medium.png) | Live bus 35 — medium sheet | Selected bus, route direction, tickets, timetable | ★ Detailed selected bus, faded opposite direction, tickets and map in one frame |
| [ro/light/14-live-35-low.png](ro/light/14-live-35-low.png) | Live bus 35 — low sheet | Selected bus and opposite-direction vehicles with compact sheet | Compact route tracking variant |
| [ro/light/15-timetable-next-bus.png](ro/light/15-timetable-next-bus.png) | Timetable — next departure | Current departure highlighted in full-height timetable | Reference: highlighted 15:06 departure; minute 54 wraps into the next hour row |
| [ro/light/16-live-35-stops.png](ro/light/16-live-35-stops.png) | Route 35 — stop list | Stop timeline and connecting lines | Reference: remaining-stop rail is clean; timetable above has a wrapped minute |
| [ro/light/17-central-arrivals.png](ro/light/17-central-arrivals.png) | Stop arrivals — Central | Approaching buses with live countdowns and destinations | Dense real-time arrivals |
| [ro/light/18-central-arrivals-map.png](ro/light/18-central-arrivals-map.png) | Stop arrivals — map context | Central station with map context | Medium-sheet arrival variant |
| [ro/light/19-search-empty.png](ro/light/19-search-empty.png) | Search — empty query | Line cards and custom line-number keypad | Clean search entry state |
| [ro/light/20-search-25.png](ro/light/20-search-25.png) | Search — 25 | Line 25 matching cards and number keypad | ★ Distinctive line keypad with a useful set of matching route cards |
| [ro/light/21-line-25-tickets.png](ro/light/21-line-25-tickets.png) | Line 25 — full detail | Direction header, SMS and 24pay tickets, weekday timetable | Strong all-in-one line page |
| [ro/light/22-line-25-direction-menu.png](ro/light/22-line-25-direction-menu.png) | Line 25 — direction menu | Direction choices over ticket and timetable page | Native menu variant |
| [ro/light/23-line-25-return-direction.png](ro/light/23-line-25-return-direction.png) | Line 25 — return direction | Reversed direction with ticket actions | Reference: some minute glyphs overlap after the direction change |
| [ro/light/24-line-25-saturday.png](ro/light/24-line-25-saturday.png) | Line 25 — Saturday | Weekend service tab and timetable | Weekend schedule variant |
| [ro/light/25-line-25-stops-lower.png](ro/light/25-line-25-stops-lower.png) | Line 25 — full stop list, lower | Lower return-direction stop rail through centre and Mănăștur | Clean stop timeline; uppermost row is clipped under the header |
| [ro/light/26-line-25-stops-outbound-lower.png](ro/light/26-line-25-stops-outbound-lower.png) | Line 25 — outbound stops, lower | Stops toward Snagov Nord, with connecting lines | Reference: a wrapped +14 connection chip overlaps the next stop label |
| [ro/light/27-line-24b-tickets.png](ro/light/27-line-24b-tickets.png) | Line 24B — tickets and timetable | Favourite 24B, direction, SMS and 24pay | Additional popular bus line |
| [ro/light/28-schedules-favourites.png](ro/light/28-schedules-favourites.png) | Schedules — favourites | 24B, 25 and 35 favourites with next-departure countdowns; all lines | ★ Three useful saved lines with large countdowns above all lines |
| [ro/light/29-map-manastur.png](ro/light/29-map-manastur.png) | Live map — Mănăștur | Live transport around Mănăștur | Neighbourhood variety |
| [ro/light/30-map-marasti.png](ro/light/30-map-marasti.png) | Live map — Mărăști | Mărăști district with live vehicles and clusters | Neighbourhood variety |
| [ro/light/31-search-favourites.png](ro/light/31-search-favourites.png) | Search — favourites | 24B, 25 and 35 favourites over all lines and keypad | Favourites and search together |
| [ro/light/32-line-25-stops-outbound-upper.png](ro/light/32-line-25-stops-outbound-upper.png) | Line 25 — outbound stops, upper | Earlier stops toward Snagov Nord | Earlier outbound stops and late timetable; scrollbar visible |
| [ro/light/33-line-25-map-low.png](ro/light/33-line-25-map-low.png) | Line 25 — low map sheet | Full route and compact ticket sheet | Route overview |
| [ro/light/34-line-25-map-medium.png](ro/light/34-line-25-map-medium.png) | Line 25 — medium map sheet | Route overview with tickets and timetable | Medium detent |
| [ro/light/35-line-25-map-large.png](ro/light/35-line-25-map-large.png) | Line 25 — large map sheet | Expanded route direction, tickets and timetable | Large detent |
| [ro/light/36-sora-stop-from-map.png](ro/light/36-sora-stop-from-map.png) | Stop arrivals — Sora, direct map selection | Sora arrivals opened directly from its map pin | Medium sheet opened directly from the station pin; full network behind it |
| [ro/light/37-sora-stop-large.png](ro/light/37-sora-stop-large.png) | Stop arrivals — Sora, large sheet | Expanded live arrivals opened from map | Direct station selection |

### RO · dark

| File | Screen / feature | What is visible | Quality note |
|---|---|---|---|
| [ro/dark/01-live-35-low.png](ro/dark/01-live-35-low.png) | Live bus 35 — low sheet | Selected 35 toward Zorilor, detailed badges and faded opposite-direction bus | Dark live route; selected badge has the shipping contrast limitation |
| [ro/dark/02-live-35-large.png](ro/dark/02-live-35-large.png) | Live bus 35 — large sheet | Tickets and timetable in dark appearance | Dark sheet variant |
| [ro/dark/03-timetable-next-bus.png](ro/dark/03-timetable-next-bus.png) | Timetable — next departure | Current departure highlighted in dark timetable | Reference: minute 54 wraps into the next hour row |
| [ro/dark/04-line-25-stops.png](ro/dark/04-line-25-stops.png) | Line 25 — stop timeline | Dark stop list with connecting lines | Dark timeline variant |
| [ro/dark/05-schedules-favourites.png](ro/dark/05-schedules-favourites.png) | Schedules — favourites | Favourite lines and countdowns in dark appearance | Dark schedules hero |
| [ro/dark/06-map-centre.png](ro/dark/06-map-centre.png) | Live map — centre | Central Cluj live vehicles in dark appearance | Dark map overview |
| [ro/dark/07-line-25-saturday.png](ro/dark/07-line-25-saturday.png) | Line 25 — Saturday | Dark weekend timetable and ticket shortcuts | ★ Readable weekend timetable with both SMS and 24pay ticket shortcuts |

### EN · light

| File | Screen / feature | What is visible | Quality note |
|---|---|---|---|
| [en/light/01-onboarding-welcome.png](en/light/01-onboarding-welcome.png) | Onboarding — welcome | App identity and English promise | Clean opening page |
| [en/light/02-onboarding-live.png](en/light/02-onboarding-live.png) | Onboarding — live map | Three transport modes, live tracking explanation | Clean feature illustration |
| [en/light/03-onboarding-schedules.png](en/light/03-onboarding-schedules.png) | Onboarding — schedules | Illustrated countdowns and favourites | Clean feature illustration |
| [en/light/04-onboarding-location.png](en/light/04-onboarding-location.png) | Onboarding — location primer | Location benefit and allow/later choices | Clean permission primer; no system alert |
| [en/light/05-settings-overview.png](en/light/05-settings-overview.png) | Settings — overview | Detailed markers, tickets, theme, privacy off | Clean settings controls |
| [en/light/06-vinerea-verde.png](en/light/06-vinerea-verde.png) | Settings — Vinerea Verde | Free Friday rides and on-device location explanation | Clean explanatory page |
| [en/light/07-friday-location-explainer.png](en/light/07-friday-location-explainer.png) | Vinerea Verde — location explanation sheet | Leave-home reminder and on-device privacy explanation | Clean medium sheet |
| [en/light/08-settings-privacy-about.png](en/light/08-settings-privacy-about.png) | Settings — privacy and about | Privacy, support and app version | Lower settings rows |
| [en/light/09-map-centre.png](en/light/09-map-centre.png) | Live map — centre | Central Cluj vehicles and stop pins | Central map overview |
| [en/light/10-map-clusters.png](en/light/10-map-clusters.png) | Live map — wide clusters | Wider city network with grouped vehicle markers | Cluster overview variant |
| [en/light/11-map-centre-detailed.png](en/light/11-map-centre-detailed.png) | Live map — close centre crop | Piața Unirii and clustered vehicle numbers | Reference crop; detailed individual badges are better in 33-map-central-markers |
| [en/light/12-live-35-medium.png](en/light/12-live-35-medium.png) | Live bus 35 — medium sheet | Selected bus, direction, tickets, weekday timetable | Live route sheet |
| [en/light/13-live-35-low.png](en/light/13-live-35-low.png) | Live bus 35 — low sheet | Selected live bus, faded opposite direction, compact sheet | Live route tracking hero |
| [en/light/14-timetable-next-bus.png](en/light/14-timetable-next-bus.png) | Timetable — next departure | Highlighted next departure and floating button | Reference: dense timetable wrapping |
| [en/light/15-live-35-stops.png](en/light/15-live-35-stops.png) | Live 35 — remaining stops | Remaining stop timeline with connecting lines | Live stop-list variant |
| [en/light/16-central-arrivals.png](en/light/16-central-arrivals.png) | Stop arrivals — Central | Live arrivals, destinations and countdowns | ★ Many real destinations with now, minutes and stops-away information |
| [en/light/17-central-arrivals-map.png](en/light/17-central-arrivals-map.png) | Stop arrivals — map context | Medium arrivals sheet over live map | Arrivals with location context |
| [en/light/18-search-empty.png](en/light/18-search-empty.png) | Search — empty query | Line cards, favourites and number keypad | Search entry state |
| [en/light/19-search-25.png](en/light/19-search-25.png) | Search — 25 | Matching 25/25N/52 cards and keypad | Dial-a-line hero |
| [en/light/20-line-25-tickets.png](en/light/20-line-25-tickets.png) | Line 25 — full detail | Direction selector, SMS and 24pay tiles, timetable, floating toolbar | Strong line-page hero |
| [en/light/21-line-25-direction-menu.png](en/light/21-line-25-direction-menu.png) | Line 25 — direction menu | Native direction choices | Direction selector variant |
| [en/light/22-line-25-return-direction.png](en/light/22-line-25-return-direction.png) | Line 25 — return direction | Return direction, ticket shortcuts and weekday schedule | Reference: minute glyphs overlap after the direction change |
| [en/light/23-line-25-saturday.png](en/light/23-line-25-saturday.png) | Line 25 — Saturday | Weekend schedule with tickets and floating toolbar | Readable weekend timetable |
| [en/light/24-line-25-stops-lower.png](en/light/24-line-25-stops-lower.png) | Line 25 — full route stops, lower | Stop rail through centre and Mănăștur | ★ Long purple stop rail with connecting lines across central Cluj |
| [en/light/25-line-25-stops-upper.png](en/light/25-line-25-stops-upper.png) | Line 25 — full route stops, upper | Earlier route stops and connecting lines | Earlier return-direction stops and late timetable; scrollbar visible |
| [en/light/26-line-25-map-low.png](en/light/26-line-25-map-low.png) | Line 25 — low map sheet | Entire selected line on the map and compact ticket sheet | Route overview |
| [en/light/27-line-25-map-medium.png](en/light/27-line-25-map-medium.png) | Line 25 — medium map sheet | Route overview with tickets and timetable | Medium detent |
| [en/light/28-line-25-map-large.png](en/light/28-line-25-map-large.png) | Line 25 — large map sheet | Expanded ticket/timetable sheet | Large detent |
| [en/light/29-line-24b-tickets.png](en/light/29-line-24b-tickets.png) | Line 24B — tickets and timetable | 24B favourite, ticket shortcuts and weekday timetable | Popular line variant |
| [en/light/30-schedules-favourites.png](en/light/30-schedules-favourites.png) | Schedules — favourites | 35, 24B and 25 favourites plus all lines with countdowns | Daily-use hero |
| [en/light/31-search-favourites.png](en/light/31-search-favourites.png) | Search — favourite lines | 24B, 25 and 35 saved lines with keypad | ★ Three favourite cards and the number keypad clearly explain the search flow |
| [en/light/32-search-no-results.png](en/light/32-search-no-results.png) | Search — no results | No line matches 999, with keypad | Real empty-results state |
| [en/light/33-map-central-markers.png](en/light/33-map-central-markers.png) | Live map — detailed centre | Detailed vehicle badges in central Cluj | ★ Detailed bus badges, clusters and station pins show the live network |
| [en/light/34-live-9-medium.png](en/light/34-live-9-medium.png) | Live bus 9 — medium sheet | Detailed selected bus and route sheet | Additional popular route |
| [en/light/35-live-9-low.png](en/light/35-live-9-low.png) | Live bus 9 — low sheet | Detailed selected bus 9 with directional route arrows | Clean low sheet; no opposite-direction bus inside this crop |
| [en/light/36-sora-stop-from-map.png](en/light/36-sora-stop-from-map.png) | Stop arrivals — Sora, direct map selection | Sora arrivals opened directly from map | Medium sheet opened directly from the station pin; full network behind it |
| [en/light/37-sora-stop-large.png](en/light/37-sora-stop-large.png) | Stop arrivals — Sora, large sheet | Expanded Sora arrivals with countdowns | Direct station selection |

### EN · dark

| File | Screen / feature | What is visible | Quality note |
|---|---|---|---|
| [en/dark/01-map-clusters.png](en/dark/01-map-clusters.png) | Live map — city clusters | Dark city overview with live vehicle groups | Whole-city coverage |
| [en/dark/02-live-35-low.png](en/dark/02-live-35-low.png) | Live bus 35 — low sheet | Dark live map with compact route sheet | Dark route hero |
| [en/dark/03-live-35-large.png](en/dark/03-live-35-large.png) | Live bus 35 — large sheet | Tickets and full-height dark timetable | Dark ticket sheet |
| [en/dark/04-timetable-next-bus.png](en/dark/04-timetable-next-bus.png) | Timetable — next departure | Highlighted next departure in dark grid | Reference: inspect minute wrapping before marketing use |
| [en/dark/05-line-25-saturday.png](en/dark/05-line-25-saturday.png) | Line 25 — Saturday | Dark weekend schedule and ticket tiles | Dark timetable hero |
| [en/dark/06-line-25-stops-lower.png](en/dark/06-line-25-stops-lower.png) | Line 25 — full route stops, lower | Dark stop timeline and connecting routes | Dark stop-list variant |
| [en/dark/07-schedules-favourites.png](en/dark/07-schedules-favourites.png) | Schedules — favourites | Dark favourites and next-departure countdowns | ★ Bold countdowns and purple line identities on a clean dark screen |
| [en/dark/08-search-favourites.png](en/dark/08-search-favourites.png) | Search — favourite lines | Three saved lines above all lines and keypad | Dark favourites variant |
| [en/dark/09-live-9-low.png](en/dark/09-live-9-low.png) | Live bus 9 — low sheet | Dark map, detailed selected bus 9 and route arrows | ★ Clear route arrows and selected live bus against the dark map; selected badge contrast is limited in this build |
