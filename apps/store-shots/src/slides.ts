// The App Store set, in upload order. Edit copy, swap screens or reorder
// entries here, then `mise run store:render`. Screens are paths under
// assets/app-store/; output is assets/app-store/<locale>/NN-slug.png.

export const locales = ["ro", "en"] as const;
export type Locale = (typeof locales)[number];
export type Localized = Record<Locale, string>;

export type Background = "mist" | "paper" | "lilac" | "trolleybus" | "tram";

interface SlideBase {
  slug: string;
  headline: Localized;
  subline?: Localized;
  background: Background;
}

export type Slide = SlideBase &
  (
    | { layout: "phone-low" | "phone-high"; screen: Localized }
    | { layout: "two-phones"; screens: [back: Localized, front: Localized] }
  );

// Copy can force a line break with "\n" where text-wrap: balance splits badly.
// Draws a Dynamic Island on the frame: simctl captures mostly come without one.
export const drawIsland = true;

const raw = (ro: string, en: string): Localized => ({
  ro: `raw/ro/light/${ro}`,
  en: `raw/en/light/${en}`,
});

const screens = {
  liveMap: raw("14-live-35-low.png", "13-live-35-low.png"),
  arrivals: raw("17-central-arrivals.png", "16-central-arrivals.png"),
  line: raw("21-line-25-tickets.png", "20-line-25-tickets.png"),
  schedules: raw("28-schedules-favourites.png", "30-schedules-favourites.png"),
  searchFavourites: raw("31-search-favourites.png", "31-search-favourites.png"),
  search: raw("20-search-25.png", "19-search-25.png"),
  stops: raw("25-line-25-stops-lower.png", "24-line-25-stops-lower.png"),
  vinereaVerde: raw("08-vinerea-verde.png", "06-vinerea-verde.png"),
};

export const slides: Slide[] = [
  {
    slug: "live-map",
    layout: "phone-low",
    background: "trolleybus",
    screen: screens.liveMap,
    headline: {
      ro: "Toate autobuzele, live pe hartă",
      en: "Every bus, live on the map",
    },
    subline: {
      ro: "Autobuze, tramvaie și troleibuze din tot Clujul, în timp real.",
      en: "Buses, trams and trolleybuses across Cluj, in real time.",
    },
  },
  {
    slug: "arrivals",
    layout: "phone-low",
    background: "lilac",
    screen: screens.arrivals,
    headline: { ro: "Știi când vine", en: "Know when it's coming" },
    subline: {
      ro: "Sosirile live din fiecare stație, în minute.",
      en: "Live arrivals at every stop, in minutes.",
    },
  },
  {
    slug: "line",
    layout: "phone-high",
    background: "mist",
    screen: screens.line,
    headline: {
      ro: "Orarul complet, la un tap",
      en: "Full timetable, one tap away",
    },
    subline: {
      ro: "Luni–vineri, sâmbătă și duminică, plus biletul prin SMS sau 24pay.",
      en: "Weekdays, Saturday and Sunday, plus a ticket by SMS or 24pay.",
    },
  },
  {
    slug: "favourites",
    layout: "two-phones",
    background: "trolleybus",
    screens: [screens.searchFavourites, screens.schedules],
    headline: { ro: "Liniile tale, primele", en: "Your lines, up top" },
    subline: {
      ro: "Favoritele stau sus, cu minutele până la următoarea plecare.",
      en: "Favorites stay first, with minutes to the next departure.",
    },
  },
  {
    slug: "line-search",
    layout: "phone-high",
    background: "mist",
    screen: screens.search,
    headline: { ro: "Tastezi linia, gata", en: "Type the line, done" },
    subline: {
      ro: "Cauți după număr și ajungi direct la ea.",
      en: "Search by number and jump straight to it.",
    },
  },
  {
    slug: "stops",
    layout: "phone-low",
    background: "mist",
    screen: screens.stops,
    headline: {
      ro: "Toate stațiile, pe traseu",
      en: "Every stop on the route",
    },
    subline: {
      ro: "Și liniile cu care faci legătura în fiecare stație.",
      en: "Plus the lines you can connect to at each stop.",
    },
  },
  {
    slug: "vinerea-verde",
    layout: "phone-high",
    background: "tram",
    screen: screens.vinereaVerde,
    headline: { ro: "Vinerea mergi gratis", en: "Ride free on Fridays" },
    subline: {
      ro: "E Vinerea Verde. Îți trimit eu un reminder dimineața să lași mașina acasă.",
      en: "It's Vinerea Verde. I'll remind you Friday morning to leave the car at home.",
    },
  },
];

export const fileName = (index: number, slide: Slide) =>
  `${String(index + 1).padStart(2, "0")}-${slide.slug}.png`;
