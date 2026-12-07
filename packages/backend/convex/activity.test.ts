/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { api, internal } from "./_generated/api";
import schema from "./schema";

const modules = import.meta.glob("./**/*.ts");

beforeEach(() => vi.useFakeTimers());
afterEach(() => vi.useRealTimers());

test("an assistant hears that live data is on its way until the vehicles sync lands", async () => {
  const t = convexTest(schema, modules);
  expect(await t.mutation(internal.activity.wakeForAssistant, {})).toBe(true);
  vi.advanceTimersByTime(10_000);
  expect(await t.mutation(internal.activity.wakeForAssistant, {})).toBe(true);
});

test("a busy assistant patches the activity row at most once a minute", async () => {
  const t = convexTest(schema, modules);
  const wake = () => t.mutation(internal.activity.wakeForAssistant, {});
  const lastSeen = async () =>
    (await t.run((ctx) => ctx.db.query("clientActivity").first()))?.lastSeenAt;
  await wake();
  const first = await lastSeen();
  vi.advanceTimersByTime(30_000);
  await wake();
  expect(await lastSeen()).toBe(first);
  vi.advanceTimersByTime(31_000);
  await wake();
  expect(await lastSeen()).toBeGreaterThan(first as number);
});

test("heartbeats within a minute skip the write, and an active client never reads as idle", async () => {
  const t = convexTest(schema, modules);
  const lastSeen = async () =>
    (await t.run((ctx) => ctx.db.query("clientActivity").first()))?.lastSeenAt;
  const active = () => t.query(internal.activity.isClientActive, {});
  await t.mutation(api.activity.heartbeat, {});
  const first = await lastSeen();
  for (let i = 0; i < 10; i++) {
    vi.advanceTimersByTime(59_000);
    await t.mutation(api.activity.heartbeat, {});
    expect(await active()).toBe(true);
  }
  expect(await lastSeen()).toBeGreaterThan(first as number);
  expect(Date.now() - ((await lastSeen()) as number)).toBeLessThan(60_000);
  vi.advanceTimersByTime(5 * 60_000);
  expect(await active()).toBe(false);
});
