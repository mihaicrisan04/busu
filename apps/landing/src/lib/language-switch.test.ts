import { describe, expect, it } from "vitest";
import { rememberSwitch, takeSwitchFraction } from "./language-switch";

const memoryStore = () => {
  const items = new Map<string, string>();
  return {
    items,
    getItem: (key: string) => items.get(key) ?? null,
    setItem: (key: string, value: string) => void items.set(key, value),
    removeItem: (key: string) => void items.delete(key),
  };
};

describe("language switch scroll", () => {
  it("restores the fraction on the page the switch opened, once", () => {
    const store = memoryStore();
    rememberSwitch(store, "/en/help/", 0.42);
    expect(takeSwitchFraction(store, { pathname: "/en/help/", hash: "" })).toBe(
      0.42,
    );
    expect(
      takeSwitchFraction(store, { pathname: "/en/help/", hash: "" }),
    ).toBeUndefined();
  });

  it("drops the entry on any other page", () => {
    const store = memoryStore();
    rememberSwitch(store, "/en/help/", 0.42);
    expect(
      takeSwitchFraction(store, { pathname: "/en/", hash: "" }),
    ).toBeUndefined();
    expect(store.items.size).toBe(0);
  });

  it("lets a hash win over the stored position", () => {
    const store = memoryStore();
    rememberSwitch(store, "/en/help/", 0.42);
    expect(
      takeSwitchFraction(store, { pathname: "/en/help/", hash: "#faq" }),
    ).toBeUndefined();
    expect(store.items.size).toBe(0);
  });

  it("clamps the fraction and ignores junk", () => {
    const store = memoryStore();
    rememberSwitch(store, "/orar/25/", 1.3);
    expect(takeSwitchFraction(store, { pathname: "/orar/25/", hash: "" })).toBe(
      1,
    );
    store.setItem("busu-language-switch", "{not json");
    expect(
      takeSwitchFraction(store, { pathname: "/orar/25/", hash: "" }),
    ).toBeUndefined();
    expect(store.items.size).toBe(0);
  });
});
