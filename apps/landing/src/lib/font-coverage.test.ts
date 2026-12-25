import { describe, expect, it } from "vitest";
import { strings } from "../i18n";
import {
  fontCharacters,
  missingCharacters,
  NOT_IN_INTERN,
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
