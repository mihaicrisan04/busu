// Promotes the Play build of tag v<version> (the one android-play.yml put on internal testing) to production, with the RO and EN notes
// from releases/<version>.yml. Without --confirm it only validates the edit on Play and drops it.
//   mise run release:play-promote <version> [--rollout <fraction>] [--confirm]
// --rollout 0.2 starts a staged rollout to 20% of users; without it the release goes to everyone.
// Play auth and edits: scripts/play.ts.

import { parseArgs } from "node:util";
import { $ } from "bun";
import { HELD, openEdit, type Release, releaseNotes } from "./play";

const { positionals, values } = parseArgs({
  allowPositionals: true,
  options: { rollout: { type: "string" }, confirm: { type: "boolean" } },
});
const [version] = positionals;
if (!version?.match(/^\d+\.\d+\.\d+$/))
  throw new Error(
    "usage: release:play-promote <x.y.z> [--rollout <fraction>] [--confirm]",
  );
const rollout = values.rollout === undefined ? null : Number(values.rollout);
if (rollout !== null && !(rollout > 0 && rollout < 1))
  throw new Error("--rollout is the share of users, between 0 and 1: 0.2");

await $`git fetch --quiet --tags origin`.nothrow();
const tag = `v${version}`;
const count = await $`git rev-list --count ${tag}`.quiet().nothrow();
if (count.exitCode !== 0) throw new Error(`no tag ${tag}`);
const versionCode = Number(count.text().trim());
const sha = (await $`git rev-parse --short ${tag}^{commit}`.text()).trim();
// a hotfix tag on release/x.y reuses main's commit counts, so Play's build with that number may be main's code
if (
  (await $`git merge-base --is-ancestor ${tag} origin/main`.nothrow())
    .exitCode !== 0
)
  throw new Error(
    `${tag} (${sha}) isn't on main, so Play's build ${versionCode} may be other code: promote hotfixes in Play Console`,
  );

const describe = (releases: Release[]) =>
  releases
    .map(
      (r) =>
        `${r.name ?? "?"} [${r.versionCodes?.join(", ")}] ${r.status}${r.userFraction ? ` ${Math.round(r.userFraction * 100)}%` : ""}`,
    )
    .join("; ") || "nothing";

const edit = await openEdit();
let committed = false;
try {
  // the weekly build may have replaced it on internal testing since, but Play keeps every uploaded bundle
  if (!(await edit.bundles()).includes(versionCode))
    throw new Error(
      `Play has no build ${versionCode} (${tag}, ${sha}): run android-play.yml for the tag first`,
    );
  console.log(`production now: ${describe(await edit.track("production"))}`);

  const release: Release = {
    name: `${version} (${versionCode})`,
    versionCodes: [String(versionCode)],
    status: rollout === null ? "completed" : "inProgress",
    ...(rollout !== null && { userFraction: rollout }),
    releaseNotes: releaseNotes(version),
  };
  await edit.setTrack("production", [release]);
  await edit.validate().catch((error) => {
    if (!String(error).includes("PERMISSION_DENIED")) throw error;
    throw new Error(
      `busu-play-upload can't release to production: give it "Release to production, exclude devices, and use Play App Signing" for Busu in Play Console → Users and permissions\n${error}`,
    );
  });
  console.log(`production after: ${describe([release])} (Play validated it)`);

  if (!values.confirm) {
    console.log("dry run: nothing sent. --confirm sends it to production");
  } else {
    const outcome = await edit.commit();
    committed = true;
    console.log(
      outcome === "held"
        ? HELD
        : "sent for review: once Google approves it, publish it in Play Console → Publishing overview",
    );
  }
} finally {
  if (!committed)
    await edit
      .discard()
      .then(() => console.log("edit dropped: nothing changed on Play"))
      .catch((error) => console.error(`couldn't drop the edit: ${error}`));
}
