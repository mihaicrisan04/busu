import { describe, expect, it } from "vitest";
import { lineDots } from "./live-vehicles";
import { routeMap } from "./route-map";

describe("lineDots", () => {
  const stops: [number, number][] = [
    [46.7712, 23.5578],
    [46.7802, 23.6205],
  ];
  const map = routeMap([{ shape: stops, stops }]);
  if (!map) throw new Error("no map");
  const vehicle = (
    label: string,
    routeId: number,
    tripId: string | null,
    at = stops[0],
  ) => ({
    label,
    routeId,
    tripId,
    lat: at[0],
    lon: at[1],
  });

  it("puts a vehicle standing at a stop on that stop's pin", () => {
    const [dot] = lineDots({ vehicles: [vehicle("851", 82, "82_0")] }, 82, map);
    expect(dot).toMatchObject({ label: "851", tripId: "82_0" });
    expect(dot.x).toBeCloseTo(map.routes[0].stops[0].x, 0);
    expect(dot.y).toBeCloseTo(map.routes[0].stops[0].y, 0);
  });

  it("keeps only the line's vehicles that are running a trip", () => {
    const dots = lineDots(
      {
        vehicles: [
          vehicle("851", 82, "82_1"),
          vehicle("852", 82, null),
          vehicle("77", 9, "9_0"),
        ],
      },
      82,
      map,
    );
    expect(dots).toEqual([
      expect.objectContaining({ label: "851", tripId: "82_1" }),
    ]);
  });

  it("leaves out a vehicle off the map or cut by its edge", () => {
    const off = vehicle("851", 82, "82_0", [46.9, 23.9]);
    expect(lineDots({ vehicles: [off] }, 82, map)).toEqual([]);
  });

  it("draws nothing from an answer that is not a snapshot", () => {
    expect(lineDots(null, 82, map)).toEqual([]);
    expect(lineDots({ vehicles: "soon" }, 82, map)).toEqual([]);
    expect(
      lineDots(
        { vehicles: [null, "x", { label: "851", routeId: 82 }] },
        82,
        map,
      ),
    ).toEqual([]);
  });
});
