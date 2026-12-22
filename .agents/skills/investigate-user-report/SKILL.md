---
name: investigate-user-report
description: Find out what happened when a rider says something is wrong with Busu (a bus that never came, wrong minutes, a frozen or empty map, a missing line, a crash, a widget that stopped, a purchase that didn't unlock), from Sentry, PostHog, the live API and the ETA history store. Use when Mihai pastes a review, an email or a message from a user, asks "why did this happen to them", "is it only them", or "look into this report".
---

# Investigate a rider's report

Riders are anonymous: no accounts, no support id, and telemetry only from those who turned on Share anonymous data. So you rarely find *their* events. You find out whether what they describe happened, to how many people, and why.

## 1. Pin down the report

Write down what you have: platform, app version, line, stop, direction, date and time (Cluj time), what they expected and what they saw. If the platform, the time or the line is missing and changes where you'd look, draft the question for Mihai to send (`write-as-me`), and keep going with the rest.

Search Linear for the symptom first: it may be known, or already fixed in a version they don't have (`releases/`, `vx.y.z` tags).

## 2. Data or app?

| They say | Start with |
|---|---|
| the bus never came, wrong minutes, bus in the wrong place, line missing | the data (step 3) |
| frozen, empty, endless spinner, "can't reach the server" | was the backend up (step 3), then Sentry (step 4) |
| crash, stuck screen, a button does nothing, widget or Live Activity stopped | Sentry (step 4) |
| paid and still locked, restore fails | step 5 |

## 3. The data

Everything here only reads.

```bash
# what the apps get right now, from prod's public queries (args: packages/backend/convex/queries.ts)
curl -s https://api.busu-cluj.app/api/query -H 'content-type: application/json' \
  -d '{"path":"queries:routeSchedule","args":{"routeShortName":"25"},"format":"json"}'

# what really drove, and how wrong the minutes were (columns: packages/history/src/store.ts). route_id 14 is line 25
mise run -q history:sql "select shape_id, label, started_at, scheduled_departure from trip_runs where route_id = 14 and service_date = '2026-12-22' order by started_at"
mise run -q history:sql "select source, count(*) n, round(avg(abs(error_seconds))) mae from eta_errors where route_id = 14 and service_date = '2026-12-22' group by 1"
```

- **History times are UTC.** Cluj is two hours ahead in winter, three in summer. Convert before comparing with what the rider said.
- **`route_id` is not the line number**: `route_id = 25` is line 32. Look the id up first with `queries:routes` (`routeShortName` is the line).
- `scheduled_departure` is matched afterwards and is empty for about 4 in 10 runs, so a timetable time missing from that column proves nothing. Look at every run in that direction (`shape_id`) around that time, by `started_at`.
- A run is stored only once it ends, and only if it passed at least 3 stops.
- No run at all near that time means the bus didn't drive, or drove without sending its position. We can't tell those two apart: say so.
- A line or stop missing everywhere: compare with ctpcj.ro and Tranzy. If they don't have it either, it's not ours to fix.
- Was the backend up then: Better Stack incidents, and the health pass in `busu-prod-server`.

`convex run`, `convex data` and anything else through `env.sh prod` still need Mihai's go.

## 4. The app

- **Sentry** (`busu-ios`, `busu-android`, always with `environment:production`): issues around that time and on that version. The `context` tag names the read that failed (`stops.fetchAll`, `route.bundle`), `category` says transport, decode, server or storage (iOS also has `internal`, which includes a live update it couldn't decode), and transport failures also say what the socket and the network were doing.
- Each `context` and `category` pair is sent once per launch, so count users, not events. A transport failure without network or in the background isn't sent at all. No events doesn't mean it worked.
- **PostHog** for breadth: did the screen's event (`line_viewed`, `stop_viewed`, `tab_viewed`; full list in `apps/ios/Sources/Models/AnalyticsEvent.swift`) drop at that time or on that version, compared with the same weekday a week before? Filter `environment = production`.
- Reproduce it: `verify-busu` for the screen, `ios-dev-loop` when iOS data doesn't show up.

## 5. Purchases

RevenueCat only knows an anonymous id. Ask for the store, the date and the plan, never for a receipt with a name or an email on it. Check that Restore was tried, and that the gift's end date isn't what they ran into (`PlusAccess` in both apps). RevenueCat's purchase events are in PostHog even for riders who share no usage data. Refunds and store-side changes are Mihai's.

## 6. One rider or many

Before proposing a fix, say how far it goes: how many users the Sentry issue counts, on which versions, on one platform or both. One rider usually means an edge case. A jump on one version means a regression.

## 7. Report

1. **What happened**, in a sentence, with the evidence: times (Cluj), counts, the issue id, the query result.
2. **Why**, as a hypothesis that explains all of the evidence, with the code path (`file:line`). Say whether you reproduced it.
3. **Who else** has it.
4. **What the data can't show.** If a missing event or tag would have answered the question, name it and where it should be sent from. That goes in the Linear issue too.
5. **Next step**: a fix, a Linear issue, or nothing. Plus a draft reply to the rider, in the language they wrote in, for Mihai to send.

## Privacy

- The privacy policy promises that the stats don't identify anyone. Don't try to work out which install is the reporter's by matching times and lines.
- Name, email, handle and quoted messages stay out of Linear, commits, PRs, Sentry notes and queries to outside services. Write "a rider on Android 1.4.0".
- New data needed to answer the question changes the privacy policy and the store declarations (AGENTS.md, "Hit every surface"). That's Mihai's decision.
