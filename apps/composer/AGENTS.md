# apps/composer — AGENTS.md

Playwright WebKit image composer. `src/store`: App Store screenshots and promo art (`slides.ts`, `promo.ts`). `src/social`: social posts from manifests in `src/social/posts` (`busu-social-design` skill for layouts and QA, `busu-social-content` for what to post). Colours and type come from the landing `@theme` tokens, so they can't drift from the site.

## Verify

```bash
bun run typecheck
mise run store:preview          # live preview of every slide and post at http://localhost:4329
mise run store:render           # App Store shots into assets/app-store/{ro,en}
SLUG=<slug> mise run social:render   # one post for every platform into assets/social/<slug>/
```

- Output goes to `assets/`, the shared iCloud folder (`docs/media.md`), never into git. Renders **replace** their output folders: render only the slug you're working on, and don't run two renders of the same output at once from different worktrees.
- The preview port is fixed at 4329; only one preview runs at a time.
- Look at the rendered PNGs before reporting done.
