import { v } from "convex/values";

// Shape validator for API responses - matches Tranzy API contract
export const shapeApiValidator = v.object({
  shape_id: v.string(),
  shape_pt_lat: v.number(),
  shape_pt_lon: v.number(),
  shape_pt_sequence: v.number(),
  shape_dist_traveled: v.optional(v.union(v.number(), v.null())),
});
