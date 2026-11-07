import { describe, expect, test } from "vitest";
import { cleanStopName, lineKey, matchStops } from "./search";

const stops = [
  "P-ța M. Viteazul Sud",
  "Piața Mihai Viteazul Est Sosire",
  "Pintea Viteazul Sud",
  "P-ța Mărăști",
  "Haltă Mărăști",
  "M-Florești Cetate Pl.",
].map((stopName) => ({ stopName }));

const names = (query: string) =>
  matchStops(stops, query).map((s) => s.stopName);

describe("matchStops", () => {
  test("reads P-ța and initials the way riders type them", () => {
    expect(names("Piata Mihai Viteazu").sort()).toEqual([
      "P-ța M. Viteazul Sud",
      "Piața Mihai Viteazul Est Sosire",
    ]);
  });

  test("an initial needs the next word to line up", () => {
    expect(names("P-ta Marasti")).toEqual(["P-ța Mărăști"]);
  });

  test("closer names rank first", () => {
    expect(names("marasti")).toEqual(["P-ța Mărăști", "Haltă Mărăști"]);
  });

  test("ignores the metropolitan prefix", () => {
    expect(names("floresti")).toEqual(["M-Florești Cetate Pl."]);
  });
});

test("lineKey and cleanStopName", () => {
  expect(lineKey("24 b")).toBe(lineKey("24B"));
  expect(cleanStopName("M-Floresti_Cetate")).toBe("Floresti Cetate");
});
