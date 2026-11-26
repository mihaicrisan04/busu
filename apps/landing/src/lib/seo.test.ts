import { describe, expect, it } from "vitest";
import { DESCRIPTION_PX, lineSeo, TITLE_PX, textWidth } from "./seo";
import type { Line } from "./transit";

const line = (overrides: Partial<Line> = {}): Line => ({
  routeId: 82,
  slug: "25",
  shortName: "25",
  longName: "Str. Bucium - Str. Unirii",
  mode: "trolleybus",
  shade: "soft",
  group: "trolleybus",
  validFrom: "26.10.2026",
  officialUrl: "https://ctpcj.ro",
  directions: [
    {
      id: 0,
      from: "Disp. Clăbucet",
      to: "Snagov Nord",
      stops: [],
      shape: [],
      departures: { lv: ["05:03", "22:42"], s: ["06:00"], d: ["06:10"] },
    },
    {
      id: 1,
      from: "Snagov Nord",
      to: "Disp. Clăbucet",
      stops: [],
      shape: [],
      departures: { lv: ["05:02"] },
    },
  ],
  ...overrides,
});

describe("lineSeo", () => {
  it("leads with mode, number and Cluj, and keeps the terminals when they fit", () => {
    const { title, description } = lineSeo(line(), "ro");
    expect(title).toBe("Orar troleibuz 25 Cluj: Disp. Clăbucet – Snagov Nord");
    expect(description).toBe(
      "Orarul liniei 25 (troleibuz) din Cluj-Napoca, Str. Bucium - Str. Unirii: plecări din Disp. Clăbucet și din Snagov Nord. Prima la 05:03, ultima la 22:42.",
    );
    expect(description).not.toMatch(/‑/);
  });

  it("falls back to shorter variants that fit Google's widths", () => {
    const long = line({
      shortName: "52B",
      longName: "Str. Bucium - Str. I. Ionescu de la Brad",
      directions: [
        {
          ...line().directions[0],
          from: "Disp. Bucium",
          to: "Str. Ion Ionescu de la Brad Sud Capăt",
        },
        line().directions[1],
      ],
    });
    const { title, description } = lineSeo(long, "ro");
    expect(textWidth(title, 20)).toBeLessThanOrEqual(TITLE_PX);
    expect(textWidth(description, 14)).toBeLessThanOrEqual(DESCRIPTION_PX);
    expect(title.startsWith("Orar troleibuz 52B Cluj")).toBe(true);
  });
});
