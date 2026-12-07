// What the release scripts share: the notes in releases/<version>.yml and where each app keeps its version.
import { readFileSync } from "node:fs";
import type { ReleaseNotes } from "../../apps/landing/src/release-notes";

// before, version, after: each pattern keeps three groups so release:bump can swap the middle one
export const APP_VERSIONS = {
  ios: {
    file: "apps/ios/project.yml",
    pattern: /^(\s*MARKETING_VERSION: )(\S+)()$/m,
  },
  android: {
    file: "apps/android/app/build.gradle.kts",
    pattern: /^(\s*versionName = ")([^"]+)(")$/m,
  },
};

export const appVersion = (app: keyof typeof APP_VERSIONS) => {
  const { file, pattern } = APP_VERSIONS[app];
  return readFileSync(file, "utf8").match(pattern)?.[2];
};

export const releaseNotesPath = (version: string) => `releases/${version}.yml`;

export const readReleaseNotes = (version: string) =>
  Bun.YAML.parse(
    readFileSync(releaseNotesPath(version), "utf8"),
  ) as ReleaseNotes;
