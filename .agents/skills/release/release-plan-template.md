# Release x.y.0 (iOS + Android)

> **Status:** in-progress (scope) · **Updated:** <date>

Notes: `releases/x.y.0.yml`. Steps: the `release` skill.

## Scope

| PR | What users notice | State |
|---|---|---|
| #NN | … | merged |

**Decided (Mihai, <date>):** what's in, what waits for the next version.

**Backend:** what changed since `deployed/prod`, and whether it stays compatible with the builds in the wild.

## QA (on the release PR's merge commit, `<sha>`)

iPhone via `mise run ios:device`, Android on the emulator. Settings → Developer (debug) has the state overrides.

- [ ] each scoped change, on both apps, RO and EN, light and dark
- [ ] the entry points from AGENTS.md → "Hit every surface" that apply
- [ ] Release build sanity: no Developer section

## Log

- <date>: tag `vx.y.0` at `<sha>`, build `<n>` uploaded, submitted / approved / released
