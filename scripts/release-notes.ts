// Prints a release's notes for one surface, from releases/<version>.yml.
//   bun scripts/release-notes.ts <version> <appstore|play|testflight> <ro|en>
//   bun scripts/release-notes.ts <version> github
import { readFileSync } from "node:fs";
import {
  APP_STORE_LIMIT,
  appStoreText,
  bulletList,
  type Locale,
  PLAY_LIMIT,
  playText,
  type ReleaseNotes,
  testFlightText,
} from "../apps/landing/src/release-notes";

const [version, surface, locale] = process.argv.slice(2) as [
  string,
  string,
  Locale,
];
const release = Bun.YAML.parse(
  readFileSync(`releases/${version}.yml`, "utf8"),
) as ReleaseNotes;
// the landing build validates the full schema; this catches a YAML line that parsed as a map
if (
  ![...release.notes.ro, ...release.notes.en].every(
    (line) => typeof line === "string",
  )
) {
  console.error(`releases/${version}.yml: quote any note that contains ": "`);
  process.exit(1);
}

const surfaces: Record<string, { text: () => string; limit?: number }> = {
  appstore: {
    text: () => appStoreText(release, locale),
    limit: APP_STORE_LIMIT,
  },
  play: { text: () => playText(release, locale), limit: PLAY_LIMIT },
  testflight: {
    text: () => testFlightText(release, locale),
    limit: APP_STORE_LIMIT,
  },
  github: {
    text: () =>
      `${bulletList(release.notes.en)}\n\n**Română**\n\n${bulletList(release.notes.ro)}`,
  },
};

const target = surfaces[surface];
if (!target || (surface !== "github" && locale !== "ro" && locale !== "en")) {
  console.error(
    "usage: bun scripts/release-notes.ts <version> <appstore|play|testflight> <ro|en> | <version> github",
  );
  process.exit(2);
}
const text = target.text();
if (target.limit && text.length > target.limit) {
  console.error(
    `${surface} ${locale} is ${text.length} characters, over the ${target.limit} limit`,
  );
  process.exit(1);
}
console.log(text);
