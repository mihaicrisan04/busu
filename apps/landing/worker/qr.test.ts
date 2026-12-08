import { readFileSync } from "node:fs";
import { afterEach, describe, expect, it, vi } from "vitest";
import { APP_STORE_URL, PLAY_STORE_URL } from "../src/site";
import { type QrEnv, qrRedirect, qrTarget } from "./qr";

const APP_STORE_TARGET = `${APP_STORE_URL}?pt=129667560&ct=sticker&mt=8`;
const PLAY_TARGET = `${PLAY_STORE_URL}&referrer=utm_source%3Dsticker%26utm_medium%3Dqr%26utm_campaign%3Dstickers`;

const UA = {
  iPhone:
    "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1",
  iPad: "Mozilla/5.0 (iPad; CPU OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1",
  androidPhone:
    "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
  androidTablet:
    "Mozilla/5.0 (Linux; Android 14; SM-X710) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
  desktopChrome:
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
  macSafari:
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15",
};

describe("qrTarget", () => {
  it("sends iPhones and iPads to the App Store", () => {
    expect(qrTarget(UA.iPhone)).toBe(APP_STORE_TARGET);
    expect(qrTarget(UA.iPad)).toBe(APP_STORE_TARGET);
  });

  it("sends Android phones and tablets to Google Play", () => {
    expect(qrTarget(UA.androidPhone)).toBe(PLAY_TARGET);
    expect(qrTarget(UA.androidTablet)).toBe(PLAY_TARGET);
  });

  it("sends desktops, iPadOS with a Mac UA and unknown clients home", () => {
    expect(qrTarget(UA.desktopChrome)).toBe("/");
    expect(qrTarget(UA.macSafari)).toBe("/");
    expect(qrTarget("")).toBe("/");
  });
});

describe("qrRedirect", () => {
  afterEach(() => vi.unstubAllGlobals());

  const scan = (
    userAgent: string,
    env: QrEnv = { POSTHOG_PROJECT_KEY: "phc_test" },
  ) => {
    const pending: Promise<unknown>[] = [];
    const response = qrRedirect(
      new Request("https://busu-cluj.app/qr?src=x", {
        headers: { "User-Agent": userAgent },
      }),
      env,
      { waitUntil: (promise) => pending.push(promise) },
    );
    return { response, settled: Promise.all(pending) };
  };

  const stubFetch = (impl: () => Promise<Response>) => {
    const fetch = vi.fn(impl);
    vi.stubGlobal("fetch", fetch);
    return fetch;
  };

  it("answers an uncached 302 that varies on the User-Agent", () => {
    stubFetch(async () => new Response("{}"));
    const { response } = scan(UA.desktopChrome);
    expect(response.status).toBe(302);
    expect(response.headers.get("Location")).toBe("https://busu-cluj.app/");
    expect(response.headers.get("Cache-Control")).toBe("no-store");
    expect(response.headers.get("Vary")).toBe("User-Agent");
  });

  it("redirects to the tagged store URLs", () => {
    stubFetch(async () => new Response("{}"));
    expect(scan(UA.iPhone).response.headers.get("Location")).toBe(
      APP_STORE_TARGET,
    );
    expect(scan(UA.androidPhone).response.headers.get("Location")).toBe(
      PLAY_TARGET,
    );
  });

  it.each([
    [UA.iPhone, "ios"],
    [UA.androidPhone, "android"],
    [UA.desktopChrome, "other"],
  ])("sends one anonymous scan event (%#)", async (userAgent, platform) => {
    const fetch = stubFetch(async () => new Response("{}"));
    await scan(userAgent).settled;
    expect(fetch).toHaveBeenCalledOnce();
    const [url, init] = fetch.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe("https://eu.i.posthog.com/batch/");
    expect(JSON.parse(String(init.body))).toEqual({
      api_key: "phc_test",
      batch: [
        {
          event: "sticker_scanned",
          distinct_id: "busu-sticker",
          properties: {
            platform,
            host: "busu-cluj.app",
            $process_person_profile: false,
            $geoip_disable: true,
          },
        },
      ],
    });
  });

  it("sends nothing without a PostHog key", async () => {
    const fetch = stubFetch(async () => new Response("{}"));
    const { response, settled } = scan(UA.iPhone, {});
    await settled;
    expect(response.status).toBe(302);
    expect(fetch).not.toHaveBeenCalled();
  });

  it.each([
    ["rejects", () => Promise.reject(new Error("down"))],
    [
      "throws",
      () => {
        throw new Error("boom");
      },
    ],
    ["answers 500", async () => new Response("", { status: 500 })],
  ])("still redirects when PostHog %s", async (_, impl) => {
    vi.spyOn(console, "error").mockImplementation(() => {});
    stubFetch(impl as () => Promise<Response>);
    const { response, settled } = scan(UA.androidPhone);
    await expect(settled).resolves.toBeDefined();
    expect(response.status).toBe(302);
    expect(response.headers.get("Location")).toBe(PLAY_TARGET);
  });
});

describe("wrangler.jsonc", () => {
  it("routes every spelling of /qr to the Worker", () => {
    const config = readFileSync(
      new URL("../wrangler.jsonc", import.meta.url),
      "utf8",
    );
    for (const q of ["q", "Q"])
      for (const r of ["r", "R"])
        for (const slash of ["", "/"])
          expect(config).toContain(`"/${q}${r}${slash}"`);
  });
});
