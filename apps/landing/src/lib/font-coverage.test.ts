import { describe, expect, it } from "vitest";
import { strings } from "../i18n";
import {
  decodeEscapes,
  fontCharacters,
  missingCharacters,
  NOT_IN_INTERN,
  uncovered,
} from "./font-coverage";

const drawn = fontCharacters();
const full = fontCharacters(
  new URL("../assets/fonts/intern-variable.woff2", import.meta.url),
);

describe("the site's font", () => {
  it.each(["ro", "en"] as const)("draws every %s string", (locale) => {
    expect(missingCharacters(JSON.stringify(strings[locale]), drawn)).toEqual(
      [],
    );
  });

  it("draws the names, times and punctuation a page can bring", () => {
    const text =
      "Piața Mărăști ĂÂÎȘȚ ăâîșț şţ 05:40 „24B” “M26” ’ – — ‑ … · © €";
    expect(missingCharacters(text, drawn)).toEqual([]);
  });

  it("leaves to the device only what the full Intern lacks too", () => {
    expect([...NOT_IN_INTERN].filter((char) => full.has(char))).toEqual([]);
  });

  it("names a character it lacks once", () => {
    expect(missingCharacters("Győr → Bő\n", drawn)).toEqual(["ő"]);
  });
});

describe("decodeEscapes", () => {
  it.each([
    ["page.html", "&hearts;&#9733;&#x2605;&nbsp;", "♥★★\u00a0"],
    ["page.html", "<style>a::after{content:'\\2605'}</style>", "★"],
    ["page.html", "&amp;hearts;", "&hearts;"],
    ["script.js", String.raw`"\u2605\u{2605}\ud83d\ude8c"`, "★★🚌"],
    ["script.js", "a&&mu;", "a&&mu;"],
    ["site.css", 'a::after{content:"\\2605 x\\002605"}', "★x★"],
  ])("in %s reads %s", (file, source, text) => {
    expect(decodeEscapes(source, file)).toContain(text);
  });
});

describe("uncovered", () => {
  const line = { file: "orar/24/index.html", text: "<h1>Győr</h1>" };
  const chars = (
    built: Parameters<typeof uncovered>[0],
    source: Parameters<typeof uncovered>[1] = [],
  ) => {
    const { copy, data } = uncovered(built, source, drawn);
    return { copy: [...copy.keys()], data: [...data.keys()] };
  };

  it("blames timetable data for a character only timetable pages have", () => {
    expect(chars([line])).toEqual({ copy: [], data: ["ő"] });
  });

  it("blames our copy when the source or another page has it", () => {
    const ours = { copy: ["ő"], data: [] };
    expect(chars([line], [{ file: "Line.astro", text: "&#337;" }])).toEqual(
      ours,
    );
    expect(chars([line, { file: "index.html", text: "ő" }])).toEqual(ours);
  });
});
