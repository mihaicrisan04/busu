# Busu composer

Use landing theme tokens and SF Pro Rounded. Run `bun run typecheck`, preview with `mise run store:preview` (one instance on port 4329) and inspect the rendered images.

Renders replace shared iCloud output folders. Scope by store or slug and avoid parallel renders to the same destination.

- `STORE=play mise run store:render` or `STORE=appstore mise run store:render`. Omit STORE for both.
- `SLUG=<slug> mise run social:render` with `busu-social-content` and `busu-social-design`.

## Repo README

`mise run readme:render` draws the bus line in `README.md` and `README.ro.md`. Run it after any edit to either file, because each piece is cut to the text beside it. Look at the result with `bun src/readme/preview.ts <folder>`. Keep both languages in step.

## Emails

Copy the latest manifest in `src/email/emails` using `2026-10-ios-launch.ts` for layout. Run `SLUG=<slug> mise run email:render`. Keep rendered media out of git except the share card in `apps/landing/public/email/`. Deploy the landing before sending. `email:broadcast` creates a draft only. Follow `busu-email` for audience, scheduling and sending.
