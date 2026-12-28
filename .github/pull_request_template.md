<!--
title: conventional, plain language, told as the outcome, e.g. "fix(ios): favourites no longer jump when a bus arrives"
no headers needed for small PRs: problem in a sentence or two, then bullets, then verification
-->

the problem in a sentence or two.

- what changed and why

<!-- move what has something to say out of this comment, then delete the comment

**behaviour changes to sign off**
- what users have today → what they get now. anything removed, moved or with a new default

**edge cases**
- case: how it was checked (test, simulator, phone, read in code) → result

**not tried**
- platforms, devices or states nobody has run this on
-->

verification: what you ran or checked (build, tests, device) and what you saw. say what you couldn't check. UI changes: before/after screenshots uploaded here, never committed.

Fixes BUSU-<n> (or Refs BUSU-<n> for a partial step). leftovers go into new Linear issues, not into this PR's description.

Made with <model> in <harness> (T3 Code).
