# Launch marketing — Busu Cluj 1.0 (iOS)

> **Status:** in-review · **Updated:** 2026-10-26

## Goal

Turn the 2026-10-26 App Store release (1.0.0 build 361, ID `6826124052`) into real Cluj users in a planned sequence instead of one burst of posts. Three outcomes: (1) first honest ratings and bug reports before the public sees the listing, (2) one strong public moment in Cluj channels, (3) the 12+ Android testers the Play closed test needs (`review/google-play-release.md`), recruited from that same moment.

## Context

- **Live:** App Store listing (RO + EN), busu-cluj.app with the App Store button + smart banner, `/android` waitlist page (200, RO + EN).
- **Waitlist (prod, read 2026-10-26):** 5 rows, all `ios`: 4 `ro`, 1 `en`. Android waitlist: **0**. No email provider in the stack, so with 5 people the emails go out by hand from `crisanmihai2004@gmail.com`.
- **Audience** (`backlog/landing-v2-showcase.md`, 2026-08-04): primary target is students (~70–100k in Cluj), and students skew Android. The university-start window (late Sep–Oct) is nearly over.
- **Hook already in the product:** Vinerea Verde (public transport in Cluj is free on Fridays) plus the app's Friday reminder. The next Friday is **2026-10-30**.
- **Measurement:** no analytics on the landing page. App PostHog + Sentry are behind the consent screen. App Store Connect App Analytics counts only users who opted in to share data with developers, but it attributes installs by campaign token (`ct=`).
- **Assets:** promo images in `assets/app-store/promo/` (headers 3×1/16×9 RO+EN, Vinerea Verde card, featuring art), store screenshots in `assets/app-store/{ro,en}`. **No video yet.**
- **Open release items** (`review/app-store-release-checklist.md`): no `SKStoreReviewController` prompt in the app, no featuring nomination, no nightly prod backups (`backlog/prod-backups.md`; the waitlist is the only data that can't be re-fetched).

## Approach

Waves ordered by trust. Each wave feeds the next: friends give ratings and catch bugs, ratings make the public post convert, and the public post recruits Android testers.

### Wave 0 — readiness (Mon 26 – Tue 27 Oct) · effort S · risk low

1. App Store Connect → Featuring → Nominations: submit a "new app" nomination (local, localized RO + EN, solo maker, Vinerea Verde). Free, and it can take weeks, so it goes first.
2. Campaign links: App Store Connect → Analytics → Acquisition → Campaign link generator, one link per channel (`ct=waitlist`, `ct=reddit`, `ct=facebook`, `ct=instagram`, `ct=linkedin`, `ct=press`). Keep them in this file.
3. **15–20 s screen recording** of the live map (vehicles moving, tap a bus, open the sheet, stop arrivals). It's the most convincing asset for every channel. Record in the simulator or on the device during rush hour.
4. Backend headroom check before any public push: every open app holds live Convex subscriptions on a 2 vCPU / 4 GB self-hosted box. Check RAM/CPU under current load and run a quick concurrent-client test against **dev**. Decide on a temporary resize if headroom is thin.
5. Run one manual `convex export` of prod (`backlog/prod-backups.md`) so the waitlist has a fresh copy.
6. Housekeeping: close the release checklist (Phase 6 record), move it to `.claude/docs/shipped/`, and open the `develop` → `main` release PR.

### Wave 1 — warm circle (Tue 27 – Wed 28 Oct) · effort S · risk low

- Email the 5 waitlist people **one by one** (no BCC), in their locale (drafts below).
- Friends, family, and Cluj colleagues at Wolfpack (Slack, if Mihai wants; the text goes through `write-as-me` and needs his OK).
- Personal Instagram story with the recording.
- The ask in every message: try it on your commute, reply with anything broken, and leave an honest rating if you like it. Never incentivized, never "5 stars please" (App Review 5.6.3).
- Goal: around 10+ ratings and the first bug reports, with fixes shipped if anything is serious before Thursday.

### Wave 2 — public moment, tied to Vinerea Verde (Thu 29 evening – Fri 30 Oct morning) · effort M · risk medium

The frame: *"Friday the bus is free. Here's where it is right now."* It's timely, local, and gives a reason to post that isn't just "I made an app".

- **r/cluj** (Thursday evening): maker post in first person, with the recording. Check the subreddit rules and flair first. Reply to every comment for the first few hours.
- **Facebook groups** (Friday morning): the big Cluj-Napoca groups, expat groups in EN (the app is fully EN), and the UBB / UTCN / UMF / USAMV student groups. Post as Mihai, not a page.
- **LinkedIn** (Friday): the builder story (SwiftUI + Convex, solo, open GTFS data).
- **Every post ends with:** "Android is in testing, sign up at busu-cluj.app/android". That turns the obvious objection (most students use Android) into Play testers.

### Wave 3 — press + short video (week of 2–6 Nov) · effort M · risk low

- Pitch local media (Ziua de Cluj, Monitorul de Cluj, ClujToday, Actual de Cluj, Transilvania Reporter) and RO tech sites (Mobilissimo, Playtech, Start-Up.ro). Include one paragraph, 2–3 promo images, the store link, and the first-week numbers if they're good. "Free live-transport app built by one person from Cluj" is a story they run.
- Reels/TikTok: the map recording plus one line of text ("where's the 25 right now"). Optional, but the cheapest reach to students.

### Wave 4 — Android launch = second launch (≈ mid/late Nov, after the 14-day closed test)

- Email the Android waitlist (Play listing link), update `/android`, and post again in the same groups ("now on Android too"). It's legitimately new news, so it doesn't read as spam.

### Rejected / parked

- **Holding the whole public push until Android:** cleaner, but it wastes the Vinerea Verde hook and leaves Play with no testers. The Android waitlist is empty, so the public post is the recruiting engine.
- **QR posters at stops:** street posting is regulated. Faculty boards / dorms only with permission, and only if Wave 2 shows students respond.
- **Pitching CTP / City Hall:** the app is deliberately "not affiliated". Endorsement-seeking can wait until there are usage numbers.
- **Product Hunt / Show HN:** global audience, almost no Cluj users. Portfolio value only, later.
- **In-app review prompt before Friday:** needs a new build and review cycle. Next update.

## Waitlist emails (send from Gmail, one per person)

**RO — subiect:** Busu e în App Store

```
Salut!

Te-ai înscris pe busu-cluj.app să afli când apare Busu. E gata, o găsești în App Store: <link ct=waitlist>

Vezi live unde sunt autobuzele, tramvaiele și troleibuzele din Cluj, ce vine în fiecare stație și orarele complete. Busu e gratuită, fără cont și fără reclame.

Ești printre primii care o folosesc, așa că părerea ta contează mult. Dacă ceva nu merge sau îți lipsește ceva, răspunde-mi direct la mailul ăsta. Și dacă îți place, un rating în App Store m-ar ajuta să ajung la mai mulți oameni.

Mersi că ai așteptat!
Mihai

P.S. Știi pe cineva cu Android? Versiunea de Android e în testare, se poate înscrie pe busu-cluj.app/android.
```

**EN — subject:** Busu is on the App Store

```
Hi!

You signed up on busu-cluj.app to hear when Busu is out. It's ready, you can get it on the App Store: <link ct=waitlist>

It shows every bus, tram and trolleybus in Cluj live on the map, what's coming at each stop, and the full timetables. It's free, no account, no ads.

You're one of the first people using it, so your feedback means a lot. If something's off or missing, just reply to this email. And if you like it, a rating on the App Store would help me reach more people.

Thanks for waiting!
Mihai

P.S. Know someone on Android? The Android version is in testing, they can sign up at busu-cluj.app/android.
```

## Edge cases, risks, open questions

- **Traffic spike on the self-hosted backend** (Wave 0 step 4). Worst case is a Reddit thread full of "it doesn't load".
- **Vinerea Verde still running on 2026-10-30?** Confirm on the city/CTP site before using it as the hook.
- **Subreddit/group rules on self-promotion.** Some FB groups need admin approval, so ask the admins on Wednesday.
- **Store page with zero ratings during Wave 2.** That's why Wave 1 comes first.
- **Open (Mihai):** Wolfpack Slack yes/no · press yes/no · post on personal accounts only, or also create a Busu Instagram?

## Testing / measuring

- Daily, during the first two weeks: App Store Connect installs by campaign, PostHog DAU + `onboarding` consent rate, Sentry crash-free sessions, the feedback inbox.
- Record the per-wave results in this file. They decide whether Wave 3 press and Wave 4 posts are worth repeating.
