import { v } from "convex/values";

// One stored point of a shape, as the shapes sync passes it per shape
export const shapePointValidator = v.object({
  shapePtSequence: v.number(),
  shapePtLat: v.number(),
  shapePtLon: v.number(),
  shapeDistTraveled: v.optional(v.number()),
});
