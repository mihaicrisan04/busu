import { internalQuery, mutation } from "./_generated/server";

// how long after the last heartbeat the realtime sync jobs keep fetching
export const CLIENT_IDLE_MS = 5 * 60_000;

// clients call this on app-foreground and every ~60s while active
export const heartbeat = mutation({
  args: {},
  handler: async (ctx): Promise<null> => {
    const now = Date.now();
    const existing = await ctx.db.query("clientActivity").first();
    if (!existing) {
      await ctx.db.insert("clientActivity", {
        lastSeenAt: now,
        activatedAt: now,
      });
      return null;
    }
    const wasIdle = now - existing.lastSeenAt >= CLIENT_IDLE_MS;
    await ctx.db.patch(existing._id, {
      lastSeenAt: now,
      activatedAt: wasIdle
        ? now
        : (existing.activatedAt ?? existing.lastSeenAt),
    });
    return null;
  },
});

export const isClientActive = internalQuery({
  args: {},
  handler: async (ctx): Promise<boolean> => {
    const activity = await ctx.db.query("clientActivity").first();
    return (
      activity !== null && Date.now() - activity.lastSeenAt < CLIENT_IDLE_MS
    );
  },
});
