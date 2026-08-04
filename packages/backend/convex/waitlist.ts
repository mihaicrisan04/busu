import { v } from "convex/values";
import { mutation } from "./_generated/server";

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;

export const join = mutation({
  args: {
    email: v.string(),
    locale: v.string(),
    platform: v.optional(v.union(v.literal("ios"), v.literal("android"))),
  },
  handler: async (ctx, { email, locale, platform }) => {
    const normalized = email.trim().toLowerCase();
    if (normalized.length > 254 || !EMAIL_RE.test(normalized)) {
      return { status: "invalid" as const };
    }

    const target = platform ?? "ios";
    const rows = await ctx.db
      .query("waitlist")
      .withIndex("by_email", (q) => q.eq("email", normalized))
      .collect();
    if (rows.some((row) => (row.platform ?? "ios") === target)) {
      return { status: "already_joined" as const };
    }

    await ctx.db.insert("waitlist", {
      email: normalized,
      locale: locale === "en" ? "en" : "ro",
      platform: target,
    });
    return { status: "joined" as const };
  },
});
