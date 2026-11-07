import { describe, expect, it } from "vitest";
import {
  ardManifest,
  lineMarkdown,
  lineMarkdownPath,
  llmsTxt,
} from "./agent-docs";
import type { Line } from "./transit";

const SITE = new URL("https://busu-cluj.app");

const line = (overrides: Partial<Line> = {}): Line => ({
  slug: "24b",
  shortName: "24B",
  longName: "Str. Unirii - Vivo Center",
  mode: "bus",
  group: "bus",
  validFrom: "01.11.2026",
  officialUrl:
    "https://ctpcj.ro/index.php/ro/orare-linii/linii-urbane/linia-24b",
  directions: [
    {
      id: 0,
      from: "Disp. Unirii",
      to: "Vivo Center",
      stops: [
        { id: 1, name: "Disp. Unirii", lat: 0, lon: 0 },
        { id: 2, name: "Vivo Center", lat: 0, lon: 0 },
      ],
      shape: [],
      departures: { lv: ["05:00", "05:30"], s: ["06:00"] },
    },
    {
      id: 1,
      from: "Vivo Center",
      to: "Disp. Unirii",
      stops: [],
      shape: [],
      departures: { lv: ["05:20"] },
    },
  ],
  ...overrides,
});

describe("llmsTxt", () => {
  const text = llmsTxt(
    [line(), line({ slug: "25", shortName: "25", mode: "trolleybus" })],
    SITE,
  );

  it("follows llmstxt.org: one H1, then a blockquote summary", () => {
    const [h1, blank, quote] = text.split("\n");
    expect(h1).toBe("# Busu Cluj");
    expect(blank).toBe("");
    expect(quote).toMatch(/^> /);
    expect(text.match(/^# /gm)).toHaveLength(1);
  });

  it("links every line to its markdown timetable", () => {
    expect(text).toContain(
      "- [Line 24B](https://busu-cluj.app/orar/24b.md): bus, Disp. Unirii – Vivo Center",
    );
    expect(text).toContain(
      "- [Line 25](https://busu-cluj.app/orar/25.md): trolleybus",
    );
  });

  it("points agents at the MCP server and carries the CTP notice", () => {
    expect(text).toContain("https://busu-cluj.app/mcp/");
    expect(text).toContain(
      "Tranzy AI SRL & Compania de Transport Public Cluj-Napoca SA",
    );
  });
});

describe("lineMarkdown", () => {
  const md = lineMarkdown(line(), SITE);

  it("lives next to the line page", () => {
    expect(lineMarkdownPath(line())).toBe("/orar/24b.md");
  });

  it("lists stops and departures per direction and service day", () => {
    expect(md).toContain("# Line 24B, Cluj-Napoca bus");
    expect(md).toContain("## From Disp. Unirii to Vivo Center");
    expect(md).toContain("Stops: Disp. Unirii → Vivo Center");
    expect(md).toContain("### Monday to Friday\n\n05:00, 05:30");
    expect(md).toContain("### Saturday\n\n06:00");
    expect(md).toContain("## From Vivo Center to Disp. Unirii");
  });

  it("skips the stop list when Tranzy has no trip for a direction", () => {
    const back = md.slice(md.indexOf("## From Vivo Center"));
    expect(back).not.toContain("Stops:");
  });
});

describe("ardManifest", () => {
  it("has one entry with every term ARD requires", () => {
    const [entry] = ardManifest(SITE).entries;
    expect(entry).toMatchObject({
      identifier: "urn:air:busu-cluj.app:server:busu",
      displayName: "Busu Cluj",
      type: "application/mcp-server-card+json",
      url: "https://busu-cluj.app/.well-known/mcp/server-card.json",
    });
    expect(entry.representativeQueries.length).toBeGreaterThanOrEqual(2);
    expect(entry.representativeQueries.length).toBeLessThanOrEqual(5);
  });
});
