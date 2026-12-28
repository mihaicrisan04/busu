# Busu landing

Run `bun run typecheck`, `bun run test` and `bun run build` here. Check timetable SEO with `mise run landing:seo`. Builds read public production timetables. Missing `MAPBOX_TOKEN` skips route maps with a warning locally and fails deployment builds. Rebuild without the busu-maps cache to check.

## Worker

- Merges to main and twice-daily rebuilds deploy via Actions. Use `mise run landing:deploy` only for requested deployments. Public PR previews pair changed static pages with main's Worker and wrangler config. Test Worker changes locally with `bun run build && bunx wrangler dev`.
- Keep `/qr` stable because stickers are printed. Preserve all case variants in run_worker_first, platform redirects, campaign tags and one anonymous sticker_scanned event when configured.
- The Worker proxies `/mcp/` and `/live.json` (5-second edge cache). Astro dev proxies live vehicles to prod unless CONVEX_SITE_URL overrides it.
- Inspect `bunx wrangler deployments list` for recovery. A requested `bunx wrangler rollback <version-id>` leaves DNS, redirects and zone cache settings unchanged.

## Content

- Keep RO/EN in `src/i18n.ts`, including privacy and help. Preserve the manual analytics beacon because Workers skip automatic injection. Composer shares the global CSS theme. Publish `docs/design.md` unchanged.
- Generate line markdown, llms.txt, ARD and MCP cards via `src/lib/agent-docs.ts`. Keep WebMCP form attributes. Record replacements in `src/lib/retired-lines.ts` for redirects and notices.
- Change `public/status.json` only via `app-status`.

Run `mise run landing:weight` for page budgets. CI fails when a page's gzipped HTML, CSS or JS goes over its budget (`scripts/check-weight.ts`). Look for a dependency or styles that crept in first; raise a budget only for something visitors get, and say why in the PR. Scripts from other sites fail it too, except the visit counter. Images, fonts and the route map aren't weighed.

Devices without SF Rounded download `src/assets/fonts/intern-latin.woff2`, cut from the full Intern beside it. When `src/lib/font-coverage.test.ts` or `scripts/check-glyphs.ts` names a missing character, add it to `scripts/subset-font.sh` and run `mise run landing:font`. Characters from timetable data only warn, in CI and the deploy. Pages show `/icon-288.png`; `/icon.png` stays 512 px for composer, so export both when the icon changes.
