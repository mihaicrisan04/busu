import type { Text } from "../../core/copy";
import { post } from "../post";

// 1.1.0 captures from 2026-10-28 (assets/app-store/raw-1.1/INDEX.md); same file names in both locales
const screen = (name: string): Text => ({
  ro: `app-store/raw-1.1/ro/light/${name}`,
  en: `app-store/raw-1.1/en/light/${name}`,
});

// a product showcase: the screens carry it, every slide has one short title
const intro = post({
  slug: "2026-10-intro",
  locales: ["ro", "en"],
  phones: "full",
  slides: [
    {
      layout: "cover",
      hook: {
        ro: "Autobuzele din Cluj, live.",
        en: "Every bus in Cluj, live.",
      },
      visual: {
        kind: "phone",
        screen: screen("01-live-bus.png"),
      },
    },
    {
      layout: "content",
      title: {
        ro: "Toate autobuzele, pe hartă.",
        en: "Every bus, on the map.",
      },
      visual: {
        kind: "phone",
        screen: screen("02-map-busy.png"),
      },
    },
    {
      layout: "content",
      title: { ro: "Traseul fiecărei linii.", en: "Every line's route." },
      visual: {
        kind: "phone",
        screen: screen("03-line-route.png"),
      },
    },
    {
      layout: "content",
      title: { ro: "Orarul complet.", en: "Full timetables." },
      visual: {
        kind: "phone",
        screen: screen("04-timetable.png"),
      },
    },
    {
      layout: "content",
      kicker: { ro: "Bonus", en: "Bonus" },
      title: { ro: "Liniile tale favorite.", en: "Your favourite lines." },
      visual: {
        kind: "phone",
        screen: screen("05-favourites.png"),
      },
    },
    {
      layout: "content",
      kicker: { ro: "Bonus", en: "Bonus" },
      title: {
        ro: "Reminder vinerea, când e gratuit.",
        en: "A reminder on free Fridays.",
      },
      visual: {
        kind: "phone",
        screen: screen("06-vinerea-verde.png"),
      },
    },
    {
      layout: "cta",
      lead: {
        ro: "Gratuită, fără cont, fără reclame.",
        en: "Free, no account, no ads.",
      },
    },
  ],
  caption: {
    ro: "Autobuzele din Cluj, live 🚌\n\nHarta cu toate autobuzele, traseul fiecărei linii și orarul complet. Plus liniile tale favorite și un reminder vinerea, când transportul e gratuit.\n\nGratuită, fără cont, fără reclame.\nApp Store: {link}",
    en: "Every bus in Cluj, live 🚌\n\nA map with every bus, each line's route and full timetables. Plus your favourite lines and a reminder on Fridays, when transport is free.\n\nFree, no account, no ads.\nApp Store: {link}",
  },
});

export default intro;
