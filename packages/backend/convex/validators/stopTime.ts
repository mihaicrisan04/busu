import { v } from "convex/values";

// StopTime validator for API responses - matches Tranzy API contract
export const stopTimeApiValidator = v.object({
  trip_id: v.string(),
  arrival_time: v.optional(v.union(v.string(), v.null())),
  departure_time: v.optional(v.union(v.string(), v.null())),
  stop_id: v.number(),
  stop_sequence: v.number(),
  stop_headsign: v.optional(v.union(v.string(), v.null())),
  pickup_type: v.optional(v.union(v.number(), v.null())),
  drop_off_type: v.optional(v.union(v.number(), v.null())),
  shape_dist_traveled: v.optional(v.union(v.number(), v.null())),
  timepoint: v.optional(v.union(v.number(), v.null())),
});
