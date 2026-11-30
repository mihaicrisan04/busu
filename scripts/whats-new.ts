// Bundles every release's `highlights` into the apps' What's New feed (BUSU-25).
// The landing content schema validates the highlights themselves.
//   bun scripts/whats-new.ts           write the feed into both apps
//   bun scripts/whats-new.ts --check   fail if a bundled feed is stale, an app misses an id, or a tab is too long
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
  WHATS_NEW_ACTIONS,
  WHATS_NEW_CHIPS,
  WHATS_NEW_GRAPHICS,
  WHATS_NEW_ICONS,
  WHATS_NEW_TAB_MAX,
} from "../apps/landing/src/release-notes";

const OUTPUTS = [
  "apps/ios/Sources/Resources/whats-new.json",
  "apps/android/app/src/main/assets/whats-new.json",
];
const WHATS_NEW =
  "apps/android/app/src/main/kotlin/com/mihaicrisan/busucluj/feature/whatsnew";
const caseLine = (id: string) => new RegExp(`^\\s*case ${id}$`, "m");
const whenBranch = (id: string) => `"${id}" ->`;
// where each app maps an id, and how that mapping reads in its source
const ID_SOURCES = [
  {
    file: "apps/ios/Sources/Views/WhatsNew/WhatsNewGraphic.swift",
    ids: WHATS_NEW_ICONS,
    kind: "icon",
    has: (id: string) => `"${id}": "`,
  },
  {
    file: "apps/ios/Sources/Views/WhatsNew/WhatsNewGraphic.swift",
    ids: WHATS_NEW_GRAPHICS,
    kind: "graphic",
    has: caseLine,
  },
  {
    file: "apps/ios/Sources/Models/WhatsNew.swift",
    ids: [...WHATS_NEW_CHIPS, ...WHATS_NEW_ACTIONS],
    kind: "chip or action",
    has: caseLine,
  },
  {
    file: `${WHATS_NEW}/WhatsNewIcons.kt`,
    ids: WHATS_NEW_ICONS,
    kind: "icon",
    has: (id: string) => `"${id}" to `,
  },
  {
    file: `${WHATS_NEW}/WhatsNewGraphic.kt`,
    ids: WHATS_NEW_GRAPHICS,
    kind: "graphic",
    has: whenBranch,
  },
  {
    file: `${WHATS_NEW}/WhatsNew.kt`,
    ids: [...WHATS_NEW_CHIPS, ...WHATS_NEW_ACTIONS],
    kind: "chip or action",
    has: whenBranch,
  },
];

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

for (const { file, ids, kind, has } of ID_SOURCES) {
  const source = readFileSync(file, "utf8");
  for (const id of ids) {
    const pattern = has(id);
    const found =
      typeof pattern === "string"
        ? source.includes(pattern)
        : pattern.test(source);
    if (!found) problems.push(`${file} has no ${kind} "${id}"`);
  }
}

for (const { version, highlights } of releases) {
  for (const item of highlights?.items ?? []) {
    const tabs = [item.tab, item.android?.tab].flatMap((tab) =>
      Object.entries(tab ?? {}),
    );
    for (const [locale, tab] of tabs) {
      if (tab.length > WHATS_NEW_TAB_MAX)
        problems.push(
          `releases/${version}.yml: tab "${tab}" (${locale}) is over ${WHATS_NEW_TAB_MAX} characters`,
        );
    }
  }
}

if (problems.length) {
  console.error(problems.join("\n"));
  process.exit(1);
}
