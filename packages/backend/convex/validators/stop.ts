import { v } from "convex/values";

// Stop validator for API responses - matches Tranzy API contract
export const stopApiValidator = v.object({
  stop_id: v.number(),
  stop_name: v.string(),
  stop_desc: v.optional(v.union(v.string(), v.null())),
  stop_lat: v.number(),
  stop_lon: v.number(),
  location_type: v.optional(
    v.union(
      v.literal(0),
      v.literal(1),
      v.literal(2),
      v.literal(3),
      v.literal(4),
      v.null(),
    ),
  ),
  stop_code: v.union(v.string(), v.null()),
});
