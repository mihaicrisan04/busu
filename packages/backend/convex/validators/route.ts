import { v } from "convex/values";

// Route validator for API responses - matches Tranzy API contract
// API returns explicit nulls, so we use v.union(type, v.null())
export const routeApiValidator = v.object({
  route_id: v.number(),
  agency_id: v.number(),
  route_short_name: v.string(),
  route_long_name: v.string(),
  route_color: v.string(),
  route_type: v.number(),
  route_desc: v.string(),
});
