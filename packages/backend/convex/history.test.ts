/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { internal } from "./_generated/api";
import { MAX_PAGE } from "./history";
import schema from "./schema";

const modules = import.meta.glob("./**/*.ts");

beforeEach(() => vi.useFakeTimers());
afterEach(() => vi.useRealTimers());

const error = (at: number) => ({
  source: "learned" as const,
  horizonSeconds: 120,
  errorSeconds: 30,
  at,
});

async function insertErrors(t: ReturnType<typeof convexTest>, count: number) {
  const times: number[] = [];
  for (let n = 0; n < count; n++) {
    vi.advanceTimersByTime(1_000);
    times.push(
      await t.run(async (ctx) => {
        const id = await ctx.db.insert("etaErrors", error(Date.now()));
        return (await ctx.db.get(id))?._creationTime ?? 0;
      }),
    );
  }
  return times;
}

test("a page holds the rows created inside its window, oldest first", async () => {
  const t = convexTest(schema, modules);
  const times = await insertErrors(t, 5);
  const rows = await t.query(internal.history.page, {
    table: "etaErrors",
    from: times[1],
    to: times[4],
    limit: 100,
  });
  expect(rows.map((row) => row._creationTime)).toEqual(times.slice(1, 4));
});

test("a page stops at its limit, and the next one picks up at the last row", async () => {
  const t = convexTest(schema, modules);
  const times = await insertErrors(t, 5);
  const window = { table: "etaErrors" as const, to: times[4] + 1 };
  const first = await t.query(internal.history.page, {
    ...window,
    from: 0,
    limit: 3,
  });
  const next = await t.query(internal.history.page, {
    ...window,
    from: first[2]._creationTime,
    limit: 3,
  });
  expect([...first, ...next].map((row) => row._creationTime)).toEqual([
    ...times.slice(0, 3),
    ...times.slice(2),
  ]);
});

test("a page never returns more than the cap", async () => {
  const t = convexTest(schema, modules);
  await t.run(async (ctx) => {
    for (let n = 0; n <= MAX_PAGE; n++) {
      await ctx.db.insert("etaErrors", error(n));
    }
  });
  const rows = await t.query(internal.history.page, {
    table: "etaErrors",
    from: 0,
    to: Number.MAX_SAFE_INTEGER,
    limit: MAX_PAGE * 2,
  });
  expect(rows).toHaveLength(MAX_PAGE);
});
