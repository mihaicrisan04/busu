---
paths:
  - "packages/backend/convex/**"
  - "apps/ios/Sources/Models/**"
  - "apps/ios/Sources/Services/**"
---

# Transit data work

- Read `.claude/docs/transit-data-model.md` before touching transit data — it explains how the Tranzy/GTFS tables relate and the canonical joins.
- Cluj timetables are NOT in the Tranzy API; schedules come from scraped ctpcj.ro CSVs.
- Follow the `convex` skill for any Convex function/schema/component code.
