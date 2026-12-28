// Fails when agent docs point at a repo path or a `mise run` task that doesn't exist.
// Usage: bun scripts/check-docs.ts
// A backticked token counts as a path when its first segment exists at the repo root (checked from there)
// or next to the doc (checked from the doc's folder): `src/i18n.ts` in apps/landing/AGENTS.md is that app's.
import { existsSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { $ } from "bun";

const root = join(import.meta.dir, "..");
const DOCS = [
  "**/AGENTS.md",
  "**/README.md",
  "README.ro.md",
  ".agents/skills/*/SKILL.md",
  ".claude/docs/*.md",
  "docs/*.md",
].map((glob) => `:(glob)${glob}`);
// local-only or generated: gitignored, so a fresh checkout doesn't have them
const LOCAL_ONLY =
  /(^|\/)(assets|node_modules|dist|_generated|\.build[\w-]*|\.astro|\.wrangler|\.turbo|\.claude\/scratch)(\/|$)|\.env|\.xcodeproj|local\.properties|keystore\.properties/;
// globs, placeholders, URLs, home or absolute paths, ranges like x.y.z
const NOT_A_PATH = /[*<>{}$…]|\.\.\.|^[~/]|:\/\/|\s|x\.y/;
// named on purpose as removed ("`.claude/plans/` is gone")
const GONE = new Set([".claude/plans", ".claude/docs/shipped"]);
// incident records keep the paths of their day
const HISTORICAL = new Set([".claude/docs/convex-db-bloat-investigation.md"]);

const docs = (await $`git ls-files -- ${DOCS}`.cwd(root).text())
  .split("\n")
  .filter((doc) => doc && !HISTORICAL.has(doc) && existsSync(join(root, doc)));
const tasks = new Set(
  Object.keys(
    (
      Bun.TOML.parse(readFileSync(join(root, "mise.toml"), "utf8")) as {
        tasks: Record<string, unknown>;
      }
    ).tasks,
  ),
);

const pathProblem = (doc: string, token: string) => {
  const path = token.replace(/(:\d[\d-]*|#.*|[:,.)]+)$/, "").replace(/\/$/, "");
  if (!path || NOT_A_PATH.test(path) || LOCAL_ONLY.test(path) || GONE.has(path))
    return;
  const first = path.split("/")[0];
  const bases = [root, join(root, dirname(doc))].filter((base) =>
    existsSync(join(base, first)),
  );
  if (bases.length && !bases.some((base) => existsSync(join(base, path))))
    return `no ${path}`;
};

const problems: string[] = [];
for (const doc of docs) {
  let fenced = false;
  readFileSync(join(root, doc), "utf8")
    .split("\n")
    .forEach((line, i) => {
      const at = `${doc}:${i + 1}`;
      for (const [, task] of line.matchAll(/mise run (?:-\S+ )*([^\s`'"]+)/g)) {
        const name = task.replace(/[.,;:)]+$/, "");
        if (!NOT_A_PATH.test(name) && !tasks.has(name))
          problems.push(`${at}: no mise task ${name}`);
      }
      if (line.trimStart().startsWith("```")) fenced = !fenced;
      if (fenced) return;
      for (const [, token] of line.matchAll(/`([^`]+)`/g)) {
        const problem = pathProblem(doc, token);
        if (problem) problems.push(`${at}: ${problem}`);
      }
    });
}

console.log(`${docs.length} docs checked`);
if (problems.length) {
  console.error(problems.join("\n"));
  process.exit(1);
}
