// Which PRs an agent may merge without Mihai (BUSU-192).
export type ChangedFile = {
  filename: string;
  previous_filename?: string;
  status: string;
};
export type Check = { name: string; result: string };
export type PullRequest = {
  state: string;
  isDraft: boolean;
  baseRefName: string;
  isCrossRepository: boolean;
  byMe: boolean;
  mergeable: string;
  reviewDecision: string;
  openThreads: number;
  changedFiles: number;
  files: ChangedFile[];
  checks: Check[];
};

// Nothing here reaches a rider, a store or a server when it merges.
const LOW_RISK = [
  // the others are published, evidence for the stores, or rules agents follow
  /^docs\/(?!(design|copy|app-status)\.md$|app-store\/|play-store\/|compliance\/).+\.md$/,
  /^apps\/composer\/src\//, // renders posts and store art; Mihai sends them
];
// not apps/landing: a test file under src/pages or public would go live
const TESTS = [
  /^packages\/(backend\/convex|history\/src)\/.+\.test\.ts$/,
  /^apps\/ios\/Tests\//,
  /^apps\/android\/app\/src\/test\//,
];
const AGENT_RULES = /(^|\/)(\.[^/]+\/|(AGENTS|CLAUDE)\.md$)/;

const IOS_CHECK = "Busu | PR tests | Test - iOS";
// CI skips `android` by itself when a PR doesn't touch it
const MAY_SKIP = "android";

const matches = (patterns: RegExp[], path: string) =>
  patterns.some((pattern) => pattern.test(path));

function fileProblem({ filename, previous_filename, status }: ChangedFile) {
  const paths = [filename, previous_filename].filter((path) => path != null);
  if (paths.some((path) => AGENT_RULES.test(path)))
    return `${filename} can hold rules for agents`;
  if (paths.every((path) => matches(LOW_RISK, path))) return;
  if (!matches(TESTS, filename))
    return `${filename} is not on the low-risk list`;
  if (status !== "added")
    return `${filename} is an existing test, an agent may only add new files`;
}

function checkProblems(checks: Check[], touchesIos: boolean) {
  const required = ["ci", "android", ...(touchesIos ? [IOS_CHECK] : [])];
  return [
    ...required
      .filter((name) => !checks.some((check) => check.name === name))
      .map((name) => `the check "${name}" hasn't run`),
    ...checks
      .filter(
        ({ name, result }) =>
          result !== "SUCCESS" &&
          !(
            result === "SKIPPED" &&
            (name === MAY_SKIP || !required.includes(name))
          ),
      )
      .map(({ name, result }) => `the check "${name}" is ${result}`),
  ];
}

export function selfMergeProblems(pr: PullRequest): string[] {
  const touchesIos = pr.files.some(({ filename }) =>
    filename.startsWith("apps/ios/"),
  );
  return [
    pr.state !== "OPEN" && `the PR is ${pr.state.toLowerCase()}`,
    pr.isDraft && "the PR is a draft",
    pr.baseRefName !== "main" && `it targets ${pr.baseRefName}, not main`,
    (pr.isCrossRepository || !pr.byMe) && "it isn't ours",
    pr.mergeable !== "MERGEABLE" && `GitHub says it is ${pr.mergeable}`,
    pr.reviewDecision === "CHANGES_REQUESTED" && "changes were requested",
    pr.openThreads > 0 && `${pr.openThreads} review threads are open`,
    (pr.files.length === 0 || pr.files.length !== pr.changedFiles) &&
      `GitHub listed ${pr.files.length} of its ${pr.changedFiles} files`,
    ...pr.files.map(fileProblem),
    ...checkProblems(pr.checks, touchesIos),
  ].filter((problem) => typeof problem === "string");
}
