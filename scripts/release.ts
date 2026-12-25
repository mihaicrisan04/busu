// Release helpers behind the `release` skill (.agents/skills/release/SKILL.md).
//   bun scripts/release.ts status           what's unreleased and what has to ship with it
//   bun scripts/release.ts bump <x.y.z>     set both app versions (main moves to the next one right after a cut)
//   bun scripts/release.ts testflight <x.y.z>            What to Test on the tag's build
//   bun scripts/release.ts upload                        TestFlight build of this checkout (the iOS TestFlight workflow)
//   bun scripts/release.ts what-to-test                  wait for Apple to process that build, then set What to Test
//   bun scripts/release.ts submit <x.y.z> [--confirm]    version, What's New, build, phased release; review with --confirm
import { existsSync, mkdtempSync, readFileSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { $ } from "bun";
import {
  appStoreText,
  type Locale,
  testFlightText,
} from "../apps/landing/src/release-notes";
import {
  APP_VERSIONS,
  appVersion,
  readReleaseNotes,
  releaseNotesPath,
} from "./lib/release";

const git = async (...args: string[]) =>
  (await $`git ${args}`.quiet().nothrow().text()).trim();
const changed = async (from: string, to: string, path: string) =>
  (await git("diff", "--name-only", from, to, "--", path))
    .split("\n")
    .filter(Boolean);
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
  const ios = appVersion("ios") ?? "?";
  const android = appVersion("android") ?? "?";

  line(
    "versions",
    `this checkout: ios ${ios} · android ${android} · last tag on main ${lastTag} (${await git("log", "-1", "--format=%h %cs", lastTag)})`,
  );
  if (ios !== android) line("", "⚠ ios and android versions differ");
  const next = isNewer(ios, lastVersion) ? ios : null;
  line(
    "next",
    next
      ? `${next} (main's version, not tagged yet)`
      : `main is still on ${lastVersion}: move it to the next version with release:bump`,
  );

  const notesFile = releaseNotesPath(next ?? lastVersion);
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

// App Store Connect, through the asc CLI (auth: the "busu" key profile in the keychain).
// asc picks the app from ASC_APP_ID in mise.toml [env], so run these through mise.
const STORE_LOCALES: Record<Locale, string> = { ro: "ro", en: "en-US" };
// states where a version can still change and be (re)submitted
const EDITABLE_STATES = new Set([
  "PREPARE_FOR_SUBMISSION",
  "DEVELOPER_REJECTED",
  "REJECTED",
  "METADATA_REJECTED",
]);

async function asc(...args: string[]) {
  const result = await $`asc ${args} --output json`.quiet().nothrow();
  if (result.exitCode !== 0)
    throw new Error(
      `asc ${args.slice(0, 3).join(" ")}: ${result.stderr.toString().trim()}`,
    );
  const out = result.stdout.toString().trim();
  return out ? JSON.parse(out) : null;
}

// asc reads @file: for flag values, which keeps multi-line notes (and any "@") intact
const textFile = (text: string) => {
  const path = join(mkdtempSync(join(tmpdir(), "busu-notes-")), "notes.txt");
  writeFileSync(path, text);
  return `@file:${path}`;
};

async function findBuild(version: string, buildNumber: string) {
  const { data } = await asc(
    "builds",
    "list",
    "--version",
    version,
    "--build-number",
    buildNumber,
  );
  return data?.[0] as
    | { id: string; attributes: { processingState: string } }
    | undefined;
}

// the build uploaded from tag v<version>: its build number is the tag's commit count
async function tagBuild(version: string) {
  const buildNumber = await git("rev-list", "--count", `v${version}`);
  if (!buildNumber) throw new Error(`no tag v${version}`);
  const build = await findBuild(version, buildNumber);
  if (!build)
    throw new Error(
      `build ${buildNumber} of ${version} isn't in App Store Connect: the iOS TestFlight workflow uploads it from the tag`,
    );
  if (build.attributes.processingState !== "VALID")
    throw new Error(
      `build ${buildNumber} is ${build.attributes.processingState}: wait for Apple's processing`,
    );
  return { id: build.id, buildNumber };
}

async function setWhatToTest(
  buildId: string,
  text: (locale: Locale) => string,
) {
  const existing = await asc(
    "builds",
    "test-notes",
    "list",
    "--build-id",
    buildId,
  );
  const locales = new Set(
    existing.data.map(
      (note: { attributes: { locale: string } }) => note.attributes.locale,
    ),
  );
  for (const [locale, storeLocale] of Object.entries(STORE_LOCALES) as [
    Locale,
    string,
  ][]) {
    const action = locales.has(storeLocale) ? "update" : "create";
    await asc(
      "builds",
      "test-notes",
      action,
      "--build-id",
      buildId,
      "--locale",
      storeLocale,
      "--whats-new",
      textFile(text(locale)),
    );
  }
}

async function testflight(version: string) {
  const release = readReleaseNotes(version);
  const build = await tagBuild(version);
  await setWhatToTest(build.id, (locale) => testFlightText(release, locale));
  console.log(
    `build ${build.buildNumber}: What to Test set in ro and en-US. The internal group "Me" gets every build by itself.`,
  );
}

// The build this checkout makes: its number is the commit count, and a tag on it must match the app's version.
async function checkoutBuild() {
  const version = appVersion("ios") ?? "?";
  const buildNumber = await git("rev-list", "--count", "HEAD");
  const tag = await git(
    "describe",
    "--exact-match",
    "--tags",
    "--match",
    "v*",
    "HEAD",
  );
  if (tag && tag !== `v${version}`)
    throw new Error(`${tag} points at a commit whose version is ${version}`);
  return { version, buildNumber, tag };
}

// What the iOS TestFlight workflow runs on macOS: a TestFlight build of this checkout, uploaded once.
// A commit that was already uploaded (the release's QA build) is reused when it gets tagged, so the release ships the build that was tested.
async function upload() {
  const { version, buildNumber } = await checkoutBuild();

  if (await findBuild(version, buildNumber))
    console.log(
      `build ${buildNumber} of ${version} is already in App Store Connect, reusing it`,
    );
  else if ((await $`mise run ios:archive`.nothrow()).exitCode !== 0)
    throw new Error("ios:archive failed");
}

// The workflow's second half, on Linux because Apple's processing takes minutes and macOS ones cost ten times more:
// waits until Apple processed this checkout's build, then sets its What to Test.
async function whatToTest() {
  const { version, buildNumber, tag } = await checkoutBuild();

  let build = await findBuild(version, buildNumber);
  for (let wait = 0; build?.attributes.processingState !== "VALID"; wait++) {
    const state = build?.attributes.processingState ?? "not listed yet";
    if (state === "INVALID" || state === "FAILED")
      throw new Error(`build ${buildNumber} is ${state} in App Store Connect`);
    if (wait === 60)
      throw new Error(`build ${buildNumber} is still ${state} after 30 min`);
    console.log(
      `build ${buildNumber}: ${state}, waiting for Apple's processing`,
    );
    await Bun.sleep(30_000);
    build = await findBuild(version, buildNumber);
  }

  if (tag) {
    const release = readReleaseNotes(version);
    await setWhatToTest(build.id, (locale) => testFlightText(release, locale));
  } else {
    const since = await git(
      "describe",
      "--tags",
      "--abbrev=0",
      "--match",
      "v*",
      "HEAD",
    );
    const commits = await git(
      "log",
      "--format=- %s",
      "--max-count=30",
      `${since}..HEAD`,
    );
    const sha = await git("rev-parse", "--short", "HEAD");
    await setWhatToTest(build.id, () =>
      `Build of main at ${sha}. Changes since ${since}:\n${commits}`.slice(
        0,
        4000,
      ),
    );
  }
  console.log(
    `build ${buildNumber} of ${version} is on TestFlight${tag ? ` for ${tag}` : ""}`,
  );
}

async function submit(version: string, confirm: boolean) {
  const release = readReleaseNotes(version);
  const build = await tagBuild(version);
  const versions = (
    await asc("versions", "list", "--platform", "IOS", "--paginate")
  ).data as {
    id: string;
    attributes: {
      versionString: string;
      createdDate: string;
      appStoreState: string;
      releaseType: string;
    };
  }[];
  let current = versions.find((v) => v.attributes.versionString === version);
  if (!current) {
    const previous = versions.sort((a, b) =>
      b.attributes.createdDate.localeCompare(a.attributes.createdDate),
    )[0];
    // description, keywords and URLs carry over; What's New is this release's own
    await asc(
      "versions",
      "create",
      "--version",
      version,
      "--platform",
      "IOS",
      "--release-type",
      "MANUAL",
      "--copy-metadata-from",
      previous.attributes.versionString,
      "--exclude-fields",
      "whatsNew",
    );
    current = (
      await asc("versions", "list", "--platform", "IOS", "--version", version)
    ).data[0];
  }
  if (!current) throw new Error(`App Store version ${version} wasn't created`);
  const { appStoreState, releaseType } = current.attributes;
  if (!EDITABLE_STATES.has(appStoreState))
    throw new Error(
      `version ${version} is ${appStoreState}: it can't take a new submission`,
    );
  console.log(
    `version ${version}: ${appStoreState}, release type ${releaseType}`,
  );

  for (const [locale, storeLocale] of Object.entries(STORE_LOCALES) as [
    Locale,
    string,
  ][]) {
    await asc(
      "localizations",
      "update",
      "--version",
      current.id,
      "--locale",
      storeLocale,
      "--whats-new",
      textFile(appStoreText(release, locale)),
    );
  }
  console.log("What's New set in ro and en-US");

  await asc(
    "versions",
    "attach-build",
    "--version-id",
    current.id,
    "--build-id",
    build.id,
  );
  console.log(`build ${build.buildNumber} attached`);

  const phased = await asc(
    "versions",
    "phased-release",
    "view",
    "--version-id",
    current.id,
  );
  if (!phased?.data)
    await asc(
      "versions",
      "phased-release",
      "create",
      "--version-id",
      current.id,
    );
  console.log("phased release over 7 days is on");

  const review = await asc(
    "review",
    "submit",
    "--version-id",
    current.id,
    "--build-id",
    build.id,
    confirm ? "--confirm" : "--dry-run",
  );
  console.log(
    confirm
      ? "submitted for review"
      : "dry run, nothing submitted. Rerun with --confirm on Mihai's go:",
  );
  console.log(JSON.stringify(review, null, 2));
}

function bump(version: string) {
  if (!/^\d+\.\d+\.\d+$/.test(version))
    throw new Error(`"${version}" is not x.y.z`);
  for (const { file, pattern } of Object.values(APP_VERSIONS)) {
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
  console.log(`ios and android are at ${version}`);
}

const [command, argument, flag] = process.argv.slice(2);
if (command === "status") await status();
else if (command === "bump" && argument) bump(argument);
else if (command === "testflight" && argument) await testflight(argument);
else if (command === "upload") await upload();
else if (command === "what-to-test") await whatToTest();
else if (command === "submit" && argument)
  await submit(argument, flag === "--confirm");
else {
  console.error(
    "usage: bun scripts/release.ts status | bump <x.y.z> | testflight <x.y.z> | upload | what-to-test | submit <x.y.z> [--confirm]",
  );
  process.exit(2);
}
