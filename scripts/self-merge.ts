// Squash-merges a PR that only touches low-risk files, once its checks pass (BUSU-192; the rules: scripts/lib/self-merge.ts).
// Without --confirm it only says whether the PR qualifies.
//   mise run pr:self-merge <number> [--confirm]
import { parseArgs } from "node:util";
import { $ } from "bun";
import { type ChangedFile, selfMergeProblems } from "./lib/self-merge";

const { positionals, values } = parseArgs({
  allowPositionals: true,
  options: { confirm: { type: "boolean" } },
});
const [number] = positionals;
if (!number?.match(/^\d+$/))
  throw new Error("usage: pr:self-merge <number> [--confirm]");

// a branch can't loosen the rules it is judged by
const RULES = [":/scripts/self-merge.ts", ":/scripts/lib/self-merge.ts"];
await $`git fetch --quiet origin main`;
const sameRules = await $`git diff --quiet origin/main -- ${RULES}`.nothrow();
if (values.confirm && sameRules.exitCode !== 0)
  throw new Error(
    "the self-merge rules here differ from main: run this from an up-to-date checkout",
  );

const FIELDS =
  "state,isDraft,baseRefName,isCrossRepository,author,mergeable,reviewDecision,changedFiles,headRefOid,title,url,statusCheckRollup";
const THREADS = `query($owner: String!, $repo: String!, $number: Int!) {
  repository(owner: $owner, name: $repo) { pullRequest(number: $number) { reviewThreads(first: 100) { nodes { isResolved } } } }
}`;
type RollupEntry = {
  name?: string;
  context?: string;
  status?: string;
  conclusion?: string;
  state?: string;
};

const [pr, pages, threads, me] = await Promise.all([
  $`gh pr view ${number} --json ${FIELDS}`.json(),
  $`gh api repos/{owner}/{repo}/pulls/${number}/files?per_page=100 --paginate --slurp`.json(),
  $`gh api graphql -F owner={owner} -F repo={repo} -F number=${number} -f query=${THREADS}`.json(),
  $`gh api user --jq .login`.text(),
]);

const problems = selfMergeProblems({
  ...pr,
  byMe: pr.author.login === me.trim(),
  files: pages.flat() as ChangedFile[],
  openThreads: threads.data.repository.pullRequest.reviewThreads.nodes.filter(
    ({ isResolved }: { isResolved: boolean }) => !isResolved,
  ).length,
  checks: pr.statusCheckRollup.map((entry: RollupEntry) => ({
    name: entry.name ?? entry.context ?? "unnamed",
    result: entry.conclusion || entry.state || entry.status || "unknown",
  })),
});

console.log(`${pr.title}\n${pr.url}`);
if (problems.length) {
  console.log(
    `✗ waits for Mihai:\n${problems.map((problem) => `  - ${problem}`).join("\n")}`,
  );
  process.exit(1);
}
console.log("✓ low risk, checks passed");
if (!values.confirm) {
  console.log("--confirm merges it");
  process.exit(0);
}
await $`gh pr merge ${number} --squash --match-head-commit ${pr.headRefOid}`;
