# Timetables on busu-cluj.app (`/orar/`)

> **Status:** phase 1 shipped (#98); stop pages, OG images and live hints are BUSU-19, the Search Console check BUSU-20 · **Archived:** 2026-10-29 (last updated 2026-10-28)

Worktree: `~/.t3/worktrees/busu-cluj/landing-timetables`, branch `mihai/landing-timetables`.

## Decisions (Mihai, 2026-10-28)

- Freshness: static generation plus a **weekly automated deploy** (a GitHub
  Action on Monday after the scrape). This is the first automated landing deploy.
- Timetable pages **follow the phone's dark mode** (`prefers-color-scheme`).
  The rest of the landing page stays light for now.
- Phase 2 scope: **stop pages** and the **route mini-map (SVG)**. These follow
  right after v1. The live strip and PWA are parked.
- Licensing: publish with a "neoficial" note and a link to the official ctpcj
  page on every line, with no CTP logo.

## Progress (2026-10-28)

Phase 1 is built in the worktree and not yet committed:

- `apps/landing/src/lib/transit.ts` is the build-time loader, using the Convex
  HTTP API with no new dependency. `service-day.ts` holds the timezone and
  service-day rules shared with the browser, and `timetable-client.ts` holds
  the clock and recent lines. Tests are in `transit.test.ts` (`bun run test`,
  vitest).
- `src/components/timetables/*`: layout, badge, grid, stop rail, line page and
  index. Pages are `src/pages/orar/` and `src/pages/en/timetables/`, styles are
  in `src/styles/timetables.css`, and dark neutrals were added to `@theme`.
- `@astrojs/sitemap`, `public/robots.txt` and `src/pages/404.astro` are in
  place. There is an "Orare" link in the landing footer and a help-page
  mention (RO and EN).
- Deploys use `landing-deploy.yml` from #96, which deploys `main` on every
  landing merge. This PR adds its weekly Monday 05:00 UTC run, so new CTP
  timetables go live without a merge. CI builds the landing with the public
  prod Convex URL.
- Verified: 108 lines × 2 locales build in about 3 s, and line HTML is about
  7 KB gzipped with about 2.7 KB of JS. Lighthouse mobile scores 100 in all
  four categories on `/orar/`, `/orar/25/`, `/orar/101/` and
  `/en/timetables/m21/`. Night line ordering, deep links (`?dir=1&day=s`),
  search ("marasti", "florest", "24") and both themes were checked in WebKit
  at 390 px.

Design (2026-10-28, after two review rounds with Mihai): the pages follow the
app's Orare tab and StopsView, trimmed to what the CTP page answers.

- Header is the coloured numeral and the two terminals only, then a day
  switch.
- Departures are laid out like CTP's page: one column of full times per
  terminal ("Din X" | "Din Y", pinned while scrolling). This replaced the
  hour/minute grid because first-time visitors shouldn't have to combine an
  hour and a minute.
- Today's lists open at "now", with earlier departures folded behind one
  row. Each column's next departure is a tinted row with its time in the
  line colour and "în N min" at the edge. A firmer divider marks each new
  hour.
- The stop rail shows the route from the first terminal.
- Removed: the next-departure card, the meta line, the direction switch, the
  floating ⇅/Următorul bar, prose summaries and all animation.
- Stop dots copy StopsView: 22px white, 4px mode ring, small shadow and the
  lit rim from `DotStyle.applyLitRim`.
- Off Apple, the font is Nunito, self-hosted and matching Android.
- Lighthouse mobile is 100 in all four categories with CLS 0. A line page is
  about 6.7 KB of gzipped HTML plus about 2.3 KB of JS.

Route map (2026-10-28, Mihai picked a static map on Mapbox):

- Each line page ends with a map of the route. The base map is fetched at
  build time from Mapbox's static images API (light-v11/dark-v11, 400×260
  @2x), converted to WebP by sharp, cached in
  `node_modules/.cache/busu-maps` and copied into `dist/maps` by
  `integrations/route-maps.ts`.
- The route and the app-style stop markers are an SVG overlay in the same
  Web Mercator frame (`lib/route-map.ts`).
- 214 maps take about 3 MB, roughly 14 KB each. The image is lazy-loaded,
  there's no map script, and the token never reaches the browser.
- Needs `MAPBOX_TOKEN` (a pk token) in the Vercel project env; without it the
  build skips the map.
- The route section has its own "Din X | Din Y" switch, because the two
  directions often take different streets (line 25 returns through
  Gheorgheni). Both routes share one map frame and one image, so switching
  only swaps the SVG route and the stop list. Lines with a single Tranzy trip
  (A1) show no switch.

Deviations from the plan below:

- Only the 108 lines with a published timetable get pages. The other 62
  (school TE*, M7x, 88x and others) are left out rather than shipped as thin
  pages.
- Per-line OG images and live "în X min" hints on index rows are deferred.
  Both need extra build or payload work.
- The bus purple misses 4.5:1 with white small text, so small filled pills on
  bus lines use the trolleybus purple in light mode. Badges stay in the mode
  colour at 19 px bold, which counts as large text.

## Goal

Publish every CTP Cluj line's timetable on busu-cluj.app as fast, mobile-first,
server-rendered pages. Two outcomes:

1. **Search.** Rank right after ctpcj.ro for queries like "orar 25 cluj",
   "orar linia 35", "mersul autobuzelor cluj" and "orar M21 florești".
2. **Funnel.** Someone checking a timetable on their phone discovers the
   live app ("vezi live unde e troleibuzul 25").

## Why we can win the search

The official pages at `ctpcj.ro/index.php/ro/orare-linii/linii-urbane/linia-25` are weak:

- Times are fetched client-side from `orare/csv/orar_{CODE}_{lv|s|d}.csv` by
  `orar_linia(...)` JS. A crawler has to execute JS to see any departure.
- The stop list is a **PNG image** (`/orare/png/img_25_lv_inbound.png`): there is no
  stop text to index, it isn't accessible, and it's unreadable on a phone.
- Generic `<title>` ("CTP Cluj-Napoca - Linia 25"), a description of
  "Str. Bucium - Str. Unirii...", a desktop Joomla layout and a heavy page.
- No "next departure"; nothing tells you what is relevant right now.

Ours: every departure and every stop as plain HTML, per-line titles and
descriptions, under 50 KB per page, instant on 4G, both languages. Moovit is
the other competitor. It has strong domain authority but generic, app-pushing
pages. We beat it on speed and local relevance, not on authority.

## Data (already in Convex, no backend change)

| Need | Source |
|---|---|
| Line list, mode (`routeType`), long name | `queries.routes` |
| Timetables per day (lv/s/d), both terminals, valid-from | `queries.daySchedules({serviceDay})` × 3 |
| Ordered stops per direction (+ coords) | `queries.routeBundle({routeId, tripId, includeShapes:false})` once per direction |
| Shapes (phase 2 mini-map) | `routeBundle` with shapes |

The landing page already has `PUBLIC_CONVEX_URL` (waitlist). The build reads
these **public** queries through `ConvexHttpClient`, which is read-only. That is
roughly 3 + 2×~75 queries per build, throttled to about 4 at a time to spare the
self-hosted box.

Data facts to handle:

- **Source typos.** CTP CSVs contain out-of-order times. Line 25 L–V from Snagov
  has `…19:50, 18:58, 20:06…` and Sunday has `…21:56, 21:08, 22:20…` (almost
  certainly 19:58 / 22:08). Sort per terminal and log each inversion as a
  build warning. Never "correct" a value silently.
- **Diacritics.** CSV terminal names have none ("Clabucet"); Tranzy stop names
  do. This is covered by the direction mapping below.
- **Direction mapping (matches iOS).** Direction 0 runs in→out and uses
  `inDepartures`; direction 1 runs out→in and uses `outDepartures`. When one
  side is empty, fall back to the other (single-direction lines). Source:
  `RouteScheduleSummary.departures(directionId:)` and
  `RouteSheet.directionEndpoints`. Terminal labels come from the direction's
  first and last stop (Tranzy names, with diacritics). The CSV names are the
  fallback.
- Lines with no weekend file: hide the absent day tabs and say "Nu circulă
  sâmbăta" instead of showing an empty grid.
- Lines with no timetable at all (some specials): the page still renders, with
  stops plus "CTP nu publică orar pentru această linie" and a link to ctpcj.
- Public holidays run the Sunday timetable. Reuse the day-off rule from
  `mihai/timetable-day-off` if it has landed; otherwise keep that rule out of v1
  and note it.

## Rendering & freshness

**Chosen: static generation (Astro SSG) plus a scheduled rebuild.**

- `getStaticPaths` builds every line page in RO and EN at build time. The
  output is pure HTML/CSS on Vercel's CDN with no runtime dependency on
  Convex. If the backend is down, the timetables still serve.
- Timetables change seasonally (the last change was 26.10.2026). The
  `sync-schedules` cron scrapes on Monday at 04:00 UTC. A GitHub Actions cron
  on Monday at 05:00 UTC, plus `workflow_dispatch`, runs the landing build and
  deploys it.
- The build **fails closed**. If Convex returns 0 lines or fewer than 80% of
  the last build's count, the build fails and the previous deploy stays live.

Alternatives:

- *SSR/ISR on Vercel* (`@astrojs/vercel`, ISR expiration 24 h). Fresher with
  no deploy automation, but it adds a runtime dependency on Convex and an
  adapter, and gives up the pure-static setup. Keep it in reserve if weekly
  turns out too stale.
- *Scrape ctpcj.ro directly at build time* (reuse `ctp/lib.ts`). This decouples
  the site from Convex but loses stops and shapes. Rejected.

## URLs & SEO

- RO is canonical and default: `/orar/` and `/orar/25/`, `/orar/m21/`, `/orar/24b/`
  (lowercased short name). EN: `/en/timetables/` and `/en/timetables/25/`. Pages
  carry `hreflang` pairs through `Base.astro` `path`/`altPath`.
- Title: `Orar linia 25 Cluj · Disp. Clăbucet – Snagov Nord | Busu`.
- Description is generated per line: mode, terminals, first and last departure,
  and the day types that run. Example: "Orarul troleibuzului 25 din Cluj-Napoca:
  plecări Luni–Vineri, Sâmbătă și Duminică din Disp. Clăbucet (05:03–22:42) și
  Snagov Nord. 17 stații."
- One `<h1>` per page. Departures go in semantic markup (`<table>` per day and
  direction, or `<ol>` of `<time>`). All 6 grids (3 days × 2 directions) are in
  the HTML; CSS and JS only toggle visibility, so crawlers see everything.
- Stops are real text with internal links (phase 2 stop pages make them link
  targets).
- JSON-LD: `BreadcrumbList` on line pages, `ItemList` of lines on the index.
  Don't add `FAQPage`, since Google restricted those rich results.
- `@astrojs/sitemap` + a new `public/robots.txt` (none exists today). Also add a
  `404.astro` (none exists) that links to `/orar/`. Link to
  `/orar/` from the landing nav, footer, help page and the app's What's New.
- Unique OG image per line, generated at build: the line badge and terminals
  in brand style. These are the cards that show up in WhatsApp and Facebook
  shares.
- **Mihai:** verify the domain in Google Search Console and submit the sitemap.
- Content-quality guard: 70+ near-identical pages can be judged thin. Every page
  carries unique data (times, stops, terminals) and a short generated summary
  ("Primul troleibuz pleacă la 05:03, ultimul la 22:42. În orele de vârf vine la
  ~5 minute.") computed from the data.

## UI/UX (mobile-first)

The mockup was rendered in the planning thread, built from line 25's real data.
Design contract: `docs/design.md`, plus web tokens in `apps/landing/src/styles/global.css`.

**Line page, top to bottom**

1. Compact top bar: logo, `/orar/` link and RO·EN switch.
2. Breadcrumb `Orare › Linia 25`.
3. Header: big mode-purple badge (radius 14, bold rounded), mode label,
   terminals as `<h1>`, long name.
4. **Next departure card** (JS only): `19:10` large, an `în 5 min` pill and
   "Apoi: 19:17 · 19:24 · 19:31". The time rolls over each minute and the
   numbers transition rather than blink. After the last departure it shows
   "Următorul: mâine 05:03". It is hidden without JS, so nothing is ever wrong
   on the page.
5. **Sticky controls**: a direction segment ("Din Disp. Clăbucet" | "Din
   Snagov Nord") and day segments (Luni–Vineri | Sâmbătă | Duminică). The day
   defaults to today in Europe/Bucharest time. Controls stay reachable while
   the long grid scrolls. State lives in the URL (`?zi=s&din=snagov-nord`) so a
   shared link opens the same view.
6. **Timetable grid**, a web port of iOS `TimetableView`: hour column on mist,
   minutes in fixed-width tabular cells, past departures dimmed, the next one
   as a solid purple pill. On today's tab, **past hours collapse** into a
   "Arată orele trecute (05–18)" row. This was the main finding from the
   mockup: in the evening the useful row is otherwise a full screen down.
7. "Valabil din 26.10.2026 · sursa: ctpcj.ro".
8. **Traseu**: a numbered stop rail in the mode colour, terminals in bold, that
   follows the selected direction.
9. App CTA card: "Vezi live unde e troleibuzul 25", a flat ink pill button. It
   points to the App Store on iOS UAs and to `/android/` elsewhere; the Smart
   App Banner is already in `Base.astro`.
10. Footer: "Busu nu este aplicația oficială CTP", a link to the official line
    page and the Tranzy/CTP notice (`TRANZY_NOTICE`).

**Index `/orar/`**

- Hero ("Orare CTP Cluj"), then a **search field**: 16 px text (no iOS zoom),
  filtering instantly by line number or terminal name, accent-insensitive
  ("marasti" finds "Mărăști").
- "Văzute recent": the last 4 lines from `localStorage`. This is cheap and
  covers the most common reason people come back.
- Sections: Tramvai · Troleibuz · Autobuz · Metropolitane (M*) · Noapte (*N) ·
  Speciale/Aeroport. Each row has the badge and terminals, plus a live "în 7
  min" next-departure hint per row computed in JS.

**Web rules**

- Zero framework JS: one vanilla script of roughly 5 KB or less per page. CSS
  comes from Tailwind 4 with the existing `@theme` tokens, and no web fonts.
- Touch targets ≥ 44 px, safe-area insets, `prefers-reduced-motion` respected,
  no hover-only affordances, no looping animation, no glows.
- Dark mode through `prefers-color-scheme` using the dark purple set from
  `docs/design.md`, scoped to the `/orar` pages. The dark-theme purples are
  light, and white text on them is low-contrast (a known caveat), so badges
  use ink text in dark mode.
- Android gets no SF Rounded, because `ui-rounded` is Apple-only, and falls back
  to Roboto/Segoe. Accepted for v1; no web font.
- Performance budget: LCP < 1.5 s on mid-range Android over 4G, CLS ≈ 0, line
  HTML < 50 KB gzipped. Check with Lighthouse mobile in CI or manually.

## Phases

**Phase 1: ship the core** (this plan)

1. `apps/landing/src/lib/transit.ts` is a build-time data loader: Convex
   client, throttling, normalisation (sort plus inversion warnings, terminal
   names, direction mapping, slugs) and the fail-closed check. Unit tests run
   on fixtures (`bun test`).
2. Shared components: `LineBadge.astro` (one per pattern, mode → purple), plus
   `Timetable.astro`, `StopRail.astro`, `NextDeparture.astro` and the
   `timetable.ts` client script.
3. Pages `pages/orar/index.astro`, `pages/orar/[line].astro` and their EN
   twins. All strings go in `i18n.ts` (RO + EN).
4. SEO plumbing: sitemap, robots, JSON-LD, per-line meta and OG images.
5. Entry points: landing nav and footer, the help page, and the new 404 page.
6. Weekly rebuild: a Monday cron on #96's `landing-deploy.yml`.
7. Verify: build, `mise run check`, Lighthouse mobile, check a few lines against
   ctpcj.ro by hand, look at both themes and both languages on a phone-size
   viewport.

**Phase 2: right after v1 (in scope: stop pages and mini-map)**

- **Stop pages** `/orar/statia/piata-marasti/`: the lines that stop there,
  each with its next departure from its terminal. This targets "stația Piața
  Mărăști autobuze". There are ~900 stops, which risks thin content; publish
  only stops served by 2+ lines. *Effort M, risk M.*
- **Route mini-map**: a static inline SVG of the shape polyline with stop dots,
  no map library. *Effort S, risk low.*
- *Parked:* **Live strip**: "3 troleibuze 25 pe traseu acum" from one HTTP query on page
  load, with no subscription. This is the strongest differentiator against
  ctpcj and Moovit, and it adds per-visit load on the backend. *Effort S, risk
  M (backend load).*
- **Estimated times at intermediate stops**: offset from the terminal by
  distance and average speed. *Rejected for now*: printed times that are wrong
  are worse than none, and CTP doesn't publish them.
- *Parked:* **PWA/"Add to Home Screen"** with saved lines. *Effort S.*

## Hit every surface

- Both apps: web only, so not applicable. The CTA routes to iOS and Android.
- Both languages: all copy goes in `i18n.ts` RO + EN, with hreflang.
- Entry points: landing nav, footer, help page and What's New for the next
  release. Optionally, a "Vezi orarul pe web" share link from the app's
  timetable later.
- Backend contract: no change (public queries only).
- Public copy: no new data collection. `localStorage` "recent lines" stays on
  the device; mention it in the privacy policy only if wording requires it.
  There is no analytics change unless PostHog web is wanted.

## Risks & open questions

- **Licensing (accepted by Mihai).** Tranzy terms cover the Tranzy data (stops, shapes) and
  require the exact notice and "no suggestion of official status". The ctpcj.ro
  CSVs are a separate source with no published licence. The app already
  displays them, but a public indexed page is a bigger footprint. Mitigation:
  a clear "neoficial" note, a link to the official page on every line, and no
  CTP logo.
- Google ranking isn't guaranteed. "Second" depends on authority, so it needs
  backlinks: launch posts (see `review/launch-marketing.md`), r/cluj, local
  press. Measure in Search Console after 4–6 weeks.
- Automated landing deploys also ship whatever `status.json` is on `main`.
  That is fine, since main is truth, but it's a behaviour change.
- Build load on the self-hosted Convex box is about 150 reads once a week,
  which is negligible.

## Testing

- `bun test` for the loader normalisation (sorting, inversions, slugs,
  direction mapping, missing days).
- `bun run build` produces every line in both locales. Spot-check 5 lines
  (tram, trolleybus, bus, metropolitan, night) against ctpcj.ro.
- Phone viewport (390 px), light and dark, RO and EN. Run without JS to check
  all content is visible and day 'lv' is the default.
- Lighthouse mobile ≥ 95 on performance, SEO and accessibility.
- Validate the JSON-LD with the Rich Results Test, and run the sitemap through
  Search Console after deploy.
