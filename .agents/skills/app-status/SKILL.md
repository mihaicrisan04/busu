---
name: app-status
description: Run Busu's remote app switch, busu-cluj.app/status.json. Covers maintenance windows (the apps show "Busu e la revizie" while the backend is down) and forced updates (minVersion), plus checking what's live. Use when Mihai asks to put the app in maintenance, take it out, block old versions, force an update, or asks what the apps currently see.
---

# App status: maintenance + forced update

Both apps read `https://busu-cluj.app/status.json`. The file is served by Vercel from `apps/landing/public/status.json`, so it stays reachable while Convex is down. The full reference is `docs/app-status.md`; this skill is the operator's checklist.

```json
{ "minVersion": { "ios": "1.1.0", "android": "1.1.0" },
  "maintenance": { "active": true, "until": "2026-11-02T22:30:00+02:00",
                   "message": { "ro": "…", "en": "…" } } }
```

- **Update required** wins over maintenance.
- **Fail open:** an unreachable or malformed file never blocks anyone.
- **When the apps check:**
  - at launch;
  - on foreground;
  - when the connection drops;
  - every 60 s while the maintenance screen is up.
- **Propagation:** the file is cached 60 s, so changes reach the apps about 1 min after the deploy.

## Ground rules

- **Mihai asking for it is the approval.** "Put Busu in maintenance" (or "take it out", or "require 1.2.0 on iOS") covers the edit and the `landing:deploy` that goes with it. Anything else still needs its own approval: a Convex deploy, the migration itself, merging.
- **`main` is what's live.** Every merge that touches `apps/landing/**` or `releases/**` redeploys the site from `main` (`landing-deploy.yml`), `status.json` included. A switch flipped only by hand therefore lasts until the next landing merge.
- **Deploy from a clean checkout of `origin/main`.** `landing:deploy` builds the checkout it's in and ships the **whole site** from it. Deploying from a feature branch or a dirty tree ships that work too. Use a throwaway detached worktree:
  ```bash
  git fetch origin && git worktree add --detach ~/.t3/worktrees/busu-cluj/status origin/main
  cd ~/.t3/worktrees/busu-cluj/status && mise run worktree:setup
  ```
  Run every command below inside it, then `git worktree remove ~/.t3/worktrees/busu-cluj/status` when done. (Not `/tmp`: worktrees there get deleted mid-task. `worktree:setup` also copies the Vercel link `landing:deploy` needs.)
- **Messages:** the Romanian one is positional and English goes in `--en`. Write both, in Mihai's Romanian voice (singular maker: "Mut serverul…", "Revin pe la…"). If a language is left out, users of that language see the app's generic line.
- **`until`:** `HH:MM` means the next such time in Cluj; otherwise give full ISO 8601 with an offset. Leave it out when there's no honest ETA.

## Maintenance window

1. Switch on and deploy:
   ```bash
   mise run app:maintenance on "Mut serverul pe o mașină nouă." 22:30 --en "Moving the server to a new machine."
   mise run landing:deploy
   ```
2. Verify it's live, and look for `"active": true` and `cache-control: public, max-age=60`:
   ```bash
   curl -s https://busu-cluj.app/status.json
   curl -sI https://busu-cluj.app/status.json | grep -i cache-control
   ```
3. Wait about 60–90 s, then tell Mihai it's safe to start. The migration or Convex downtime is his, or a separately approved step.
4. Once Mihai says the backend is back, or it's confirmed healthy (Better Stack monitors, the app loading buses), switch off, deploy, and verify with `curl` again:
   ```bash
   mise run app:maintenance off
   mise run landing:deploy
   ```
   Open apps lift the screen within about a minute.
5. **Nothing to commit** when on and off happened in the same window: the file is back where it started. If the window stays open longer, open a `chore(landing): …` PR with the change right away, and hold other landing merges until it's in. Otherwise the next landing merge silently ends maintenance.

## Forced update (minVersion)

Only builds that include the gate (1.1.0 and later) can be blocked. Older builds never see the screen and keep running half-broken.

1. **Before raising it,** check in PostHog how many active users are still below the target version (`$app_version` on recent events, per platform). Show Mihai the numbers. Raising it is his call.
2. Bump one platform at a time:
   ```bash
   mise run app:min-version ios 1.2.0
   ```
3. Deploy from the clean `origin/main` worktree and verify with `curl`.
4. **Commit it:** a `chore(landing): iOS needs 1.2.0 or newer` PR, so that `main` matches what's live.
5. Never set a version that isn't live in that store yet. Users would be sent to update to a build they can't get.

## Check what's live

```bash
curl -s https://busu-cluj.app/status.json   # what the apps see now
mise run app:status                         # what the next deploy from this checkout would ship
```

If the two differ, someone deployed without committing, or `main` has a change that isn't deployed. Reconcile before deploying anything else from the landing site.

## Testing without touching prod

Debug builds: Settings → Developer → **Force app gate** (Update required / Maintenance), the **Status URL** override, and both screens in the State gallery. For an end-to-end run against a local file, see "Testing" in `docs/app-status.md`.
