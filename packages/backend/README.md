# @busu/backend

Convex backend for Busu Cluj: GTFS data synced from the [Tranzy API](https://tranzy.ai) and timetables from ctpcj.ro, served to the iOS and Android apps and the landing build with real-time subscriptions. Runs on self-hosted Convex (dev and prod).

- Infrastructure, deploys and restore: [`infra/README.md`](../../infra/README.md)
- Working rules, commands and deployment targets: [`AGENTS.md`](AGENTS.md)
- Data model: [`.claude/docs/transit-data-model.md`](../../.claude/docs/transit-data-model.md)

```bash
bun install        # from the repo root
bun run test       # vitest + convex-test
bun run dev        # push to the shared dev deployment and watch
```
