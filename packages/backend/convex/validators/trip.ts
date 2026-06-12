import { v } from "convex/values";

// Trip validator for API responses - matches Tranzy API contract
export const tripApiValidator = v.object({
  route_id: v.number(),
  trip_id: v.string(),
  trip_headsign: v.string(),
  direction_id: v.union(v.literal(0), v.literal(1)),
  block_id: v.union(v.number(), v.null()),
  shape_id: v.string(),
  wheelchair_accessible: v.optional(v.union(v.number(), v.null())),
  bikes_allowed: v.optional(v.union(v.number(), v.null())),
});
