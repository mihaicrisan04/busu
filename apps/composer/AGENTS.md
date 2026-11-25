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

One manifest per email in `src/email/emails`; copy the latest, `2026-10-ios-launch.ts` is the layout reference. The share card is committed to `apps/landing/public/email/`, so the landing must be deployed before sending. `email:broadcast` uploads a Resend draft and never sends. Sending, scheduling and the audience: `busu-email` skill.
