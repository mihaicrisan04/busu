# apps/landing — AGENTS.md

Astro + Tailwind 4, live at busu-cluj.app (apex is the primary domain; `www` redirects through a Cloudflare redirect rule on the zone). Merging to `main` deploys it (`landing-deploy.yml`, plus a rebuild twice a day so `/orar` timetables stay fresh). It's a Cloudflare Worker serving the static build (`wrangler.jsonc`, `worker/index.ts`); the busu-cluj.app DNS zone is on Cloudflare too (BUSU-140). `mise run landing:deploy` is the manual path, only when asked. Merge deploys and the rebuilds need GitHub Actions; while it can't run, `landing:deploy` (local, wrangler) is the only path.

## Verify

```bash
bun run typecheck      # astro check
bun run test           # vitest
bun run build          # full static build, ~230 pages
mise run landing:seo   # build + how every /orar page shows on Google
mise run landing:weight   # build + the heaviest page of each kind against its budget
```

- CI fails when a page's gzipped HTML, CSS or JS goes over its budget (`scripts/check-weight.ts`). Look for a dependency or styles that crept in first; raise a budget only for something visitors get, and say why in the PR. Scripts from other sites fail it too, except the visit counter. Images, fonts and the route map aren't weighed.

- PR previews (BUSU-171): once CI passes on a PR that touched the landing, `landing-preview.yml` uploads CI's build as a Worker version aliased `pr-<n>` (`wrangler versions upload`, never a deploy) and the PR's `landing preview` status links to `https://pr-<n>-busu-landing.busu-landing.workers.dev`. It runs main's `worker/` and `wrangler.jsonc`, so a PR that changes those previews only its static pages. By hand: `bun run build && bunx wrangler versions upload --preview-alias <name>`. Version URLs are public; `workers_dev` stays off, so the site itself has no workers.dev URL.
- Something broke after a deploy: `bunx wrangler deployments list`, then `bunx wrangler rollback <version-id>` (or the dashboard: Workers → busu-landing → Deployments). It switches traffic back in seconds, no rebuild. Zone settings (DNS, the www redirect rule, cache TTL) aren't versioned and a rollback leaves them as they are. Worker requests (`/live.json`, `/mcp/`, `/qr`) are in Workers Logs (dashboard, 3 days) or live with `bunx wrangler tail`; Better Stack watches the home page and `/live.json`.
- The build reads the **prod** backend's public queries for the timetables. Reading is fine; it never writes.
- `/orar` route maps need `MAPBOX_TOKEN` at build time. Without it the build warns and the pages ship with no map; deploy builds (`LANDING_DEPLOY` set: the deploy workflow and `landing:deploy`) fail instead. CI checks build without it. CI reads it from the `MAPBOX_TOKEN` secret of the GitHub `production` environment; locally it goes in `apps/landing/.env`. Check it by clearing `node_modules/.cache/busu-maps` and rebuilding.

## Layout

- `src/i18n.ts`: every string in RO and EN, including the privacy policy, terms and help pages. Voice: `docs/copy.md`.
- `src/styles/global.css` (`@theme` tokens, which the composer also reads), `timetables.css`.
- `src/pages`: home, `/orar` (timetables per line), `/changelog` (reads `releases/*.yml` at the repo root), `/android`, `/help`, `/privacy`, `/terms`; `en/` mirrors them.
- Agent-facing files, all generated from the same data as `/orar` (never hand-edit, BUSU-99/BUSU-100): `/llms.txt`, one `/orar/<line>.md` per line, `/.well-known/ard.json` and `/.well-known/mcp/server-card.json` (`src/lib/agent-docs.ts`). `/mcp/` is proxied to the backend's MCP server by `worker/index.ts`. The forms carry WebMCP attributes (`toolname`, `tooldescription`): keep them when changing a form.
- Line pages draw the line's live vehicles on the route map (`RouteMap.astro`, `src/lib/live-vehicles.ts`, BUSU-128). They poll `/live.json`, which `worker/index.ts` proxies to the backend and the edge caches for 5 s; `astro dev` proxies it to prod, or to `CONVEX_SITE_URL` when set (`https://site.dev.busu-cluj.app` for dev).
- `/qr` is the URL printed on stickers (BUSU-158), so it must never change or go away. `worker/qr.ts` answers a 302 by User-Agent: iPhone/iPad to the App Store, Android to Google Play, everything else to `/`. Both store URLs carry the sticker campaign (App Store `pt`/`ct`, Play `referrer` utm_*, constants at the top of `qr.ts`), and each hit sends one anonymous `sticker_scanned` event (`platform`, `host`) to PostHog in `waitUntil`, skipped without `POSTHOG_PROJECT_KEY` (`vars` in `wrangler.jsonc`). `run_worker_first` matches case-sensitively, so every case variant of `/qr` is listed in `wrangler.jsonc`. `astro dev` doesn't run the Worker; try it with `bun run build && bunx wrangler dev`.
- Lines CTP withdraws go in `src/lib/retired-lines.ts` with the line that replaced them: the build writes `_redirects` (301 to the replacement's page) and the replacement's page names the lines it took over.
- Visits are counted by Cloudflare Web Analytics: the beacon is in `src/layouts/Base.astro` (manual install, since the zone's automatic injection skips Worker responses). The privacy policy describes it.
- `public/status.json`: the apps' maintenance and forced-update switch. Edit it only through `mise run app:*` (`app-status` skill).

## Rules

- Brand contract: `docs/design.md`. The site publishes it at `/design.md` straight from `docs/design.md` (`src/pages/design.md.ts`).
- New data collection, permissions or contact details change the privacy policy and help page here, in both languages.
