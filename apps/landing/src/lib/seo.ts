// Per-line search snippets. Each line gets the richest title and description
// that still fit Google's result widths, so the line number, mode and "Cluj"
// always show and the terminals show whenever they fit.
import { fill, type Locale, t } from "../i18n";
import { type Line, lineDays, lineTerminals } from "./transit";

// Google cuts titles at ~600px (Arial 20px) and descriptions at ~920px
// (Arial 14px); widths here are Arial advance widths in em, close enough to
// pick between variants
export const TITLE_PX = 600;
export const DESCRIPTION_PX = 920;
const NARROW = new Set("ijlt.,:;'|!()[]f r".split(""));
const WIDE = new Set("mwMW".split(""));

export function textWidth(text: string, sizePx: number): number {
  let em = 0;
  for (const ch of text.normalize("NFD").replace(/\p{Diacritic}/gu, "")) {
    if (NARROW.has(ch)) em += 0.28;
    else if (WIDE.has(ch)) em += 0.86;
    else if (/[A-Z]/.test(ch)) em += 0.68;
    else if (/[0-9–—]/.test(ch)) em += 0.556;
    else em += 0.52;
  }
  return Math.round(em * sizePx);
}

const firstFitting = (candidates: string[], maxPx: number, sizePx: number) =>
  candidates.find((c) => textWidth(c, sizePx) <= maxPx) ??
  candidates.at(-1) ??
  "";

// "Disp. Clăbucet" → "Clăbucet": the depot prefix is the first thing to go
const withoutDepot = (name: string) => name.replace(/^Disp\.\s*/, "");

export function lineSeo(
  line: Line,
  locale: Locale,
): { title: string; description: string } {
  const tt = t(locale).timetables;
  const seo = tt.seo;
  const [first] = line.directions;
  const [from, to] = lineTerminals(line);
  // Romanian lowercases the mode everywhere; English capitalises it to open a title
  const modeName = tt.modes[line.mode];
  const mode = locale === "ro" ? modeName.toLocaleLowerCase("ro") : modeName;
  const modeInText = modeName.toLocaleLowerCase(locale);
  const n = line.shortName;

  const title = firstFitting(
    [
      fill(seo.title, { mode, n, from, to }),
      fill(seo.title, {
        mode,
        n,
        from: withoutDepot(from),
        to: withoutDepot(to),
      }),
      fill(seo.titleShort, { mode, n }),
    ],
    TITLE_PX,
    20,
  );

  const days = lineDays(line);
  const daysNote = !days.includes("lv")
    ? seo.days.weekendOnly
    : days.includes("s") && days.includes("d")
      ? seo.days.weekend
      : days.includes("s")
        ? seo.days.saturday
        : seo.days.weekdays;
  const firstDay = days.find((day) => first.departures[day]) ?? days[0];
  const times = first.departures[firstDay] ?? [];
  // CTP's route name carries the towns metropolitan riders search for
  // ("Bucium - Floresti Cetate"), so it leads whenever it fits
  const base = {
    n,
    mode: modeInText,
    from,
    to,
    first: times[0] ?? "",
    last: times.at(-1) ?? "",
  };
  const description = firstFitting(
    [
      fill(seo.description, {
        ...base,
        route: `, ${line.longName}`,
        days: daysNote,
      }),
      fill(seo.description, { ...base, route: `, ${line.longName}`, days: "" }),
      fill(seo.description, { ...base, route: "", days: daysNote }),
      fill(seo.description, { ...base, route: "", days: "" }),
    ],
    DESCRIPTION_PX,
    14,
  );

  return { title, description };
}
