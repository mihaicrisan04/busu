import { type Locale, timetablePath } from "../i18n";
import { lineMarkdownPath } from "./agent-docs";
import { lineSlug } from "./transit";

// Lines CTP withdrew and the line that took over their route. Their old pages
// redirect to the replacement's, which says what it replaced.
// `handedOver`: stops of the old routes CTP later moved from the replacement to
// another line.
export const RETIRED_LINES: {
  lines: string[];
  replacedBy: string;
  on: string;
  handedOver?: { stops: string[]; to: string; on: string };
}[] = [
  // https://ziardecluj.ro/ctp-cluj-napoca-suspenda-liniile-43-43b-si-45-ele-vor-fi-inlocuite-de-linia-49-cea-mai-lunga-linie-de-autobuz-din-oras-cu-54-de-statii/
  // https://radiorenasterea.ro/modificari-in-transportul-public-din-cluj-napoca/
  {
    lines: ["43", "43B", "45"],
    replacedBy: "49",
    on: "26.10.2026",
    handedOver: {
      stops: ["Hexagon", "Drum Făget", "Dacia Service", "Compexit"],
      to: "43P",
      on: "09.11.2026",
    },
  },
];

export const replacedLines = (shortName: string) =>
  RETIRED_LINES.find((r) => r.replacedBy === shortName);

const LOCALES: Locale[] = ["ro", "en"];

// Cloudflare `_redirects` rules: each retired page, with and without its
// trailing slash, moves permanently to the replacement's
export function redirectRules(): string[] {
  return RETIRED_LINES.flatMap(({ lines, replacedBy }) => {
    const to = lineSlug(replacedBy);
    return lines.flatMap((line) => {
      const from = lineSlug(line);
      return [
        ...LOCALES.flatMap((locale) => {
          const page = timetablePath(locale, to);
          const old = timetablePath(locale, from);
          return [`${old.slice(0, -1)} ${page} 301`, `${old} ${page} 301`];
        }),
        `${lineMarkdownPath({ slug: from })} ${lineMarkdownPath({ slug: to })} 301`,
      ];
    });
  });
}
