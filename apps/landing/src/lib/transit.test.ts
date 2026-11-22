import { describe, expect, it } from "vitest";
import {
  buildDirections,
  cleanStopName,
  lineGroup,
  lineMode,
  lineShade,
  lineTerminals,
  normalizeDepartures,
  type Stop,
  sameTerminal,
} from "./transit";

const stop = (id: number, name: string): Stop => ({
  id,
  name,
  lat: 46.77,
  lon: 23.6,
});

describe("normalizeDepartures", () => {
  it("keeps after-midnight runs at the end of the service day", () => {
    expect(
      normalizeDepartures(["23:00", "23:30", "00:05", "01:10"]).departures,
    ).toEqual(["23:00", "23:30", "00:05", "01:10"]);
  });

  it("sorts source typos into place and reports them", () => {
    const { departures, inversions } = normalizeDepartures([
      "19:42",
      "19:50",
      "18:58",
      "20:06",
    ]);
    expect(departures).toEqual(["18:58", "19:42", "19:50", "20:06"]);
    expect(inversions).toEqual(["19:50 → 18:58"]);
  });

  it("drops malformed cells and duplicates", () => {
    expect(
      normalizeDepartures(["05:03", "15:5200", "", "05:03", "25:00"])
        .departures,
    ).toEqual(["05:03"]);
  });
});

describe("line classification", () => {
  it("maps GTFS route types to modes", () => {
    expect(lineMode(0)).toBe("tram");
    expect(lineMode(11)).toBe("trolleybus");
    expect(lineMode(3)).toBe("bus");
  });

  it("groups night and metropolitan lines by CTP naming", () => {
    expect(lineGroup("25N", "trolleybus")).toBe("night");
    expect(lineGroup("M26N", "bus")).toBe("night");
    expect(lineGroup("M21", "bus")).toBe("metropolitan");
    expect(lineGroup("24B", "bus")).toBe("bus");
    expect(lineGroup("101", "tram")).toBe("tram");
  });

  it("colours night lines deepest, trams mid, buses and trolleybuses soft", () => {
    expect(lineShade("25N", "trolleybus")).toBe("deep");
    expect(lineShade("54N", "bus")).toBe("deep");
    expect(lineShade("101", "tram")).toBe("mid");
    expect(lineShade("25", "trolleybus")).toBe("soft");
    expect(lineShade("24B", "bus")).toBe("soft");
  });
});

describe("sameTerminal", () => {
  it("matches ASCII CSV names against stop names with diacritics", () => {
    expect(sameTerminal("Disp. Clăbucet", "Disp. Clabucet")).toBe(true);
    expect(sameTerminal("P-ța 1 Mai", "P-ta 1 Mai")).toBe(true);
    expect(sameTerminal("Snagov Nord", "Disp. Clabucet")).toBe(false);
    expect(sameTerminal("Floresti Cetate Pl.", "M-Floresti Cetate Pl.")).toBe(
      true,
    );
  });
});

describe("buildDirections", () => {
  const row = {
    serviceDay: "lv" as const,
    inStopName: "Disp. Clabucet",
    outStopName: "Snagov Nord",
    inDepartures: ["05:03", "05:13"],
    outDepartures: ["05:02"],
  };
  const forward = [stop(1, "Disp. Clăbucet"), stop(2, "Snagov Nord")];
  const backward = [stop(2, "Snagov Nord"), stop(1, "Disp. Clăbucet")];

  it("pairs direction 0 with the in-terminal's departures and names terminals from stops", () => {
    const [d0, d1] = buildDirections(
      "25",
      [row],
      new Map([
        [0, { stops: forward, shape: [[46.77, 23.56]] }],
        [1, { stops: backward, shape: [] }],
      ]),
    );
    expect(d0).toMatchObject({
      id: 0,
      from: "Disp. Clăbucet",
      to: "Snagov Nord",
      departures: { lv: ["05:03", "05:13"] },
    });
    expect(d1).toMatchObject({
      id: 1,
      from: "Snagov Nord",
      departures: { lv: ["05:02"] },
    });
  });

  it("swaps stop lists when the feed's direction 0 starts at the out-terminal", () => {
    const [d0] = buildDirections(
      "25",
      [row],
      new Map([
        [0, { stops: backward, shape: [[46.78, 23.62]] }],
        [1, { stops: forward, shape: [[46.77, 23.56]] }],
      ]),
    );
    expect(d0.stops[0].name).toBe("Disp. Clăbucet");
    expect(d0.shape).toEqual([[46.77, 23.56]]);
  });

  it("skips a direction without departures and falls back to CSV names without stops", () => {
    const dirs = buildDirections(
      "X",
      [{ ...row, outDepartures: [] }],
      new Map(),
    );
    expect(dirs).toHaveLength(1);
    expect(dirs[0]).toMatchObject({
      from: "Disp. Clabucet",
      to: "Snagov Nord",
      stops: [],
      shape: [],
    });
  });
});

describe("terminals", () => {
  it("cleans Tranzy's stop-name noise", () => {
    expect(cleanStopName("M-Floresti Cetate Pl.")).toBe("Floresti Cetate Pl.");
    expect(cleanStopName("DEPOU_Tram")).toBe("DEPOU Tram");
  });

  it("names the second end from the return direction, not a trip's last stop", () => {
    const dir = (from: string, to: string) => ({
      from,
      to,
      stops: [],
      shape: [],
      departures: {},
    });
    expect(
      lineTerminals({
        directions: [
          { id: 0, ...dir("Disp. Bucium", "Str. Retezat") },
          { id: 1, ...dir("Florești Cetate Plecare", "Disp. Bucium") },
        ],
      }),
    ).toEqual(["Disp. Bucium", "Florești Cetate Plecare"]);
    expect(
      lineTerminals({ directions: [{ id: 0, ...dir("A", "B") }] }),
    ).toEqual(["A", "B"]);
  });
});
