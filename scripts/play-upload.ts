// Builds the signed AAB of this checkout and releases it on Play's internal testing track,
// with the RO and EN notes from releases/<version>.yml.
//   mise run android:upload
// Play auth and edits: scripts/play.ts.

import { existsSync } from "node:fs";
import { $ } from "bun";
import { strippedConstructors } from "./lib/r8-mapping";
import { appVersion } from "./lib/release";
import { HELD, openEdit, releaseNotes } from "./play";

const TRACK = "internal";
const ANDROID = "apps/android/app";
const AAB = `${ANDROID}/build/outputs/bundle/release/app-release.aab`;
const MAPPING = `${ANDROID}/build/outputs/mapping/release/mapping.txt`;

const version = appVersion("android");
if (!version) throw new Error("no versionName in build.gradle.kts");
if ((await $`git status --porcelain`.text()).trim())
  throw new Error("uncommitted changes: Play builds come from commits only");
const versionCode = Number((await $`git rev-list --count HEAD`.text()).trim());
const sha = (await $`git rev-parse --short HEAD`.text()).trim();
// versionCode = commit count is one commit per number only along main; a release branch reuses main's numbers
const onMain =
  (await $`git merge-base --is-ancestor HEAD origin/main`.nothrow())
    .exitCode === 0;

const edit = await openEdit();

const uploaded = (await edit.bundles()).includes(versionCode);
if (uploaded && !onMain)
  throw new Error(
    `Play already has build ${versionCode} and ${sha} isn't on main, so it may be other code: this commit needs another versionCode`,
  );
if (uploaded)
  console.log(`build ${versionCode} is already on Play, reusing it`);
else {
  if ((await $`mise run android:bundle`.nothrow()).exitCode !== 0)
    throw new Error("android:bundle failed");
  if (!existsSync(MAPPING)) throw new Error(`no R8 mapping at ${MAPPING}`);
  const stripped = strippedConstructors(await Bun.file(MAPPING).text());
  if (stripped.length)
    throw new Error(
      `R8 stripped the constructor of ${stripped.join(", ")}, so home screen widgets would never draw: keep it in ${ANDROID}/proguard-rules.pro`,
    );
  console.log(`uploading build ${versionCode} of ${version}`);
  await edit.uploadBundle(Bun.file(AAB), Bun.file(MAPPING), versionCode);
}

await edit.setTrack(TRACK, [
  {
    name: `${version} (${versionCode})`,
    versionCodes: [String(versionCode)],
    status: "completed",
    releaseNotes: releaseNotes(version, `Build ${sha}`),
  },
]);

if ((await edit.commit()) === "held") console.log(HELD);
console.log(`build ${versionCode} of ${version} is on Play ${TRACK} testing`);
