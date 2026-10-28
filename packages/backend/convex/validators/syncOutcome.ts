import { type Infer, v } from "convex/values";

// `idle` (realtime job skipped, no client active) is never persisted.
export const syncOutcomeValidator = v.union(
  v.literal("accepted"),
  v.literal("degraded"),
  v.literal("failed"),
);

export type PersistedOutcome = Infer<typeof syncOutcomeValidator>;
