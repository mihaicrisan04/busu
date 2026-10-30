// Bundles every release's `highlights` into the apps' What's New feed (BUSU-25).
// The landing content schema validates the highlights themselves.
//   bun scripts/whats-new.ts           write the feed into both apps
//   bun scripts/whats-new.ts --check   fail if a bundled feed is stale or the iOS app misses an id
import {
  existsSync,
  mkdirSync,
  readdirSync,
  readFileSync,
  writeFileSync,
} from "node:fs";
import { dirname } from "node:path";
import {
  type ReleaseNotes,
  WHATS_NEW_HEROES,
  WHATS_NEW_ICONS,
} from "../apps/landing/src/release-notes";

const OUTPUTS = [
  "apps/ios/Sources/Resources/whats-new.json",
  "apps/android/app/src/main/assets/whats-new.json",
];
const IOS_ICONS = "apps/ios/Sources/Views/WhatsNew/WhatsNewSheet.swift";
const IOS_HEROES = "apps/ios/Sources/Views/WhatsNew/WhatsNewHero.swift";

const releases = readdirSync("releases")
  .filter((file) => file.endsWith(".yml"))
  .map(
    (file) =>
      Bun.YAML.parse(readFileSync(`releases/${file}`, "utf8")) as ReleaseNotes,
  )
  .filter((release) => release.highlights)
  .sort((a, b) => Bun.semver.order(b.version, a.version));

const feed = `${JSON.stringify(
  {
    releases: releases.map(({ version, platforms, highlights }) => ({
      version,
      platforms,
      hero: highlights?.hero ?? null,
      items: highlights?.items,
    })),
  },
  null,
  2,
)}\n`;

if (!process.argv.includes("--check")) {
  for (const path of OUTPUTS) {
    mkdirSync(dirname(path), { recursive: true });
    writeFileSync(path, feed);
  }
  console.log(
    `What's New feed: ${releases.length} release(s) → ${OUTPUTS.join(", ")}`,
  );
  process.exit(0);
}

const problems = OUTPUTS.filter(
  (path) => !existsSync(path) || readFileSync(path, "utf8") !== feed,
).map((path) => `${path} is stale: run mise run release:whats-new`);

const iconSource = readFileSync(IOS_ICONS, "utf8");
for (const icon of WHATS_NEW_ICONS)
  if (!iconSource.includes(`"${icon}": "`))
    problems.push(`${IOS_ICONS} has no SF Symbol for icon "${icon}"`);

const heroSource = readFileSync(IOS_HEROES, "utf8");
for (const hero of WHATS_NEW_HEROES)
  if (!new RegExp(`^\\s*case ${hero}$`, "m").test(heroSource))
    problems.push(`${IOS_HEROES} has no case for hero "${hero}"`);

if (problems.length) {
  console.error(problems.join("\n"));
  process.exit(1);
}
