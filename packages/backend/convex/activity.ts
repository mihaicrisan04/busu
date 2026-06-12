import { internalQuery, mutation } from "./_generated/server";
import { REALTIME_CRONS, registerCrons } from "./cronManager";

// how long after the last heartbeat the realtime crons keep running
const IDLE_MS = 5 * 60_000;

// clients call this on app-foreground and every ~60s while active;
// the first heartbeat (re)arms the realtime sync crons
export const heartbeat = mutation({
  args: {},
  handler: async (ctx): Promise<null> => {
    const existing = await ctx.db.query("clientActivity").first();
    if (existing) {
      await ctx.db.patch(existing._id, { lastSeenAt: Date.now() });
    } else {
      await ctx.db.insert("clientActivity", { lastSeenAt: Date.now() });
    }
    await registerCrons(ctx, REALTIME_CRONS);
    return null;
  },
});

export const isClientActive = internalQuery({
  args: {},
  handler: async (ctx): Promise<boolean> => {
    const activity = await ctx.db.query("clientActivity").first();
    return activity !== null && Date.now() - activity.lastSeenAt < IDLE_MS;
  },
});
