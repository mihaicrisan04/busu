import { describe, expect, it } from "vitest";
import { MAP_HEIGHT, MAP_WIDTH, routeMap } from "./route-map";

describe("routeMap", () => {
  const shape: [number, number][] = [
    [46.7712, 23.5578],
    [46.7701, 23.5801],
    [46.7802, 23.6205],
  ];

  it("fits the route inside the frame, padding included", () => {
    const map = routeMap([{ shape, stops: [shape[0], shape[2]] }]);
    expect(map).not.toBeNull();
    for (const { x, y } of map?.routes[0].stops ?? []) {
      expect(x).toBeGreaterThanOrEqual(20);
      expect(x).toBeLessThanOrEqual(MAP_WIDTH - 20);
      expect(y).toBeGreaterThanOrEqual(20);
      expect(y).toBeLessThanOrEqual(MAP_HEIGHT - 20);
    }
  });

  it("centres the frame on the route", () => {
    const map = routeMap([{ shape, stops: [] }]);
    expect(map?.lat).toBeCloseTo(46.7757, 2);
    expect(map?.lon).toBeCloseTo(23.5892, 3);
  });

  it("needs at least two points", () => {
    expect(routeMap([{ shape: [], stops: [[46.77, 23.6]] }])).toBeNull();
  });

  it("frames every direction together, so switching keeps the map still", () => {
    const back: [number, number][] = [
      [46.7802, 23.6205],
      [46.7905, 23.6402],
    ];
    const map = routeMap([
      { shape, stops: [] },
      { shape: back, stops: [] },
    ]);
    expect(map?.routes).toHaveLength(2);
    expect(map?.lon).toBeCloseTo((23.5578 + 23.6402) / 2, 2);
  });
});
