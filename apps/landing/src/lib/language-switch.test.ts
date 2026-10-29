import { beforeEach, describe, expect, it, vi } from "vitest";
import { rememberSwitch, takeSwitchFraction } from "./language-switch";

const items = new Map<string, string>();
vi.stubGlobal("sessionStorage", {
  getItem: (key: string) => items.get(key) ?? null,
  setItem: (key: string, value: string) => void items.set(key, value),
  removeItem: (key: string) => void items.delete(key),
});

const at = (pathname: string, hash = "") => ({ pathname, hash });

describe("language switch scroll", () => {
  beforeEach(() => items.clear());

  it("restores the fraction on the page the switch opened, once", () => {
    rememberSwitch("/en/help/", 0.42);
    expect(takeSwitchFraction(at("/en/help/"))).toBe(0.42);
    expect(takeSwitchFraction(at("/en/help/"))).toBeUndefined();
  });

  it("drops the entry on any other page", () => {
    rememberSwitch("/en/help/", 0.42);
    expect(takeSwitchFraction(at("/en/"))).toBeUndefined();
    expect(items.size).toBe(0);
  });

  it("lets a hash win over the stored position", () => {
    rememberSwitch("/en/help/", 0.42);
    expect(takeSwitchFraction(at("/en/help/", "#faq"))).toBeUndefined();
    expect(items.size).toBe(0);
  });

  it("clamps the fraction and ignores junk", () => {
    rememberSwitch("/orar/25/", 1.3);
    expect(takeSwitchFraction(at("/orar/25/"))).toBe(1);
    items.set("busu-language-switch", "{not json");
    expect(takeSwitchFraction(at("/orar/25/"))).toBeUndefined();
    expect(items.size).toBe(0);
  });
});
