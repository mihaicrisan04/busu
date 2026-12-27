import { expect, test } from "bun:test";
import { strippedConstructors } from "./r8-mapping";

const MERGER = "androidx.work.OverwritingInputMerger";
const init = "    1:4:void <init>():32 -> <init>\n";
const merge = "    1:7:androidx.work.Data merge(java.util.List):36:36 -> a\n";
const kept = (name: string, members = init) =>
  `${name} -> ${name}:\n# {"id":"sourceFile","fileName":"A.java"}\n${members}`;
const mapping = (merger: string) =>
  `# compiler: R8\n${merger}${kept("androidx.work.impl.WorkDatabase_Impl")}${kept("androidx.glance.session.SessionWorker")}`;

test("passes when every class keeps its name and a constructor", () => {
  expect(strippedConstructors(mapping(kept(MERGER, init + merge)))).toEqual([]);
});

test("names a class that lost its constructor, even when the next class has one", () => {
  expect(strippedConstructors(mapping(kept(MERGER, merge)))).toEqual([MERGER]);
});

test("a constructor inlined into another method doesn't count", () => {
  const inlined = "    1:4:void <init>():32:32 -> a\n";
  expect(strippedConstructors(mapping(kept(MERGER, inlined)))).toEqual([
    MERGER,
  ]);
});

test("a renamed or missing class fails: nothing can create it by name", () => {
  expect(strippedConstructors(mapping(`${MERGER} -> bj2:\n${init}`))).toEqual([
    MERGER,
  ]);
  expect(strippedConstructors(mapping(""))).toEqual([MERGER]);
});
