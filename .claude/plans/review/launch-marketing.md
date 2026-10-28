# Launch marketing — Busu Cluj 1.0 (iOS)

> **Status:** in-review · **Updated:** 2026-10-26

## Goal

Turn the 2026-10-26 App Store release (1.0.0 build 361, ID `6826124052`) into real Cluj users in a planned sequence instead of one burst of posts. Three outcomes: (1) first honest ratings and bug reports before the public sees the listing, (2) one strong public moment in Cluj channels, (3) the 12+ Android testers the Play closed test needs (`review/google-play-release.md`), recruited from that same moment.

## Context

- **Live:** App Store listing (RO + EN), busu-cluj.app with the App Store button + smart banner, `/android` waitlist page (200, RO + EN).
- **Waitlist (prod, read 2026-10-26):** 5 rows, all `ios`: 4 `ro`, 1 `en`. Android waitlist: **0**.
- **Email (live 2026-10-26, `review/email-resend.md`):** everything goes out from the Resend inbox `mihai@busu-cluj.app` as "Mihai from Busu Cluj". Replies land in that inbox as threads. Flow: the agent creates **drafts**, Mihai approves text + recipients, then they're sent. Plain text, no open/click tracking. Free plan caps at 100/day, which is fine for one-by-one sends.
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

- Email the 5 waitlist people **one by one** (no BCC), in their locale: template A, created as inbox drafts.
- Friends, family, and Cluj colleagues at Wolfpack (Slack, if Mihai wants; the text goes through `write-as-me` and needs his OK).
- Personal Instagram story with the recording.
- The ask in every message: try it on your commute, reply with anything broken, and leave an honest rating if you like it. Never incentivized, never "5 stars please" (App Review 5.6.3).
- Goal: around 10+ ratings and the first bug reports, with fixes shipped if anything is serious before Thursday.

### Wave 2 — public moment, tied to Vinerea Verde (Thu 29 evening – Fri 30 Oct morning) · effort M · risk medium

The frame: *"Friday the bus is free. Here's where it is right now."* It's timely, local, and gives a reason to post that isn't just "I made an app".

- **r/cluj** (Thursday evening): maker post in first person, with the recording. Check the subreddit rules and flair first. Reply to every comment for the first few hours.
- **Facebook groups** (Friday morning): the big Cluj-Napoca groups, expat groups in EN (the app is fully EN), and the UBB / UTCN / UMF / USAMV student groups. Post as Mihai, not a page.
- **LinkedIn** (Friday): the builder story (SwiftUI + Convex, solo, open GTFS data).
- **Student and international-student orgs** (emails go out Wednesday so they can share on Friday): OSUBB, LSAC Cluj, OSUT and the UMF / USAMV student leagues get template C in RO. **ESN Cluj** (Erasmus) gets template C in EN. The fully English UI is a real edge for international students, and it's a niche nobody else serves.
- **Every post ends with:** "Android is in testing, sign up at busu-cluj.app/android". That turns the obvious objection (most students use Android) into Play testers.

### Wave 3 — press + short video (week of 2–6 Nov) · effort M · risk low

- Pitch local media (Ziua de Cluj, Monitorul de Cluj, ClujToday, Actual de Cluj, Transilvania Reporter) and RO tech sites (Mobilissimo, Playtech, Start-Up.ro) with template B: 2–3 promo images attached, the `ct=press` link, first-week numbers only if they're good. "Free live-transport app built by one person from Cluj" is a story they run. One email per outlet, to a named editor where possible.
- Reels/TikTok: the map recording plus one line of text ("where's the 25 right now"). Optional, but the cheapest reach to students.

### Wave 4 — Android launch = second launch (≈ mid/late Nov, after the 14-day closed test)

- Email the Android waitlist (Play listing link), update `/android`, and post again in the same groups ("now on Android too"). It's legitimately new news, so it doesn't read as spam.

### Recurring — own Vinerea Verde (every Friday, from 30 Oct) · effort XS · risk low

- Every Friday morning, an Instagram story / FB post: "Azi transportul e gratuit", with a screenshot or clip of the live map. This makes Busu *the* Vinerea Verde app and gives a weekly reason to show up without spamming launch posts. Stop if it stops getting reach.

### Bold bets (pick or park) · labelled payoff / risk

- **Tranzy showcase** (high / low): they run the open-data platform and benefit from apps built on it. Ask to be listed as a showcase app. Combine it with the pending licence/logo question from the release checklist. Template D.
- **24pay** (medium / low): Busu deep-links into 24pay from every line sheet, and `buy_ticket_tapped` measures it. After 2–3 weeks of data, pitch a cross-promotion. Template D.
- **City Hall / the mayor's social accounts** (very high / medium): Cluj loves smart-city stories and the mayor shares local tech. Risk: it reads like an official app, and the app is deliberately independent. Only after traction, and framed as "built on the city's open data".
- **Short video series** (medium / low effort per clip): "Unde e 25 acum?" clips filmed at real stops. Reels/TikTok reach students better than any group post.

### Rejected / parked

- **Holding the whole public push until Android:** cleaner, but it wastes the Vinerea Verde hook and leaves Play with no testers. The Android waitlist is empty, so the public post is the recruiting engine.
- **QR posters at stops:** street posting is regulated. Faculty boards / dorms only with permission, and only if Wave 2 shows students respond.
- **Pitching CTP / City Hall:** the app is deliberately "not affiliated". Endorsement-seeking can wait until there are usage numbers.
- **Product Hunt / Show HN:** global audience, almost no Cluj users. Portfolio value only, later.
- **In-app review prompt before Friday:** needs a new build and review cycle. Next update.

## Email templates

All of them come from `mihai@busu-cluj.app` as plain text, one recipient per email, created as inbox drafts. `{link}` is that channel's campaign link (plain `https://apps.apple.com/app/id6826124052` until the campaign links exist). Voice: first person singular, "reminder", "Busu e gratuită", no em dashes.

### A. Waitlist launch (Wave 1, Tuesday)

Founder-note style: one idea per line, a single inline image (`assets/app-store/{ro,en}/01-live-map.png` or a short map GIF), one question at the end, plus an unsubscribe link. The name is **Busu Cluj** until more cities exist.

**RO, subject:** `Busu Cluj e în App Store`

```
Salut, sunt Mihai.

Acum ceva timp te-ai înscris pe busu-cluj.app ca să afli când apare aplicația.

A apărut. De azi Busu Cluj e în App Store.

Deschizi aplicația și vezi live unde e fiecare autobuz, tramvai și troleibuz din Cluj. Ce vine în stația ta, în cât timp ajunge și orarul complet, fără cont și fără reclame.

Sunt destul de mândru de ea, dar sunt subiectiv. Încearc-o și decide tu.

👉 https://apps.apple.com/app/id6826124052

Și dacă îți place, un rating în App Store mă ajută enorm. Dacă nu, spune-mi de ce.

Ce ți-ar plăcea să facă Busu Cluj în plus?

Dă reply. Citesc toate răspunsurile.

- Mihai

[imagine: harta live]

P.S. Nu uita, vinerea transportul în comun e gratuit. Busu Cluj îți poate da un reminder dimineața, ca să nu-ți mai iei bilet degeaba.

P.P.S. Ai prieteni cu Android? Versiunea de Android e în testare, se pot înscrie pe busu-cluj.app/android.

Primești mailul ăsta pentru că te-ai înscris pe busu-cluj.app. Dezabonare: {unsubscribe}
```

**EN, subject:** `Busu Cluj is on the App Store`

```
Hey, I'm Mihai.

A while ago you signed up on busu-cluj.app to hear when the app was out.

It's out. Busu Cluj is on the App Store as of today.

Open it and you see every bus, tram and trolleybus in Cluj, live. What's coming to your stop, how long until it gets there, and the full timetable. No account, no ads.

I'm pretty proud of it, but hey, I'm biased. Try it and decide for yourself.

👉 https://apps.apple.com/app/id6826124052

If you like it, a rating on the App Store helps a ton. If you don't, tell me why.

What should Busu Cluj do next?

Just hit reply. I read all of them.

- Mihai

[image: live map]

P.S. Don't forget, public transport in Cluj is free on Fridays. Busu Cluj can send you a reminder in the morning, so you stop buying tickets you don't need.

P.P.S. Know someone on Android? The Android version is in testing, they can sign up at busu-cluj.app/android.

You're getting this because you signed up on busu-cluj.app. Unsubscribe: {unsubscribe}
```

### B. Press pitch (Wave 3)

**RO, subject:** `Busu: aplicație gratuită care arată live autobuzele din Cluj, făcută de un clujean`

```
Bună ziua,

Sunt Mihai Crișan, programator din Cluj-Napoca. Am lansat Busu Cluj, o aplicație gratuită pentru iPhone care arată live, pe hartă, toate autobuzele, tramvaiele și troleibuzele din oraș.

Ce o face diferită:
• poziții reale ale vehiculelor, actualizate la câteva secunde, din datele open-data publicate prin Tranzy
• în câte minute vine fiecare linie în stație, plus orarele complete
• vinerea, când transportul e gratuit, trimite dimineața un reminder ca oamenii să lase mașina acasă
• gratuită, fără cont și fără reclame, în română și engleză
• făcută de un singur om, din Cluj
{opțional: În prima săptămână au instalat-o {N} oameni.}

Versiunea de Android e în testare și urmează în {lună}.

Link: {link}
Site: https://busu-cluj.app

Atașez câteva imagini. Dacă vă ajută, vă trimit și un video scurt sau putem vorbi la telefon.

Busu e o aplicație independentă și nu e afiliată cu CTP Cluj-Napoca.

Mulțumesc,
Mihai Crișan
mihai@busu-cluj.app · {telefon}
```

### C. Student organizations (Wave 2, sent Wednesday)

**RO (OSUBB, LSAC, OSUT, leagues), subject:** `O aplicație gratuită pentru transportul din Cluj, pentru studenți`

```
Salut!

Sunt Mihai și am făcut Busu Cluj, o aplicație gratuită care arată live unde sunt autobuzele, tramvaiele și troleibuzele din Cluj, plus sosirile în stații și orarele. Fără cont, fără reclame.

Cred că le-ar prinde bine multor studenți care merg zilnic cu autobuzul la facultate. Ați putea s-o dați mai departe pe grupurile sau în newsletterul vostru? Vă trimit eu textul și imaginile, ca să nu aveți nimic de pregătit.

Deocamdată e pe iPhone: {link}
Pentru Android caut testeri chiar acum. Cine vrea s-o încerce înaintea tuturor se poate înscrie pe busu-cluj.app/android.

Mersi mult!
Mihai
mihai@busu-cluj.app
```

**EN (ESN Cluj), subject:** `A free live transit app for Cluj, fully in English`

```
Hi!

I'm Mihai, and I built Busu Cluj, a free app that shows every bus, tram and trolleybus in Cluj live on the map, with arrivals at each stop and the full timetables. It's fully in English, no account, no ads.

I think it could help a lot of international students getting around the city. Would you be up for sharing it in your groups or newsletter? I can send you the text and images so there's nothing to prepare.

It's on iPhone for now: {link}
The Android version is in testing, and anyone who wants early access can sign up at busu-cluj.app/android.

Thanks a lot!
Mihai
mihai@busu-cluj.app
```

### D. Partner note (Tranzy / 24pay, bold bets)

**RO, subject:** `Busu Cluj, construită pe {datele Tranzy | integrarea 24pay}`

```
Bună ziua,

Sunt Mihai Crișan, am lansat Busu Cluj, o aplicație gratuită pentru iPhone care arată live transportul public din Cluj-Napoca. {Tranzy: Folosește datele open-data publicate prin platforma Tranzy, cu atribuirea cerută. | 24pay: Din fiecare linie, aplicația deschide direct 24pay ca oamenii să-și cumpere bilet; în primele {N} săptămâni au fost {N} astfel de deschideri.}

Ar fi o idee să {Tranzy: apară Busu printre aplicațiile construite pe datele voastre | 24pay: ne promovăm reciproc}? Sunt deschis la orice format și vă pot trimite imagini, cifre sau o scurtă demonstrație.

Link: {link}

Mulțumesc,
Mihai Crișan
mihai@busu-cluj.app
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
