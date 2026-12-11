import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import {
  TranzyConfigError,
  TranzyContractError,
  TranzyUpstreamError,
  tranzyFetch,
} from "./lib";

type Reply = (signal: AbortSignal) => Response | Promise<Response>;

// answers each request with the next reply; the last one repeats
function stubTranzy(...replies: Reply[]) {
  const calls: number[] = [];
  vi.stubGlobal("fetch", async (_: string, init: RequestInit) => {
    calls.push(Date.now());
    const reply = replies[Math.min(calls.length - 1, replies.length - 1)];
    return reply(init.signal as AbortSignal);
  });
  return calls;
}

const ok: Reply = () => new Response("[1]");
const status =
  (code: number, headers: Record<string, string> = {}): Reply =>
  () =>
    new Response("", { status: code, headers });

// a body that streams until the request's signal aborts it, like real fetch
const stalledBody: Reply = (signal) =>
  new Response(
    new ReadableStream({
      start(controller) {
        signal.addEventListener("abort", () => controller.error(signal.reason));
      },
    }),
  );

const counted = vi.fn(async () => null);
const fetchRoutes = (deadlineMs = 5_000, retries = 2) =>
  tranzyFetch({
    ctx: { runMutation: counted },
    endpoint: "routes",
    deadlineMs,
    retries,
  });

beforeEach(() => {
  vi.stubEnv("TRANZY_API_BASE_URL", "https://tranzy.test");
  vi.stubEnv("TRANZY_API_KEY", "test-key");
  vi.stubEnv("TRANZY_AGENCY_ID", "2");
});
afterEach(() => {
  counted.mockClear();
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe("tranzyFetch", () => {
  test("retries a 5xx and returns the next good answer", async () => {
    const calls = stubTranzy(status(503), ok);
    expect(await fetchRoutes()).toEqual([1]);
    expect(calls).toHaveLength(2);
  });

  test("counts every attempt against the daily quota", async () => {
    stubTranzy(status(503), ok);
    await fetchRoutes();
    expect(counted).toHaveBeenCalledTimes(2);
  });

  test("a failed count fails the fetch as itself, before any request", async () => {
    const calls = stubTranzy(ok);
    const broken = new Error("convex write failed");
    counted.mockRejectedValueOnce(broken);
    await expect(fetchRoutes()).rejects.toBe(broken);
    expect(calls).toHaveLength(0);
  });

  test("gives up after its retries with an upstream error", async () => {
    const calls = stubTranzy(status(500));
    await expect(fetchRoutes(5_000, 1)).rejects.toBeInstanceOf(
      TranzyUpstreamError,
    );
    expect(calls).toHaveLength(2);
  });

  test("a stalled body fails within the deadline", async () => {
    stubTranzy(stalledBody);
    const started = Date.now();
    await expect(fetchRoutes(300, 0)).rejects.toThrow("body read failed");
    expect(Date.now() - started).toBeLessThan(1_000);
  });

  test("honours a numeric or date Retry-After that fits the deadline", async () => {
    const numeric = stubTranzy(status(429, { "retry-after": "0" }), ok);
    expect(await fetchRoutes()).toEqual([1]);
    expect(numeric).toHaveLength(2);

    const past = new Date(Date.now() - 1_000).toUTCString();
    const dated = stubTranzy(status(503, { "retry-after": past }), ok);
    expect(await fetchRoutes()).toEqual([1]);
    expect(dated).toHaveLength(2);
  });

  test("a Retry-After past the deadline fails at once, tagged as quota", async () => {
    const calls = stubTranzy(status(429, { "retry-after": "3600" }), ok);
    const failure = fetchRoutes();
    await expect(failure).rejects.toBeInstanceOf(TranzyUpstreamError);
    await expect(failure).rejects.toMatchObject({ quota: true });
    expect(calls).toHaveLength(1);
  });

  test.each([401, 403, 404])(
    "%i is a config error and never retried",
    async (code) => {
      const calls = stubTranzy(status(code), ok);
      await expect(fetchRoutes()).rejects.toBeInstanceOf(TranzyConfigError);
      expect(calls).toHaveLength(1);
    },
  );

  test("a missing key is a config error without a request", async () => {
    vi.stubEnv("TRANZY_API_KEY", undefined);
    const calls = stubTranzy(ok);
    await expect(fetchRoutes()).rejects.toThrow("TRANZY_API_KEY is not set");
    expect(calls).toHaveLength(0);
  });

  test("a non-JSON body is a contract error", async () => {
    stubTranzy(() => new Response("<html>"));
    await expect(fetchRoutes()).rejects.toBeInstanceOf(TranzyContractError);
  });

  test("retries never run past the total deadline", async () => {
    const calls = stubTranzy(status(503));
    const started = Date.now();
    await expect(fetchRoutes(600, 5)).rejects.toBeInstanceOf(
      TranzyUpstreamError,
    );
    expect(Date.now() - started).toBeLessThan(600);
    expect(calls.length).toBeLessThan(5);
  });
});
