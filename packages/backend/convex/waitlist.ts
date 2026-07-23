import { v } from "convex/values";
import { mutation } from "./_generated/server";

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;

export const join = mutation({
  args: { email: v.string(), locale: v.string() },
  handler: async (ctx, { email, locale }) => {
    const normalized = email.trim().toLowerCase();
    if (normalized.length > 254 || !EMAIL_RE.test(normalized)) {
      return { status: "invalid" as const };
    }

    const existing = await ctx.db
      .query("waitlist")
      .withIndex("by_email", (q) => q.eq("email", normalized))
      .first();
    if (existing) return { status: "already_joined" as const };

    await ctx.db.insert("waitlist", {
      email: normalized,
      locale: locale === "en" ? "en" : "ro",
    });
    return { status: "joined" as const };
  },
});
