import { describe, expect, it } from "vitest";
import { otherLocale, pagePath, timetablePath } from "./i18n";

describe("pagePath", () => {
  it("puts a page under the locale's home", () => {
    expect(pagePath("ro")).toBe("/");
    expect(pagePath("en")).toBe("/en/");
    expect(pagePath("ro", "privacy")).toBe("/privacy/");
    expect(pagePath("en", "privacy")).toBe("/en/privacy/");
  });
});

describe("timetablePath", () => {
  it("maps the Romanian /orar pages to /en/timetables and back", () => {
    expect(timetablePath("ro", "25")).toBe("/orar/25/");
    expect(timetablePath(otherLocale("ro"), "25")).toBe("/en/timetables/25/");
    expect(timetablePath(otherLocale("en"))).toBe("/orar/");
  });
});
