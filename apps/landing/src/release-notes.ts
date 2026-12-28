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

// The in-app What's New sheet (BUSU-25, BUSU-137): one page per item, a few curated
// changes, not the store notes. Each app maps these ids to its own glyphs, graphics,
// chips and actions; `bun scripts/whats-new.ts --check` fails when an app misses one.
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
// the picture on an item's page, built in each app from its real views
export const WHATS_NEW_GRAPHICS = [
  "homeScreen",
  "lockScreen",
  "station",
  "timetable",
  "stopsTimeline",
  "mapType",
  "stopLabel",
] as const;
// the chip over an item's text while the Busu+ gift runs: "Free until 8 March"
export const WHATS_NEW_CHIPS = ["gift", "inPlus"] as const;
// an item's secondary button; the apps own the labels
export const WHATS_NEW_ACTIONS = [
  "addWidget",
  "findStation",
  "paywall",
] as const;
export const WHATS_NEW_MAX_ITEMS = 4;
// an item's tab label, per language
export const WHATS_NEW_TAB_MAX = 16;

export type WhatsNewIcon = (typeof WHATS_NEW_ICONS)[number];
export type WhatsNewAction = (typeof WHATS_NEW_ACTIONS)[number];
type Text = Record<Locale, string>;
export type Highlights = {
  items: {
    icon: WhatsNewIcon;
    title: Text;
    body: Text;
    graphic?: (typeof WHATS_NEW_GRAPHICS)[number];
    tab?: Text;
    chip?: (typeof WHATS_NEW_CHIPS)[number];
    action?: WhatsNewAction;
    // Android's wording where the platforms differ, its tab and its after-gift copy
    android?: {
      title?: Text;
      body?: Text;
      tab?: Text;
      afterGift?: { title: Text; body: Text };
    };
    // once the gift is over: the copy, and the action for someone who bought nothing
    afterGift?: { title: Text; body: Text; action?: WhatsNewAction };
  }[];
};

export const NOTES_MAX_BULLETS = 9;
export const NOTE_MAX_LENGTH = 200;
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
