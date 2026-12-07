import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { APP_STORE_URL, PLAY_STORE_URL } from "../src/site";
import { qrRedirect, qrTarget } from "./qr";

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
    expect(qrTarget(UA.iPhone)).toBe(APP_STORE_URL);
    expect(qrTarget(UA.iPad)).toBe(APP_STORE_URL);
  });

  it("sends Android phones and tablets to Google Play", () => {
    expect(qrTarget(UA.androidPhone)).toBe(PLAY_STORE_URL);
    expect(qrTarget(UA.androidTablet)).toBe(PLAY_STORE_URL);
  });

  it("sends desktops, iPadOS with a Mac UA and unknown clients home", () => {
    expect(qrTarget(UA.desktopChrome)).toBe("/");
    expect(qrTarget(UA.macSafari)).toBe("/");
    expect(qrTarget("")).toBe("/");
  });
});

describe("qrRedirect", () => {
  it("answers an uncached 302 that varies on the User-Agent", () => {
    const response = qrRedirect(
      new Request("https://busu-cluj.app/qr?src=x", {
        headers: { "User-Agent": UA.desktopChrome },
      }),
    );
    expect(response.status).toBe(302);
    expect(response.headers.get("Location")).toBe("https://busu-cluj.app/");
    expect(response.headers.get("Cache-Control")).toBe("no-store");
    expect(response.headers.get("Vary")).toBe("User-Agent");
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
