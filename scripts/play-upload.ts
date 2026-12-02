// Builds the signed AAB of this checkout and releases it on Play's internal testing track,
// with the RO and EN notes from releases/<version>.yml.
//   mise run android:upload
// Auth: the JSON key of service account "busu-play-upload" (Release apps to testing tracks), kept at
// ~/.google-play/busu-play-upload.json (1Password: "Google Play API key (busu-play-upload)", Dev vault).

import { createSign } from "node:crypto";
import { existsSync, readFileSync } from "node:fs";
import { homedir } from "node:os";
import { join } from "node:path";
import { $ } from "bun";
import {
  type Locale,
  playText,
  type ReleaseNotes,
} from "../apps/landing/src/release-notes";

const PACKAGE = "com.mihaicrisan.busucluj";
const TRACK = "internal";
const ANDROID = "apps/android/app";
const AAB = `${ANDROID}/build/outputs/bundle/release/app-release.aab`;
const MAPPING = `${ANDROID}/build/outputs/mapping/release/mapping.txt`;
const PLAY_LOCALES: Record<Locale, string> = { ro: "ro-RO", en: "en-US" };
const API = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${PACKAGE}`;
const UPLOAD_API = `https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications/${PACKAGE}`;

const base64url = (data: string | Buffer) =>
  Buffer.from(data).toString("base64url");

async function accessToken(keyPath: string) {
  const key = JSON.parse(readFileSync(keyPath, "utf8"));
  const now = Math.floor(Date.now() / 1000);
  const unsigned = `${base64url(JSON.stringify({ alg: "RS256", typ: "JWT" }))}.${base64url(
    JSON.stringify({
      iss: key.client_email,
      scope: "https://www.googleapis.com/auth/androidpublisher",
      aud: key.token_uri,
      iat: now,
      exp: now + 3600,
    }),
  )}`;
  const signature = createSign("RSA-SHA256")
    .update(unsigned)
    .sign(key.private_key);
  const response = await fetch(key.token_uri, {
    method: "POST",
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${unsigned}.${base64url(signature)}`,
    }),
  });
  if (!response.ok)
    throw new Error(
      `Google sign-in: ${response.status} ${await response.text()}`,
    );
  return (await response.json()).access_token as string;
}

const keyPath = join(homedir(), ".google-play/busu-play-upload.json");
if (!existsSync(keyPath))
  throw new Error(
    `no Play key at ${keyPath}: save "Google Play API key (busu-play-upload)" from 1Password there`,
  );
const token = await accessToken(keyPath);

async function play(
  method: string,
  url: string,
  body?: unknown,
  type?: string,
) {
  const response = await fetch(url, {
    method,
    headers: {
      authorization: `Bearer ${token}`,
      "content-type": type ?? "application/json",
    },
    body:
      body === undefined || body instanceof Blob ? body : JSON.stringify(body),
  });
  const text = await response.text();
  if (!response.ok)
    throw new Error(
      `${method} ${url.replace(API, "").replace(UPLOAD_API, "")}: ${response.status} ${text}`,
    );
  return text ? JSON.parse(text) : null;
}

const version = readFileSync(`${ANDROID}/build.gradle.kts`, "utf8").match(
  /versionName = "([^"]+)"/,
)?.[1];
if (!version) throw new Error("no versionName in build.gradle.kts");
if ((await $`git status --porcelain`.text()).trim())
  throw new Error("uncommitted changes: Play builds come from commits only");
const versionCode = Number((await $`git rev-list --count HEAD`.text()).trim());
const sha = (await $`git rev-parse --short HEAD`.text()).trim();
// versionCode = commit count is one commit per number only along main; a release branch reuses main's numbers
const onMain =
  (await $`git merge-base --is-ancestor HEAD origin/main`.nothrow())
    .exitCode === 0;

const edit = await play("POST", `${API}/edits`, {});
const editUrl = `${API}/edits/${edit.id}`;

const { bundles = [] } = await play("GET", `${editUrl}/bundles`);
const uploaded = bundles.some(
  (b: { versionCode: number }) => b.versionCode === versionCode,
);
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
  console.log(`uploading build ${versionCode} of ${version}`);
  await play(
    "POST",
    `${UPLOAD_API}/edits/${edit.id}/bundles?uploadType=media`,
    Bun.file(AAB),
    "application/octet-stream",
  );
  await play(
    "POST",
    `${UPLOAD_API}/edits/${edit.id}/apks/${versionCode}/deobfuscationFiles/proguard?uploadType=media`,
    Bun.file(MAPPING),
    "application/octet-stream",
  );
}

const notesFile = `releases/${version}.yml`;
const releaseNotes = existsSync(notesFile)
  ? (Bun.YAML.parse(readFileSync(notesFile, "utf8")) as ReleaseNotes)
  : null;

await play("PUT", `${editUrl}/tracks/${TRACK}`, {
  track: TRACK,
  releases: [
    {
      name: `${version} (${versionCode})`,
      versionCodes: [String(versionCode)],
      status: "completed",
      releaseNotes: (Object.keys(PLAY_LOCALES) as Locale[]).map((locale) => ({
        language: PLAY_LOCALES[locale],
        text: releaseNotes ? playText(releaseNotes, locale) : `Build ${sha}`,
      })),
    },
  ],
});

// with other changes in review (declarations, listings), Play refuses to send this edit for review itself
try {
  await play("POST", `${editUrl}:commit`);
} catch (error) {
  if (!String(error).includes("changesNotSentForReview")) throw error;
  await play("POST", `${editUrl}:commit?changesNotSentForReview=true`);
  console.log(
    "Play holds this release with your other changes: send them for review in Publishing overview",
  );
}
console.log(`build ${versionCode} of ${version} is on Play ${TRACK} testing`);
