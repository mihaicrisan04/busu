import { expect, test } from "vitest";
import { valid } from "./fixtures/polylines.json";
import { encodePolyline } from "./polyline";

// The apps' tests decode the same file, malformed cases included.
test.each(valid)("encodes $name", ({ points, polyline }) => {
  expect(encodePolyline(points as [number, number][])).toBe(polyline);
});
