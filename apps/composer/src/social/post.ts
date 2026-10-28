// A social post is written once as a list of slides at the 1080×1440 feed size.
// Every platform renders from the same slides: see `frames` and `platforms`.

export type Locale = "ro" | "en";
// RO is the default; EN is filled in only for posts that also ship in English
export type Text = { ro: string; en?: string };

export type Tone = "light" | "brand" | "dark";

export type Visual =
  // a real app screen in a phone frame rising from the bottom edge; path under assets/
  | { kind: "phone"; screen: Text }
  // the landing's bus or tram glyph, tinted with the accent
  | { kind: "glyph"; mode: "bus" | "tram" }
  // the bu/su app icon
  | { kind: "icon" }
  // a cutout image without a background; path under assets/
  | { kind: "image"; src: string };

export type Slide =
  | { layout: "cover"; hook: Text; sub?: Text; visual?: Visual; tone?: Tone }
  | { layout: "setup"; lines: Text[]; tone?: Tone }
  | {
      layout: "content";
      kicker?: Text;
      title: Text;
      body?: Text[];
      visual?: Visual;
      tone?: Tone;
    }
  | {
      layout: "number";
      title?: Text;
      value: Text;
      unit?: Text;
      caption?: Text;
      tone?: Tone;
    }
  | { layout: "list"; title: Text; items: Text[]; tone?: Tone }
  // the closer: a lead line, "link în bio" and the app icon (or another visual)
  | { layout: "cta"; lead: Text; keyword?: Text; visual?: Visual; tone?: Tone }
  // a deadpan lowercase one-liner over a visual, Papanca's meme format
  | { layout: "meme"; line: Text; visual?: Visual; tone?: Tone }
  // the meme closer: one line and the app icon, no link
  | { layout: "end"; line: Text; tone?: Tone };

// how phone visuals sit on the slide: bleeding off the bottom edge, the whole phone, or the bare screen
export type PhoneStyle = "bleed" | "full" | "bare";

export interface Post {
  slug: string;
  locales: Locale[];
  slides: Slide[];
  phones?: PhoneStyle;
  // "{link}" becomes "link în bio" or the App Store URL, depending on the platform
  caption: Text;
  // which slides X gets (0-based), at most 4; defaults to the first three plus the last
  xPick?: number[];
}

export const post = (p: Post) => p;

export const APP_STORE_URL = "https://apps.apple.com/app/id6826124052";
export const HANDLE = "@busucluj";

export const frames = {
  feed: { width: 1080, height: 1440 },
  // TikTok photo mode is 9:16: the feed slide sits high, clear of the caption and action rail
  tiktok: { width: 1080, height: 1920, slideTop: 120 },
} as const;
export type Frame = keyof typeof frames;

export interface Platform {
  label: string;
  frame: Frame;
  maxSlides: number;
  link: "bio" | "inline";
  captionLimit?: number;
}

export const platforms = {
  instagram: {
    label: "Instagram",
    frame: "feed",
    maxSlides: 20,
    link: "bio",
    captionLimit: 2200,
  },
  tiktok: {
    label: "TikTok",
    frame: "tiktok",
    maxSlides: 35,
    link: "bio",
    captionLimit: 4000,
  },
  threads: {
    label: "Threads",
    frame: "feed",
    maxSlides: 20,
    link: "inline",
    captionLimit: 500,
  },
  facebook: { label: "Facebook", frame: "feed", maxSlides: 20, link: "inline" },
  x: {
    label: "X",
    frame: "feed",
    maxSlides: 4,
    link: "inline",
    captionLimit: 280,
  },
} satisfies Record<string, Platform>;
export type PlatformId = keyof typeof platforms;

export function text(value: Text, locale: Locale) {
  const out = value[locale];
  if (out === undefined)
    throw new Error(`missing ${locale} copy: "${value.ro}"`);
  return out;
}

export function slidesFor(p: Post, id: PlatformId) {
  const all = p.slides.map((_, i) => i);
  if (id !== "x") return all.slice(0, platforms[id].maxSlides);
  const last = all.length - 1;
  return p.xPick ?? [...all.slice(0, Math.min(3, last)), last];
}

const BIO: Record<Locale, string> = { ro: "link în bio", en: "link in bio" };

// over the platform's limit, the caption keeps only its hook and its closing paragraph
export function captionFor(p: Post, id: PlatformId, locale: Locale) {
  const platform: Platform = platforms[id];
  const link = platform.link === "bio" ? BIO[locale] : APP_STORE_URL;
  const full = text(p.caption, locale).replaceAll("{link}", link);
  if (!platform.captionLimit || full.length <= platform.captionLimit)
    return full;
  const paragraphs = full.split("\n\n");
  const short = [paragraphs[0], paragraphs.at(-1)].join("\n\n");
  if (short.length > platform.captionLimit)
    throw new Error(
      `${p.slug}: the ${platform.label} caption is ${short.length} characters, over ${platform.captionLimit}`,
    );
  return short;
}
