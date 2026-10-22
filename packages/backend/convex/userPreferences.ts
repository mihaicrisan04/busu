import { v } from "convex/values";
import { mutation, query } from "./_generated/server";

// Defaults for users with no stored document yet. Keep in sync with the table
// fields: a new setting gets a default here, a field in the schema, and an
// optional arg in `set` below.
const DEFAULTS = {
  detailedBusMarkers: false,
};

// One document per user (keyed by deviceId today, by clerkUserId once auth
// lands). `get` always returns a normalised settings object so the client never
// has to decode null or branch on whether a document exists.
export const get = query({
  args: { deviceId: v.string() },
  handler: async (ctx, { deviceId }) => {
    const doc = await ctx.db
      .query("userPreferences")
      .withIndex("by_device", (q) => q.eq("deviceId", deviceId))
      .first();

    return {
      detailedBusMarkers:
        doc?.detailedBusMarkers ?? DEFAULTS.detailedBusMarkers,
    };
  },
});

// Upsert: only the settings actually passed are written, so a caller can update
// one toggle without clobbering the others. Creating a new document fills the
// rest from DEFAULTS.
export const set = mutation({
  args: {
    deviceId: v.string(),
    detailedBusMarkers: v.optional(v.boolean()),
  },
  handler: async (ctx, { deviceId, detailedBusMarkers }) => {
    const existing = await ctx.db
      .query("userPreferences")
      .withIndex("by_device", (q) => q.eq("deviceId", deviceId))
      .first();

    const updatedAt = Date.now();

    if (existing) {
      await ctx.db.patch(existing._id, {
        ...(detailedBusMarkers !== undefined ? { detailedBusMarkers } : {}),
        updatedAt,
      });
      return existing._id;
    }

    return await ctx.db.insert("userPreferences", {
      deviceId,
      detailedBusMarkers: detailedBusMarkers ?? DEFAULTS.detailedBusMarkers,
      updatedAt,
    });
  },
});
