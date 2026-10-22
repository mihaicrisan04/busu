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
// Draws a Dynamic Island on the frame. Off while the raw captures have it baked in.
export const drawIsland = false;

const raw = (ro: string, en: string): Localized => ({
  ro: `raw/ro/light/${ro}`,
  en: `raw/en/light/${en}`,
});

const screens = {
  map: raw(
    "01-harta-live-markere-detaliate.png",
    "01-live-map-detailed-markers.png",
  ),
  line: raw("02-detalii-linie-live.png", "02-live-line-details.png"),
  timetable: raw("03-orar-complet.png", "03-full-timetable.png"),
  schedules: raw("04-orare.png", "04-schedules.png"),
  search: raw("05-cautare-linia-25.png", "05-line-search.png"),
  stops: raw("06-statii-si-favorita.png", "06-route-stops-favourite.png"),
  favourites: raw("07-favorite.png", "07-favourites.png"),
  route: raw(
    "08-traseu-complet-foaie-minima.png",
    "08-full-route-lowest-detent.png",
  ),
};

export const slides: Slide[] = [
  {
    slug: "live-map",
    layout: "phone-low",
    background: "trolleybus",
    screen: screens.map,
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
    slug: "live-line",
    layout: "phone-low",
    background: "mist",
    screen: screens.line,
    headline: {
      ro: "Linia ta,\nde la cap la cap",
      en: "Your line, end to end",
    },
    subline: {
      ro: "Traseul, direcția și vehiculele de pe linie, într-un singur loc.",
      en: "Route, direction and live vehicles, all in one place.",
    },
  },
  {
    slug: "timetable",
    layout: "phone-high",
    background: "mist",
    screen: screens.timetable,
    headline: {
      ro: "Orarul complet, la un tap",
      en: "Full timetable, one tap away",
    },
    subline: {
      ro: "Luni–vineri, sâmbătă și duminică, cu următoarea cursă marcată.",
      en: "Weekdays, Saturday and Sunday, with the next departure marked.",
    },
  },
  {
    slug: "departures",
    layout: "phone-low",
    background: "lilac",
    screen: screens.schedules,
    headline: { ro: "Știi când pleacă", en: "Know when it leaves" },
    subline: {
      ro: "Minutele până la următoarea plecare, pentru fiecare linie.",
      en: "Minutes to the next departure, for every line.",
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
      ro: "Vezi liniile din fiecare stație și salvezi linia cu o stea.",
      en: "See the lines at each stop, and save yours with a star.",
    },
  },
  {
    slug: "favourites",
    layout: "two-phones",
    background: "trolleybus",
    screens: [screens.stops, screens.favourites],
    headline: { ro: "Liniile tale, primele", en: "Your lines, up top" },
    subline: {
      ro: "Favoritele stau sus, cu următoarea plecare.",
      en: "Favorites stay first, with the next departure.",
    },
  },
  {
    slug: "vinerea-verde",
    layout: "phone-high",
    background: "tram",
    screen: screens.route,
    headline: { ro: "Vinerea mergi gratis", en: "Ride free on Fridays" },
    subline: {
      ro: "E Vinerea Verde. Îți trimit eu un reminder dimineața să lași mașina acasă.",
      en: "It's Vinerea Verde. I'll remind you Friday morning to leave the car at home.",
    },
  },
];

export const fileName = (index: number, slide: Slide) =>
  `${String(index + 1).padStart(2, "0")}-${slide.slug}.png`;
