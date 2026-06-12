import { v } from "convex/values";
import { mutation, query } from "./_generated/server";

export const list = query({
  args: { deviceId: v.string() },
  handler: async (ctx, { deviceId }) => {
    const favorites = await ctx.db
      .query("favorites")
      .withIndex("by_device", (q) => q.eq("deviceId", deviceId))
      .collect();

    const routes = await Promise.all(
      favorites.map(async (fav) => {
        return await ctx.db
          .query("routes")
          .withIndex("by_route_id", (q) => q.eq("routeId", fav.routeId))
          .first();
      }),
    );

    return routes.filter((r) => r !== null);
  },
});

export const add = mutation({
  args: { deviceId: v.string(), routeId: v.number() },
  handler: async (ctx, { deviceId, routeId }) => {
    const existing = await ctx.db
      .query("favorites")
      .withIndex("by_device_route", (q) =>
        q.eq("deviceId", deviceId).eq("routeId", routeId),
      )
      .first();

    if (existing) return existing._id;

    return await ctx.db.insert("favorites", { deviceId, routeId });
  },
});

export const remove = mutation({
  args: { deviceId: v.string(), routeId: v.number() },
  handler: async (ctx, { deviceId, routeId }) => {
    const existing = await ctx.db
      .query("favorites")
      .withIndex("by_device_route", (q) =>
        q.eq("deviceId", deviceId).eq("routeId", routeId),
      )
      .first();

    if (existing) {
      await ctx.db.delete(existing._id);
      return true;
    }
    return false;
  },
});

export const isFavorite = query({
  args: { deviceId: v.string(), routeId: v.number() },
  handler: async (ctx, { deviceId, routeId }) => {
    const existing = await ctx.db
      .query("favorites")
      .withIndex("by_device_route", (q) =>
        q.eq("deviceId", deviceId).eq("routeId", routeId),
      )
      .first();
    return existing !== null;
  },
});
