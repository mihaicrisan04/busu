// Release helpers behind the `release` skill (.agents/skills/release/SKILL.md).
//   bun scripts/release.ts status           what's unreleased and what has to ship with it
//   bun scripts/release.ts bump <x.y.z>     set both app versions and start releases/<x.y.z>.yml
import { existsSync, readFileSync, writeFileSync } from "node:fs";
import { $ } from "bun";

const IOS_PROJECT = "apps/ios/project.yml";
const ANDROID_GRADLE = "apps/android/app/build.gradle.kts";
// before, version, after: both patterns keep three groups so bump can swap the middle one
const IOS_VERSION = /^(\s*MARKETING_VERSION: )(\S+)()$/m;
const ANDROID_VERSION = /^(\s*versionName = ")([^"]+)(")$/m;

const git = async (...args: string[]) =>
  (await $`git ${args}`.quiet().nothrow().text()).trim();
const changed = async (from: string, to: string, path: string) =>
  (await git("diff", "--name-only", from, to, "--", path))
    .split("\n")
    .filter(Boolean);
const versionIn = (file: string, pattern: RegExp) =>
  readFileSync(file, "utf8").match(pattern)?.[2] ?? "?";
const isNewer = (a: string, b: string) => {
  const [x, y] = [a, b].map((v) => v.split(".").map(Number));
  for (let i = 0; i < 3; i++) if (x[i] !== y[i]) return x[i] > y[i];
  return false;
};
const line = (label: string, text: string) =>
  console.log(`${label.padEnd(11)}${text}`);
const list = (items: string[]) =>
  items.map((item) => `\n           ${item}`).join("");

async function status() {
  await $`git fetch --quiet --tags origin`.nothrow();
  const main = "origin/main";
  const lastTag = await git(
    "describe",
    "--tags",
    "--abbrev=0",
    "--match",
    "v*",
    main,
  );
  const lastVersion = lastTag.replace(/^v/, "");
  const ios = versionIn(IOS_PROJECT, IOS_VERSION);
  const android = versionIn(ANDROID_GRADLE, ANDROID_VERSION);

  line(
    "versions",
    `this checkout: ios ${ios} · android ${android} · last tag on main ${lastTag} (${await git("log", "-1", "--format=%h %cs", lastTag)})`,
  );
  if (ios !== android) line("", "⚠ ios and android versions differ");
  const next = isNewer(ios, lastVersion) ? ios : null;
  line(
    "next",
    next
      ? `${next} (bumped, not tagged yet)`
      : "not bumped: run release:bump <x.y.z> in the release PR",
  );

  const notesFile = `releases/${next ?? lastVersion}.yml`;
  line(
    "notes",
    existsSync(notesFile) ? `${notesFile}` : `${notesFile} missing`,
  );

  const commits = (await git("log", "--format=%h %s", `${lastTag}..${main}`))
    .split("\n")
    .filter(Boolean);
  line(
    "unreleased",
    `${commits.length} commit(s) on main since ${lastTag}${list(commits)}`,
  );

  // functions and schema; the apps only depend on what's deployed from here
  const backend = await changed(
    "deployed/prod",
    main,
    "packages/backend/convex",
  );
  line(
    "backend",
    backend.length
      ? `prod (deployed/prod ${await git("rev-parse", "--short", "deployed/prod")}) is behind main, deploy it before the apps reach users:${list(backend)}`
      : "prod runs the same functions and schema as main",
  );
  const infra = await changed("deployed/prod", main, "infra/convex");
  if (infra.length)
    line("infra", `infra/convex changed since the prod deploy:${list(infra)}`);

  const landing = await changed(lastTag, main, "apps/landing");
  const appStatus = JSON.parse(
    await git("show", `${main}:apps/landing/public/status.json`),
  );
  line(
    "landing",
    `${landing.length ? `${landing.length} file(s) changed since ${lastTag}` : "unchanged"} · status.json minVersion ios ${appStatus.minVersion?.ios} android ${appStatus.minVersion?.android}, maintenance ${appStatus.maintenance?.active ? "ON" : "off"}`,
  );

  const ci =
    await $`gh run list --workflow ci.yml --branch main --limit 1 --json conclusion,headSha --jq ${'.[0] // empty | "\\(.conclusion // "running") on \\(.headSha[0:8])"'}`
      .quiet()
      .nothrow()
      .text();
  line("ci", ci.trim() || "no ci run on main yet");
  const prs =
    await $`gh pr list --state open --json number,title --jq ${'.[] | "#\\(.number) \\(.title)"'}`
      .quiet()
      .nothrow()
      .text();
  const openPrs = prs.trim().split("\n").filter(Boolean);
  line(
    "open PRs",
    openPrs.length ? `${openPrs.length}${list(openPrs)}` : "none",
  );
}

function bump(version: string) {
  if (!/^\d+\.\d+\.\d+$/.test(version))
    throw new Error(`"${version}" is not x.y.z`);
  for (const [file, pattern] of [
    [IOS_PROJECT, IOS_VERSION],
    [ANDROID_GRADLE, ANDROID_VERSION],
  ] as const) {
    const text = readFileSync(file, "utf8");
    if (!pattern.test(text)) throw new Error(`no version line in ${file}`);
    writeFileSync(
      file,
      text.replace(
        pattern,
        (_, before, _old, after) => `${before}${version}${after}`,
      ),
    );
  }
  const notes = `releases/${version}.yml`;
  if (!existsSync(notes)) {
    // empty notes fail the landing build until they're written
    writeFileSync(
      notes,
      `version: ${version}\nreleased: null\nplatforms: [ios, android]\nnotes:\n  ro: []\n  en: []\n`,
    );
  }
  console.log(`ios and android are at ${version}; write the notes in ${notes}`);
}

const [command, argument] = process.argv.slice(2);
if (command === "status") await status();
else if (command === "bump" && argument) bump(argument);
else {
  console.error("usage: bun scripts/release.ts status | bump <x.y.z>");
  process.exit(2);
}
