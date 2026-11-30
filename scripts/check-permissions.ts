// A new permission, usage string or entitlement also touches the privacy policy, help page
// and store listing (AGENTS.md → "Public copy"). This fails until the snapshot is updated on purpose.
//   bun scripts/check-permissions.ts <ios|android> [--update]
// android reads the merged manifest, so run `mise run android:build` first.
import { execFileSync } from "node:child_process";
import { existsSync, readFileSync, writeFileSync } from "node:fs";

type Platform = "ios" | "android";
const SNAPSHOT = "docs/compliance/permissions.json";
const MERGED_MANIFEST =
  "apps/android/app/build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml";

// tracked files only: gitignored build output holds copies of the entitlements
function entitlementFiles(dir: string): string[] {
  const out = execFileSync("git", ["ls-files", "--", `${dir}/*.entitlements`], {
    encoding: "utf8",
  });
  return out.split("\n").filter(Boolean);
}

function iosPermissions(): string[] {
  const entitlements = entitlementFiles("apps/ios").map((path) =>
    readFileSync(path, "utf8"),
  );
  const text = [
    readFileSync("apps/ios/project.yml", "utf8"),
    readFileSync("apps/ios/Sources/Info.plist", "utf8"),
    ...entitlements,
  ].join("\n");
  const keys =
    text.match(
      /NS\w+UsageDescription|UIBackgroundModes|com\.apple\.developer\.[\w.-]+|aps-environment/g,
    ) ?? [];
  return [...new Set(keys)].sort();
}

function androidPermissions(): string[] {
  if (!existsSync(MERGED_MANIFEST))
    throw new Error(
      `${MERGED_MANIFEST} is missing: run mise run android:build first`,
    );
  const manifest = readFileSync(MERGED_MANIFEST, "utf8");
  const names = [
    ...manifest.matchAll(/<uses-permission[^>]*android:name="([^"]+)"/g),
  ].map(([, name]) => name);
  // the app's own runtime-receiver permission is generated per applicationId, not a user-facing one
  return [
    ...new Set(
      names.filter(
        (name) => !name.endsWith(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"),
      ),
    ),
  ].sort();
}

const platform = process.argv[2] as Platform;
if (platform !== "ios" && platform !== "android") {
  console.error(
    "usage: bun scripts/check-permissions.ts <ios|android> [--update]",
  );
  process.exit(2);
}

const current = platform === "ios" ? iosPermissions() : androidPermissions();
const snapshot = JSON.parse(readFileSync(SNAPSHOT, "utf8")) as Record<
  Platform,
  string[]
>;

if (process.argv.includes("--update")) {
  snapshot[platform] = current;
  writeFileSync(SNAPSHOT, `${JSON.stringify(snapshot, null, 2)}\n`);
  console.log(`${SNAPSHOT}: ${platform} updated`);
  process.exit(0);
}

const added = current.filter((name) => !snapshot[platform].includes(name));
const removed = snapshot[platform].filter((name) => !current.includes(name));
if (added.length || removed.length) {
  for (const name of added) console.error(`+ ${name}`);
  for (const name of removed) console.error(`- ${name}`);
  console.error(
    `\n${platform} permissions changed. Update the privacy policy, help page and store listing if users see a difference, then run: bun scripts/check-permissions.ts ${platform} --update`,
  );
  process.exit(1);
}
console.log(`${platform} permissions match ${SNAPSHOT}`);
