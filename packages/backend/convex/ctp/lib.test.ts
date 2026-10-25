import { describe, expect, test } from "vitest";
import { parseScheduleCsv } from "./lib";

describe("parseScheduleCsv", () => {
  test("strips CSV quotes from header values", () => {
    const parsed = parseScheduleCsv(
      [
        'route_long_name,"Str. Unirii - VIVO! Cluj-Napoca"',
        "service_name,Sambata",
        "service_start,12.09.2026",
        'in_stop_name,"Disp. Unirii"',
        "out_stop_name,VIVO! Cluj-Napoca",
        "05:30,06:00",
      ].join("\n"),
    );
    expect(parsed).toMatchObject({
      routeLongName: "Str. Unirii - VIVO! Cluj-Napoca",
      inStopName: "Disp. Unirii",
      outStopName: "VIVO! Cluj-Napoca",
      inDepartures: ["05:30"],
      outDepartures: ["06:00"],
    });
  });
});
