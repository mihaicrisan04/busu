import { readFileSync } from "node:fs";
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
