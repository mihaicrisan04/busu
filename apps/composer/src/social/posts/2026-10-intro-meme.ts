import { post } from "../post";

const screen = (ro: string) => ({ ro: `app-store/raw/ro/light/${ro}` });

// the intro as Papanca-style memes: lowercase deadpan one-liners over real screens
export default post({
  slug: "2026-10-intro-meme",
  locales: ["ro"],
  phones: "full",
  slides: [
    {
      layout: "meme",
      line: { ro: "pov: nu mai alergi după 35" },
      visual: { kind: "phone", screen: screen("14-live-35-low.png") },
    },
    {
      layout: "meme",
      line: { ro: "tu, știind exact unde e fiecare autobuz din cluj" },
      visual: { kind: "phone", screen: screen("05-map-gheorgheni.png") },
    },
    {
      layout: "meme",
      line: { ro: "35 pleacă în 0 minute.\ntu: încă în pat." },
      visual: { kind: "phone", screen: screen("28-schedules-favourites.png") },
    },
    {
      layout: "meme",
      line: { ro: "orarul de pe stâlp vs orarul din buzunar" },
      visual: { kind: "phone", screen: screen("15-timetable-next-bus.png") },
    },
    {
      layout: "meme",
      line: { ro: "traseul lui 25, ca să știi unde cobori" },
      visual: { kind: "phone", screen: screen("33-line-25-map-low.png") },
    },
    {
      layout: "meme",
      line: { ro: "vinerea, când busu îți amintește că e gratis" },
      visual: {
        kind: "phone",
        screen: screen("09-friday-location-explainer.png"),
      },
    },
    {
      layout: "end",
      line: { ro: "urmărește-ne dacă și tu ai alergat după 35." },
    },
  ],
  caption: {
    ro: "pov: nu mai alergi după 35 ↓\n\nBusu Cluj îți arată autobuzele live, traseele și orarul complet. Gratuită, fără cont, fără reclame: {link}",
  },
});
