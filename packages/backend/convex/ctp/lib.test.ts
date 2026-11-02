import { describe, expect, test } from "vitest";
import { parseScheduleCsv } from "./lib";

const header = [
  'route_long_name,"Str. Unirii - VIVO! Cluj-Napoca"',
  "service_name,Sambata",
  "service_start,12.09.2026",
  'in_stop_name,"Disp. Unirii"',
  "out_stop_name,VIVO! Cluj-Napoca",
];

describe("parseScheduleCsv", () => {
  test("strips CSV quotes from header values", () => {
    expect(
      parseScheduleCsv([...header, "05:30,06:00"].join("\n")),
    ).toMatchObject({
      routeLongName: "Str. Unirii - VIVO! Cluj-Napoca",
      inStopName: "Disp. Unirii",
      outStopName: "VIVO! Cluj-Napoca",
      inDepartures: ["05:30"],
      outDepartures: ["06:00"],
    });
  });

  // M23, M39: "*" marks a run with a note, on either side of the time
  test("keeps runs marked with a star on either side", () => {
    const parsed = parseScheduleCsv(
      [...header, "05:00,*04:40", "*07:20,06:45", "22:25*,22:50**"].join(
        "\r\n",
      ),
    );
    expect(parsed?.inDepartures).toEqual(["05:00", "07:20", "22:25"]);
    expect(parsed?.outDepartures).toEqual(["04:40", "06:45", "22:50"]);
  });

  test("pads single-digit hours", () => {
    expect(
      parseScheduleCsv([...header, "5:30,6:05"].join("\n"))?.inDepartures,
    ).toEqual(["05:30"]);
  });

  // M32 lv on 2026-11-02 shipped without its in_stop_name line
  test("reads headers by key and falls back to the long name for a missing terminal", () => {
    const parsed = parseScheduleCsv(
      [
        "route_long_name,P-ta Garii - Baciu / Suceagu",
        "service_name,Luni - Vineri",
        "service_start,02.11.2026",
        "out_stop_name,M-Scoala Suceagu Pl",
        "04:15,04:40",
      ].join("\n"),
    );
    expect(parsed).toMatchObject({
      serviceStart: "02.11.2026",
      inStopName: "P-ta Garii",
      outStopName: "M-Scoala Suceagu Pl",
      inDepartures: ["04:15"],
      outDepartures: ["04:40"],
    });
  });

  test("a missing terminal takes the last end of a three-part long name", () => {
    expect(
      parseScheduleCsv(
        [
          "route_long_name,A - B - C",
          "service_name,Sambata",
          "07:00,07:30",
        ].join("\n"),
      ),
    ).toMatchObject({ inStopName: "A", outStopName: "C", serviceStart: "" });
  });

  test("a line that doesn't run that day parses with no departures", () => {
    expect(
      parseScheduleCsv(
        [...header, "Nu circula, Nu circula", "", ""].join("\r\n"),
      ),
    ).toMatchObject({ inDepartures: [], outDepartures: [] });
  });

  test("anything without the required headers isn't a timetable", () => {
    expect(parseScheduleCsv("<html>Not found</html>")).toBeNull();
  });
});
