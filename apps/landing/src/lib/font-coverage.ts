import { readFileSync } from "node:fs";
import { decodeHTMLStrict } from "entities";
import { create } from "fontkitten";

const FONT = new URL("../assets/fonts/intern-latin.woff2", import.meta.url);

// Intern never drew these, not even in the full file: devices show them in their own font
export const NOT_IN_INTERN = "→⋯";

export function fontCharacters(file: string | URL = FONT): Set<string> {
  const font = create(readFileSync(file));
  if (font.isCollection) throw new Error(`${file} holds several fonts`);
  return new Set(font.characterSet.map((code) => String.fromCodePoint(code)));
}

/** Characters in `text` the site's font can't draw, each listed once. */
export function missingCharacters(text: string, drawn: Set<string>): string[] {
  return [...new Set(text)].filter(
    (char) =>
      !/\p{Cc}/u.test(char) &&
      !drawn.has(char) &&
      !NOT_IN_INTERN.includes(char),
  );
}

const codePoint = (hex: string) => {
  const code = Number.parseInt(hex, 16);
  return code <= 0x10ffff ? String.fromCodePoint(code) : "";
};

const decodeCss = (source: string) =>
  source.replace(/\\([\da-f]{1,6})\s?/gi, (_, hex) => codePoint(hex));

/** Source with escapes written out: &hearts; and &#9733; in HTML, \u2605 and \u{2605} in scripts, \2605 in CSS. */
export function decodeEscapes(source: string, file: string): string {
  if (file.endsWith(".css")) return decodeCss(source);
  return (
    source
      .replace(/<style\b[^>]*>.*?<\/style>/gis, decodeCss)
      // a surrogate pair is two \uXXXX in a row, which join back into one character
      .replace(/\\u(?:\{([\da-f]{1,6})\}|([\da-f]{4}))/gi, (_, long, short) =>
        codePoint(long ?? short),
      )
      // `a&&mu;` in a minified script is a variable, not μ
      .replace(/(?<!&)&#?\w+;/g, (entity) => decodeHTMLStrict(entity))
  );
}

export interface PageFile {
  file: string;
  text: string;
}

const TIMETABLE_PAGE = /^(orar|en\/timetables)\//;

/**
 * Characters the font lacks, each with the first file that uses it. `data` ones are only on timetable
 * pages and nowhere in our source, so CTP or Tranzy wrote them; the rest are our own `copy`.
 */
export function uncovered(
  built: PageFile[],
  source: PageFile[],
  drawn: Set<string>,
): { copy: Map<string, string>; data: Map<string, string> } {
  const collect = (files: PageFile[]) => {
    const found = new Map<string, string>();
    for (const { file, text } of files)
      for (const char of missingCharacters(decodeEscapes(text, file), drawn))
        if (!found.has(char)) found.set(char, file);
    return found;
  };
  const ours = collect(source);
  const copy = collect(built.filter(({ file }) => !TIMETABLE_PAGE.test(file)));
  const data = new Map<string, string>();
  for (const [char, file] of collect(
    built.filter(({ file }) => TIMETABLE_PAGE.test(file)),
  )) {
    if (copy.has(char)) continue;
    (ours.has(char) ? copy : data).set(char, file);
  }
  return { copy, data };
}
