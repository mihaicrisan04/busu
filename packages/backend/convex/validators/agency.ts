import { v } from "convex/values";

// Agency validator for API responses - matches Tranzy API contract
export const agencyApiValidator = v.object({
  agency_id: v.union(v.number(), v.string()),
  agency_name: v.string(),
  agency_url: v.optional(v.union(v.string(), v.null())),
  agency_timezone: v.optional(v.union(v.string(), v.null())),
  agency_lang: v.optional(v.union(v.string(), v.null())),
});
