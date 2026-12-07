// Google Play Developer API edits, shared by play-upload.ts and play-promote.ts.
// Auth: the JSON key of service account "busu-play-upload", kept at ~/.google-play/busu-play-upload.json
// (1Password: "Google Play API key (busu-play-upload)", Dev vault). In Play Console it may release Busu to
// testing tracks and to production.

import { createSign } from "node:crypto";
import { existsSync, readFileSync } from "node:fs";
import { homedir } from "node:os";
import { join } from "node:path";
import { type Locale, playText } from "../apps/landing/src/release-notes";
import { readReleaseNotes, releaseNotesPath } from "./lib/release";

const PACKAGE = "com.mihaicrisan.busucluj";
const API = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${PACKAGE}`;
const UPLOAD_API = `https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications/${PACKAGE}`;
const PLAY_LOCALES: Record<Locale, string> = { ro: "ro-RO", en: "en-US" };
const KEY_PATH = join(homedir(), ".google-play/busu-play-upload.json");

export type Release = {
  name?: string;
  versionCodes?: string[];
  status: "completed" | "inProgress" | "halted" | "draft";
  userFraction?: number;
  releaseNotes?: { language: string; text: string }[];
};

const base64url = (data: string | Buffer) =>
  Buffer.from(data).toString("base64url");

async function accessToken() {
  if (!existsSync(KEY_PATH))
    throw new Error(
      `no Play key at ${KEY_PATH}: save "Google Play API key (busu-play-upload)" from 1Password there`,
    );
  const key = JSON.parse(readFileSync(KEY_PATH, "utf8"));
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

/** Opens a Play edit: nothing reaches Play until `commit`, and `discard` drops it. */
export async function openEdit() {
  const token = await accessToken();
  const call = async (method: string, url: string, body?: unknown) => {
    const response = await fetch(url, {
      method,
      headers: {
        authorization: `Bearer ${token}`,
        "content-type":
          body instanceof Blob
            ? "application/octet-stream"
            : "application/json",
      },
      body:
        body === undefined || body instanceof Blob
          ? body
          : JSON.stringify(body),
    });
    const text = await response.text();
    if (!response.ok)
      throw new Error(
        `${method} ${url.replace(API, "").replace(UPLOAD_API, "")}: ${response.status} ${text}`,
      );
    return text ? JSON.parse(text) : null;
  };

  const { id } = await call("POST", `${API}/edits`, {});
  const edit = `${API}/edits/${id}`;
  return {
    bundles: async () =>
      ((await call("GET", `${edit}/bundles`)).bundles ?? []).map(
        (bundle: { versionCode: number }) => bundle.versionCode,
      ) as number[],
    uploadBundle: async (aab: Blob, mapping: Blob, versionCode: number) => {
      const upload = `${UPLOAD_API}/edits/${id}`;
      await call("POST", `${upload}/bundles?uploadType=media`, aab);
      await call(
        "POST",
        `${upload}/apks/${versionCode}/deobfuscationFiles/proguard?uploadType=media`,
        mapping,
      );
    },
    track: async (track: string) =>
      ((await call("GET", `${edit}/tracks/${track}`)).releases ??
        []) as Release[],
    setTrack: (track: string, releases: Release[]) =>
      call("PUT", `${edit}/tracks/${track}`, { track, releases }),
    validate: () => call("POST", `${edit}:validate`),
    discard: () => call("DELETE", edit),
    /** With other changes in review (declarations, listings, another release), Play refuses to send this
     * edit for review itself: it's then committed but held until Mihai sends everything in Publishing overview. */
    async commit(): Promise<"sent" | "held"> {
      try {
        await call("POST", `${edit}:commit`);
        return "sent";
      } catch (error) {
        if (!String(error).includes("changesNotSentForReview")) throw error;
        await call("POST", `${edit}:commit?changesNotSentForReview=true`);
        return "held";
      }
    },
  };
}

export const HELD =
  "Play holds it with other changes in review: send them all for review in Play Console → Publishing overview";

/** Play's RO and EN "What's new" from releases/<version>.yml, or `fallback` when the file doesn't exist. */
export function releaseNotes(version: string, fallback?: string) {
  const path = releaseNotesPath(version);
  const locales = Object.keys(PLAY_LOCALES) as Locale[];
  if (!existsSync(path)) {
    if (fallback === undefined)
      throw new Error(`no ${path}: Play needs the release notes`);
    return locales.map((locale) => ({
      language: PLAY_LOCALES[locale],
      text: fallback,
    }));
  }
  const notes = readReleaseNotes(version);
  return locales.map((locale) => ({
    language: PLAY_LOCALES[locale],
    text: playText(notes, locale),
  }));
}
