# apps/composer — AGENTS.md

Playwright WebKit image composer. `src/store`: App Store and Google Play screenshots and promo art (`slides.ts`, `promo.ts`). `src/social`: social posts from manifests in `src/social/posts` (`busu-social-design` skill for layouts and QA, `busu-social-content` for what to post). `src/email`: emails sent as Resend broadcasts, from manifests in `src/email/emails` (below). Colours come from the landing `@theme` tokens, so they can't drift from the site; type is SF Pro Rounded (the site falls back to Intern off Apple devices).

## Verify

```bash
bun run typecheck
mise run store:preview          # live preview of every slide and post at http://localhost:4329
mise run store:render           # App Store shots into assets/app-store/{ro,en}, Play shots into assets/app-store/play/{ro,en}
STORE=play mise run store:render     # only the Play set and Play promo art (STORE=appstore for the other)
SLUG=<slug> mise run social:render   # one post for every platform into assets/social/<slug>/
SLUG=<slug> mise run email:render    # an email's HTML + text into assets/email/<slug>/, its share card into apps/landing/public/email/
```

- Output goes to `assets/`, the shared iCloud folder (`docs/media.md`), never into git. Renders **replace** their output folders: render only the slug you're working on, and don't run two renders of the same output at once from different worktrees.
- The preview port is fixed at 4329; only one preview runs at a time.
- Look at the rendered PNGs before reporting done.

## Emails

- One manifest per email in `src/email/emails` (`email.ts` has the type): subject, preview line, paragraphs per locale with `[label](url)` links, and `IMAGE` where the share image goes. Copy goes through the `copywriting` skill. `2026-10-ios-launch.ts` is the iOS launch email as sent: keep it as the reference for the layout.
- The layout (`layout.ts`) is plain paragraphs with inline styles, the markup that went out in October. The share card is 1200 × 630, the look of the site's `og-ro.jpg`, with real screens from `assets/`.
- Share cards are committed under `apps/landing/public/email/`, so emails load them from busu-cluj.app: merge and deploy the landing before the email goes out (`email:broadcast` refuses while the image is offline or differs from the local card).
- `mise run email:broadcast` creates a **draft** broadcast for one segment and locale, with the "Busu Cluj news" topic so the footer's unsubscribe works. It writes the exact HTML and text it uploads to `assets/email/<slug>/<locale>/`, and never sends: sending, and the segment's recipients, are Mihai's call. Contacts and segments are still made by hand from the Convex `waitlist` table (BUSU-125 automates it).
- Preview at `http://localhost:4329/email/<slug>/<locale>`.
