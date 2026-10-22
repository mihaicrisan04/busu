# Flighty iOS — video reference frames

Captured 2026-09-25. Frames extracted with ffmpeg from public videos; phone region cropped where noted.
All colour values were sampled from compressed video (screen recordings re-encoded by YouTube, or a camera pointed at a phone in the Robles clips) — treat them as approximate.

## Sources

| id | URL | date | what | notes |
|---|---|---|---|---|
| ZK | https://www.youtube.com/watch?v=zkQBAimSVOI | 2026-02-07 | Phones with Peter — "How To View Aircraft Information In Flighty" | 1080p iPhone screen recording, light mode, AA 100 JFK→LHR. Best footage of the detail sheet being scrolled. |
| OO | https://www.youtube.com/watch?v=oO4GPalgIOU | 2026-02-07 | Phones with Peter — "How To Add A Seat Number" | same session as ZK; medium→large expansion while scrolling |
| NT | https://www.youtube.com/watch?v=8davOD7_PTY | 2026-02-07 | Phones with Peter — "How To Add Personal Notes" | scroll to the very bottom; Note editor stacked sheet |
| LA | https://www.youtube.com/watch?v=CiF6gPInBLQ | 2026-02 | Phones with Peter — "Turn On Live Activities" | ellipsis menu + submenu; "Offline" pill on map |
| SH | https://www.youtube.com/watch?v=gvaTxKJyjmw | 2026-02 | Phones with Peter — "Share Live Flight Status" | Share Flight stacked sheet |
| RH | https://www.youtube.com/watch?v=aBlfSSWLgvo | 2025-12-18 | Stephen Robles — "13 iPhone Apps…" (Flighty chapter 15:14–15:54) | 4K camera on a phone, light mode, iOS 26 build; WN 4755 TPA→LAS |
| RS | https://www.youtube.com/watch?v=Ztnq8sD14wg | 2026-09-19 | Stephen Robles — "18 Apps that Work with Siri AI" (Flighty chapter 2:08–2:44) | 4K camera on a phone, DARK MODE, iOS 26 Liquid Glass tab bar, expanded Live Activity |

Downloaded but not useful for the sheet (no app UI): flighty.com homepage MP4s (TikTok-style testimonial, Friends leaderboard, small feature loops), flighty.com/pro WebM (split-flap digit counter), Thrifty Traveler podcast w/ CEO (iKl8ey3C2yg, talking heads), Bytes Media / Review Radar / TWiz / HowToCado / Tinkr / Dani reviews (stock or old footage).
App Store preview video: not obtainable — the App Store web page no longer embeds the preview m3u8 in HTML.

Frame timing: ZK/OO/NT frames are 4 fps phone crops (514x1070), frame N ⇒ t = N/4 s. LA/SH are 1 fps, frame N ⇒ t = N−1 s. RH frames: t = 912 + (N−1)/2 s. RS frames: t = 126 + (N−1)/2 s.

## Frames

### Detents / opening
| file | source @ time | shows |
|---|---|---|
| list-sheet-my-flights-mid-detent.png | ZK @ 0:39.0 | My Flights list sheet at the medium detent over the globe map; "My Flights ⌄" title, share + avatar, search field, one flight row with big "23 DAYS" countdown. Map-style + weather buttons top-right on the map. |
| seq-open-detail-from-list-01.png | ZK @ 0:39.0–0:40.0 (5 frames, 4 fps) | Tapping the flight: detail sheet slides UP from the bottom as a new sheet over the list sheet and settles at the same medium detent (~0.5 s). Map untouched. |
| seq-open-detail-from-list-02.png | OO @ 0:28.5–0:29.25 | Same transition, second take. |
| detail-sheet-mid-detent.png | ZK @ 0:45.0 | Detail sheet resting at the medium detent (sheet top ≈ 41% down the screen): header, status band, JFK 18:25 block, LHR 06:20⁺¹ block, "Enable popular features:" heading, bottom toolbar. Map + its two buttons visible above. |
| detail-sheet-mid-detent-offline-pill.png | LA @ 1:33 | Same detent; "Offline ⓘ" pill floating at top-centre of the map. |
| detail-sheet-small-detent-light-01.png | RH @ 15:18 | A LOWER resting position (sheet top ≈ 65% down): header + "Departs in 18 days" + first departure time + toolbar only. Apple Maps attribution sits directly above the sheet edge. |
| detail-sheet-small-detent-light-02-maps-attribution.png | RH @ 15:19.5 | Same, clearer view of " Maps  Legal" hugging the sheet top (map inset tracks the detent). |
| app-launch-restores-detail-sheet.png | RH @ 15:17 | App launch zoom: Flighty restores straight into the map + detail sheet at the small detent. |
| seq-small-to-medium-detent-robles.png | RH @ 15:51–15:53 | Small → medium detent (frames 3–4 show medium with "Booking Code / Seat" tiles under the toolbar), then swipe to home. |
| detail-sheet-medium-detent-booking-seat-tiles.png | RH @ 15:52 | Medium detent, Southwest flight, "TPA 7:45 PM / LAS 9:50 PM", Booking Code (PASTE) + Seat tiles ghosted under the toolbar. |
| seq-expand-medium-to-large-12frames-4fps.png | OO @ 0:36.5–0:39.25 | Dragging content up at medium: sheet rises to large over ~3 frames (≈0.5–0.75 s), THEN the content starts scrolling under the pinned header. Toolbar stays put throughout. |
| seq-expand-mid-to-large-on-scroll.png | OO @ 0:37.25–0:38.25 | Tighter 5-frame cut of the same expansion. |
| detail-sheet-large-detent-top-01.png | ZK @ 0:48.0 | Large detent, scrolled to top (sheet top ≈ 9.5% down, black gap above). Header, tinted status band, times, "Enable popular features" promo card with "ACTIVATE ALERTS". |
| detail-sheet-large-detent-top-02.png | SH @ 0:39 | Same state, another session. |

### Header while scrolling
| file | source @ time | shows |
|---|---|---|
| detail-sheet-scrolled-header-pinned-01.png | ZK @ 0:53.75 | Scrolled deep: header still pinned, same height, same white as the sheet; "Arrival Forecast" title clipped directly under it — no divider, no shadow visible at 1080p. |
| detail-sheet-scrolled-bottom-report-issue.png | NT @ 0:39.5 | Scrolled to the very end: "My History on This Route", Updates (PRO), Notes, "Report Data Issue"; header still pinned; toolbar still visible over empty white. |
| sheet-scroll-sequence-header-pinned-4fps.png | ZK @ 0:51.5–0:55.75 (18 frames) | Continuous scroll from "Booking Code" past Live Activities → Arrival Forecast → Where's My Plane → Detailed Timetable. Header identical in every frame; status band gone. |
| zoom-header-unscrolled-3x.png | ZK @ 0:48.0 | 3x crop of header at scroll top. |
| zoom-header-scrolled-3x.png | ZK @ 0:53.75 | 3x crop of header when scrolled — compare: identical, content clipped beneath. |
| zoom-header-mid-detent-3x.png | ZK @ 0:45.0 | 3x crop of header at the medium detent (rounded sheet top). |

### Bottom toolbar
| file | source @ time | shows |
|---|---|---|
| zoom-toolbar-over-white-2x.png | ZK @ 0:53.75 | Left glass capsule (share, bell-slash, ellipsis) + right purple "✦ Get Pro" capsule. "Detailed Timetable" text visible/ghosted underneath. |
| detail-sheet-scrolled-toolbar-over-blue-card.png | ZK @ 0:52.25 | Toolbar passing over the blue "Where's My Plane?" card — the left capsule takes a blue tint (translucent glass). |
| zoom-toolbar-glass-over-content-sequence.png | ZK @ 0:52.0–0:52.5 | 3 stacked 2.5x crops of the toolbar as blue content scrolls beneath it. |
| zoom-toolbar-contrast-stretched-3-states.png | ZK @ 0:48 / 0:53.75 / 0:52.25 | Levels-stretched crops: toolbar over white, over "Detailed Timetable" text, over the blue card. Shows the capsule shape, icon set and tinting. |
| toolbar-ellipsis-menu.png | LA @ 1:01 | Ellipsis opens a native menu (glass, blurred backdrop): Get Pro, Share / Alternate Flights, Contact Airline ›, Open In Maps › / Live Activity (On) › / Move To Friends, Report Data Issue / Delete Flight (red). |
| toolbar-ellipsis-menu-live-activity-submenu.png | LA @ 1:04 | Live Activity submenu: Off / ✓ On. |

### Stacked sheets
| file | source @ time | shows |
|---|---|---|
| note-editor-stacked-sheet-01.png | NT @ 0:43.0 | "Note / Done" editor sheet rising over the detail sheet; parent dims to grey. |
| note-editor-stacked-sheet-02.png | NT @ 0:43.25 | Editor settled; parent sheet pushed back/shrunk behind it (standard stacked-sheet look). |
| share-flight-sheet-stacked.png | SH @ 1:08 | "Share Flight" sheet (card carousel with page dots, blue "Share Link" button — system blue, not the purple) over the dimmed detail sheet. |

### Dark mode (RS, Sep 2026, camera footage)
| file | source @ time | shows |
|---|---|---|
| dark-my-flights-list-glass-tabbar-01.png | RS @ 2:17.5 | Dark My Flights: satellite globe on top ~45%, near-black sheet below with "My Flights", share + avatar, flight row ("21 HOURS", UA 1205, TPA 8:19 AM green / SFO 10:58 AM red, "Departs On Time"). Floating Liquid Glass tab bar (My Flights · Friends · Passport) + separate round search button. |
| dark-my-flights-list-glass-tabbar-02.png | RS @ 2:19.5 | Same, different angle. |
| dark-live-activity-expanded-dynamic-island.png | RS @ 2:41.5 | Expanded Live Activity: "Gate Departure in 20h 47m" green, TPA 8:19 AM green + gate badge A8, SFO 10:58 AM red with struck 10:57 AM, "1m Late · Arrives in 26h 26m · Terminal 3", baggage badge. |

## Sampled colours (approximate, from video)
- Light sheet & header background: ≈ rgb(252,252,252) (reads as white; header is the same colour as the sheet).
- Status band ("Departs in 23 days…"): ≈ rgb(247,245,249) — a faint grey-lavender strip that scrolls away with the content.
- Cards: white with hairline light-grey borders on the same white page.
- Get Pro capsule / Pro accents: ≈ rgb(95,11,162) (#5F0BA2); "ACTIVATE ALERTS" button ≈ rgb(112,35,176).
- Left toolbar capsule over white: ≈ rgb(242,239,244); over the blue card: ≈ rgb(210,229,251) (i.e. tinted by what is behind it).
- Dark-mode sheet body (RS): ≈ rgb(16,15,23) (#100F17-ish, very dark blue-black, not an elevated grey). Dark tab-bar glass ≈ rgb(36,33,42). Camera footage — low confidence.
