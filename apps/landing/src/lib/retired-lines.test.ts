import { describe, expect, it } from "vitest";
import { redirectRules, replacedLines } from "./retired-lines";

describe("retired lines", () => {
  it("send every form of a retired line's pages to its replacement", () => {
    const rules = redirectRules();
    expect(rules).toContain("/orar/43b /orar/49/ 301");
    expect(rules).toContain("/orar/43b/ /orar/49/ 301");
    expect(rules).toContain("/en/timetables/43b/ /en/timetables/49/ 301");
    expect(rules).toContain("/orar/43b.md /orar/49.md 301");
  });

  it("know which lines a replacement took over", () => {
    expect(replacedLines("49")?.lines).toEqual(["43", "43B", "45"]);
    expect(replacedLines("25")).toBeUndefined();
  });
});
