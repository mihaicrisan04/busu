# App status: forced updates and maintenance

Both apps read `https://busu-cluj.app/status.json` (`apps/landing/public/status.json`)
and block themselves with one of two screens:

- **Update required** when the installed version is older than `minVersion`
  for its platform. Wins over maintenance.
- **Maintenance** while `maintenance.active` is true, with the message in the
  app's language (or a generic line) and "Back around HH:MM" (Cluj time) when
  `until` is set and still ahead.

The file lives on Cloudflare with the landing page, not Convex, so it answers while the backend is down.
It's cached for 60 s (`apps/landing/public/_headers`). The apps check it at launch, on every
return to the foreground, when the live status turns offline, and every 60 s
while the maintenance screen is up, so the screen lifts by itself.

**Fail open:** if the file can't be fetched or parsed, the apps run normally. A
malformed `until` is dropped; a malformed version gates nothing.

Only builds that ship the gate can be blocked. v1.0.0 has none, so don't raise
`minVersion` past a version until most users run a gated build.

## Commands

They edit the file and never deploy it.

```bash
mise run app:status
mise run app:maintenance on ["ro message"] [HH:MM | ISO 8601] [--en "en message"]
mise run app:maintenance off
mise run app:min-version <ios|android> <x.y.z>
mise run landing:deploy          # makes the change live now (a merge to main also deploys it, while GitHub Actions runs)
```

`HH:MM` is the next such time in Cluj. A missing message in either language
shows that language's generic line.

## A maintenance window

1. `mise run app:maintenance on "Mut serverul pe o mașină nouă." 22:30 --en "Moving the server to a new machine."`
2. `mise run landing:deploy`, then wait about a minute for caches and the
   apps' next check.
3. Run the migration or take Convex down.
4. When Convex is back and healthy: `mise run app:maintenance off`, then
   `mise run landing:deploy`. Open apps lift the screen within about a minute.
5. If the window outlasts the session, commit the `status.json` change to `main`: every landing merge redeploys `main`'s copy (`landing-deploy.yml`) and would undo it.

## Testing

Debug builds have Settings → Developer → **Force app gate** (session only; quit
the app to lift it), a **Status URL** override, and both screens in the State
gallery. To test end to end, serve a copy of the file locally:

```bash
python3 -m http.server 8765        # in a folder holding a status.json
adb reverse tcp:8765 tcp:8765      # Android: Status URL http://localhost:8765/status.json
```

The iOS simulator reaches the Mac directly; App Transport Security may require
an HTTPS URL there.
