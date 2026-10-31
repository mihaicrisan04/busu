// Promo art next to the screenshots: the search-result mock (review aid),
// the Vinerea Verde In-App Event, featuring art, headers and the Play feature
// graphic and icon. Output is assets/app-store/promo/<kind>/[<locale>/]<slug>.png.
// Specs and sources: assets/app-store/README.md.

import type { Localized } from "./slides";

// The listing as App Store search shows it (subtitle max 30 chars).
export const listing = {
  name: "Busu Cluj",
  subtitle: {
    ro: "Autobuze și tramvaie, live",
    en: "Live buses, trams & timetables",
  } satisfies Localized,
};

// In-App Event metadata, only used by the search mock (name 30, short description 50 chars)
export const event = {
  badge: { ro: "EVENIMENT SPECIAL", en: "SPECIAL EVENT" } satisfies Localized,
  name: { ro: "Vinerea Verde", en: "Vinerea Verde" } satisfies Localized,
  description: {
    ro: "Vinerea mergi gratis cu autobuzul în Cluj",
    en: "Ride buses free every Friday in Cluj",
  } satisfies Localized,
};

// The textless transit-map illustration behind the event, featuring and Play art.
// The map is a square of side zoom × the canvas' longer edge, centred at
// (50 + x, 50 + y)% of the canvas. `numbers` puts line numbers in the badges.
export interface Art {
  variant: "network" | "vinerea-verde";
  numbers: boolean;
  zoom: number;
  x: number;
  y: number;
}

export type Scene =
  | { type: "search"; withEvent: boolean }
  | { type: "art"; art: Art }
  | { type: "header"; headline: Localized; screens: [Localized, Localized] }
  | { type: "play"; headline: Localized; art: Art }
  | { type: "icon" };

export interface Promo {
  kind: "search" | "event" | "featuring" | "header" | "play";
  slug: string;
  // output pixels; the page is laid out at width/scale × height/scale CSS px
  size: { width: number; height: number };
  scale: number;
  // textless art renders once for every locale
  localized: boolean;
  scene: Scene;
  // keep the alpha channel (the Play icon must be a 32-bit PNG); everything else is flattened
  alpha?: true;
}

const art = (variant: Art["variant"], overrides: Partial<Art> = {}): Art => ({
  variant,
  numbers: true,
  zoom: 1,
  x: 0,
  y: 0,
  ...overrides,
});

const shot = (ro: string, en: string): Localized => ({
  ro: `raw/ro/light/${ro}`,
  en: `raw/en/light/${en}`,
});

const tagline: Localized = {
  ro: "Toate autobuzele,\nlive pe hartă",
  en: "Every bus,\nlive on the map",
};

// Search mocks come last: they show the rendered slides and event card.
export const promos: Promo[] = [
  {
    kind: "event",
    slug: "vinerea-verde-card",
    size: { width: 3840, height: 2160 },
    scale: 2,
    localized: false,
    scene: { type: "art", art: art("vinerea-verde", { zoom: 0.95 }) },
  },
  {
    kind: "event",
    slug: "vinerea-verde-details",
    size: { width: 2160, height: 3840 },
    scale: 2,
    localized: false,
    scene: { type: "art", art: art("vinerea-verde", { zoom: 0.85, y: -14 }) },
  },
  {
    kind: "featuring",
    slug: "universal-5244x2950",
    size: { width: 5244, height: 2950 },
    scale: 2,
    localized: false,
    scene: { type: "art", art: art("network", { numbers: false }) },
  },
  {
    kind: "featuring",
    slug: "banner-4320x1080",
    size: { width: 4320, height: 1080 },
    scale: 2,
    localized: false,
    scene: { type: "art", art: art("network", { numbers: false, zoom: 0.55 }) },
  },
  // App Store Connect's header slot also takes 3840 × 1646 (and 5244 × 2950)
  {
    kind: "featuring",
    slug: "header-3840x1646",
    size: { width: 3840, height: 1646 },
    scale: 2,
    localized: false,
    scene: { type: "art", art: art("network", { numbers: false, zoom: 0.7 }) },
  },
  // App Store Connect's search-results slot: 3840 × 2560 or 1920 × 1280 (3:2)
  {
    kind: "featuring",
    slug: "search-3840x2560",
    size: { width: 3840, height: 2560 },
    scale: 2,
    localized: false,
    scene: { type: "art", art: art("network", { numbers: false, zoom: 0.9 }) },
  },
  {
    kind: "header",
    slug: "header-16x9",
    size: { width: 3840, height: 2160 },
    scale: 2,
    localized: true,
    scene: {
      type: "header",
      headline: tagline,
      screens: [
        shot("14-live-35-low.png", "13-live-35-low.png"),
        shot("28-schedules-favourites.png", "30-schedules-favourites.png"),
      ],
    },
  },
  {
    kind: "header",
    slug: "header-3x1",
    size: { width: 3000, height: 1000 },
    scale: 2,
    localized: true,
    scene: {
      type: "header",
      headline: tagline,
      screens: [
        shot("14-live-35-low.png", "13-live-35-low.png"),
        shot("28-schedules-favourites.png", "30-schedules-favourites.png"),
      ],
    },
  },
  {
    kind: "play",
    slug: "feature-graphic",
    size: { width: 1024, height: 500 },
    scale: 1,
    localized: true,
    scene: {
      type: "play",
      headline: tagline,
      art: art("network", { x: 18 }),
    },
  },
  // full-bleed square: Play applies its own rounded mask and shadow
  {
    kind: "play",
    slug: "icon",
    size: { width: 512, height: 512 },
    scale: 1,
    localized: false,
    scene: { type: "icon" },
    alpha: true,
  },
  {
    kind: "search",
    slug: "search-result",
    size: { width: 1206, height: 2622 },
    scale: 3,
    localized: true,
    scene: { type: "search", withEvent: false },
  },
  {
    kind: "search",
    slug: "search-result-event",
    size: { width: 1206, height: 2622 },
    scale: 3,
    localized: true,
    scene: { type: "search", withEvent: true },
  },
];

export const promoPath = (promo: Promo, locale?: string) =>
  [promo.kind, promo.localized ? locale : undefined, `${promo.slug}.png`]
    .filter(Boolean)
    .join("/");
