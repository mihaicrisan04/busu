# Media

Images, screenshots, brand explorations and rendered posts are not in git. They live in iCloud Drive, in the folder **Busu Media**, and the repo's `assets` is a symlink to it (gitignored):

```
assets -> ~/Library/Mobile Documents/com~apple~CloudDocs/Busu Media
```

- In Finder: open `assets` in the repo, or iCloud Drive → Busu Media. On the iPhone: Files → iCloud Drive → Busu Media (handy for posting).
- Fresh checkout or worktree: `mise run worktree:setup` creates the link once iCloud has synced the folder (it says so when the folder is missing). By hand: `ln -s "$HOME/Library/Mobile Documents/com~apple~CloudDocs/Busu Media" assets`.
- Keep the folder downloaded (Finder: right-click Busu Media → Keep Downloaded). Renders fail on files iCloud has offloaded.
- Paths everywhere stay `assets/...` (the composer, docs, skills), so nothing else needs to know where the media physically lives.
- Each library keeps its own notes next to the files (`assets/app-store/raw-1.1/INDEX.md`, `assets/app-store/README.md`, `assets/references/flighty/INDEX.md`, …). Design reference screenshots live in `assets/references/<source>/`, store account screenshots in `assets/compliance/`.

What stays in git: code, config, copy and docs. The store listing copy is `docs/app-store/listing.md` (Play: `docs/play-store/listing.md`; `bun scripts/check-listings.ts` checks both against the store limits). Build inputs live with their app (`apps/ios/.../AppIcons`, `apps/android/.../res`, `apps/landing/public`). The README's pictures are in `docs/images/readme`, because GitHub serves them from there.

Before 2026-10-28 the media was committed; older commits still carry it. Checking out or rebasing across one of those commits makes git replace the link with a real `assets/` folder (and remove it again on the way back). The iCloud folder is untouched; recreate the link with the `ln -s` line above.
