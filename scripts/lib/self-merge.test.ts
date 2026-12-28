import { expect, test } from "bun:test";
import {
  type ChangedFile,
  type PullRequest,
  selfMergeProblems,
} from "./self-merge";

const passed = (name: string) => ({ name, result: "SUCCESS" });
const IOS = passed("Busu | PR tests | Test - iOS");
const file = (
  filename: string,
  status = "modified",
  previous_filename?: string,
): ChangedFile => ({ filename, status, previous_filename });
const pr = (over: Partial<PullRequest> = {}): PullRequest => ({
  state: "OPEN",
  isDraft: false,
  baseRefName: "main",
  isCrossRepository: false,
  byMe: true,
  mergeable: "MERGEABLE",
  reviewDecision: "",
  openThreads: 0,
  files: [file("docs/media.md")],
  changedFiles: 1,
  checks: [passed("ci"), passed("android"), IOS],
  ...over,
});
const touching = (...files: ChangedFile[]) =>
  selfMergeProblems(pr({ files, changedFiles: files.length }));

test("internal docs, composer sources and new tests may merge", () => {
  expect(
    touching(
      file("docs/media.md"),
      file("apps/composer/src/social/posts/friday.ts"),
      file("packages/backend/convex/new.test.ts", "added"),
      file("apps/ios/Tests/HolidaysTests.swift", "added"),
      file("apps/android/app/src/test/kotlin/HolidaysTest.kt", "added"),
    ),
  ).toEqual([]);
});

test.each([
  "apps/ios/Sources/BusuApp.swift",
  "apps/android/app/src/main/kotlin/AppGraph.kt",
  "apps/landing/src/i18n.ts",
  "apps/landing/public/status.json",
  "apps/landing/src/pages/promo.test.ts",
  "apps/landing/public/x.test.ts",
  "packages/backend/convex/queries.ts",
  "releases/1.5.0.yml",
  "infra/README.md",
  "scripts/lib/self-merge.ts",
  "docs/design.md",
  "docs/play-store/listing.md",
  "docs/compliance/permissions.json",
  "package.json",
  "mise.toml",
])("%s ships or deploys, so it waits", (path) => {
  expect(touching(file(path, "added"))).toHaveLength(1);
});

test.each([
  "AGENTS.md",
  "apps/ios/AGENTS.md",
  "docs/CLAUDE.md",
  "docs/copy.md",
  "docs/app-status.md",
  "apps/composer/src/AGENTS.md",
  "apps/composer/src/.claude/settings.json",
  "apps/ios/Tests/CLAUDE.md",
  ".claude/docs/transit-data-model.md",
  ".claude/hooks/guard.py",
  ".agents/skills/release/SKILL.md",
  ".github/workflows/ci.yml",
])("%s sets rules for agents or CI, so it waits", (path) => {
  expect(touching(file(path, "added"))).toHaveLength(1);
});

test("one risky file is enough, and a rename counts from both sides", () => {
  expect(touching(file("docs/media.md"), file("mise.toml"))).toHaveLength(1);
  expect(
    touching(file("docs/media.md", "renamed", "infra/README.md")),
  ).toHaveLength(1);
});

test.each(["modified", "removed", "renamed", "changed"])(
  "an existing test that is %s waits",
  (status) => {
    expect(
      touching(file("packages/backend/convex/eta.test.ts", status)),
    ).toHaveLength(1);
  },
);

test("checks must have run and passed", () => {
  const withChecks = (...checks: PullRequest["checks"]) =>
    selfMergeProblems(pr({ checks }));
  const skipped = (name: string) => ({ name, result: "SKIPPED" });
  expect(withChecks(passed("ci"), skipped("android"))).toEqual([]);
  expect(withChecks(passed("ci"))).toHaveLength(1);
  expect(withChecks(skipped("ci"), passed("android"))).toHaveLength(1);
  expect(
    withChecks(passed("ci"), passed("android"), {
      name: "GitGuardian Security Checks",
      result: "IN_PROGRESS",
    }),
  ).toHaveLength(1);
  // a failed run stays in the list next to its rerun
  expect(
    withChecks(passed("ci"), passed("android"), {
      name: "ci",
      result: "FAILURE",
    }),
  ).toHaveLength(1);
});

test("iOS tests need Xcode Cloud's check", () => {
  const files = [file("apps/ios/Tests/HolidaysTests.swift", "added")];
  const checks = [passed("ci"), passed("android")];
  expect(selfMergeProblems(pr({ files, checks }))).toHaveLength(1);
  expect(
    selfMergeProblems(
      pr({ files, checks: [...checks, { ...IOS, result: "SKIPPED" }] }),
    ),
  ).toHaveLength(1);
});

test.each<Partial<PullRequest>>([
  { state: "MERGED" },
  { isDraft: true },
  { baseRefName: "release/1.4" },
  { isCrossRepository: true },
  { byMe: false },
  { mergeable: "CONFLICTING" },
  { mergeable: "UNKNOWN" },
  { reviewDecision: "CHANGES_REQUESTED" },
  { openThreads: 1 },
  { files: [], changedFiles: 0 },
  { changedFiles: 3001 },
])("a PR with %o waits", (over) => {
  expect(selfMergeProblems(pr(over))).toHaveLength(1);
});
