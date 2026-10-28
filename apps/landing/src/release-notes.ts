// Store text for a release, shared by the content schema and scripts/release-notes.ts.
export type Locale = "ro" | "en";
export type ReleaseNotes = {
  version: string;
  released: Date | null;
  platforms: ("ios" | "android")[];
  notes: Record<Locale, string[]>;
  play?: Record<Locale, string>;
  testers?: Partial<Record<Locale, string>>;
};

export const APP_STORE_LIMIT = 4000;
export const PLAY_LIMIT = 500;

export const bulletList = (lines: string[]) =>
  lines.map((line) => `- ${line}`).join("\n");

export const appStoreText = (release: ReleaseNotes, locale: Locale) =>
  bulletList(release.notes[locale]);

export const playText = (release: ReleaseNotes, locale: Locale) =>
  release.play?.[locale] ?? appStoreText(release, locale);

export const testFlightText = (release: ReleaseNotes, locale: Locale) =>
  [appStoreText(release, locale), release.testers?.[locale]]
    .filter(Boolean)
    .join("\n\n");
