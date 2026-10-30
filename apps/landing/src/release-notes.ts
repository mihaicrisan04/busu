// Store text for a release, shared by the content schema and scripts/release-notes.ts.
export type Locale = "ro" | "en";
export type Platform = "ios" | "android";
export type ReleaseNotes = {
  version: string;
  released: Date | null;
  platforms: Platform[];
  notes: Record<Locale, string[]>;
  play?: Record<Locale, string>;
  testers?: Partial<Record<Locale, string>>;
  highlights?: Highlights;
};

// The in-app What's New sheet (BUSU-25): a few curated items, not the store notes.
// Each app maps these ids to its own glyphs and heroes; `bun scripts/whats-new.ts --check`
// fails when the iOS app is missing one. A new custom hero adds its id here.
export const WHATS_NEW_HEROES = ["bus", "postage", "seal", "ticket"] as const;
export const WHATS_NEW_ICONS = [
  "locate",
  "stop",
  "favorite",
  "night",
  "language",
  "timetable",
  "map",
  "bus",
  "notification",
  "widget",
  "ticket",
  "offline",
  "search",
  "settings",
  "new",
] as const;
export const WHATS_NEW_MAX_ITEMS = 4;

export type WhatsNewIcon = (typeof WHATS_NEW_ICONS)[number];
export type Highlights = {
  // missing draws the default stamp
  hero?: (typeof WHATS_NEW_HEROES)[number];
  items: {
    icon: WhatsNewIcon;
    title: Record<Locale, string>;
    body: Record<Locale, string>;
  }[];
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
