import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { shapeApiValidator } from "./validators/shape";

export const updateShapes = internalMutation({
  args: {
    shapes: v.array(shapeApiValidator),
    insertOnly: v.optional(v.boolean()),
  },
  handler: async (ctx, { shapes, insertOnly = false }) => {
    let updated = 0;
    let inserted = 0;

    for (const shapeData of shapes) {
      if (insertOnly) {
        // Fast path: skip existence check for initial load
        await ctx.db.insert("shapes", {
          shapeId: shapeData.shape_id,
          shapePtLat: shapeData.shape_pt_lat,
          shapePtLon: shapeData.shape_pt_lon,
          shapePtSequence: shapeData.shape_pt_sequence,
          shapeDistTraveled: shapeData.shape_dist_traveled ?? undefined,
        });
        inserted++;
      } else {
        // Use index lookup instead of loading all shapes into memory
        const existing = await ctx.db
          .query("shapes")
          .withIndex("by_shape_sequence", (q) =>
            q
              .eq("shapeId", shapeData.shape_id)
              .eq("shapePtSequence", shapeData.shape_pt_sequence),
          )
          .first();

        if (existing) {
          await ctx.db.patch(existing._id, {
            shapePtLat: shapeData.shape_pt_lat,
            shapePtLon: shapeData.shape_pt_lon,
            shapeDistTraveled: shapeData.shape_dist_traveled ?? undefined,
          });
          updated++;
        } else {
          await ctx.db.insert("shapes", {
            shapeId: shapeData.shape_id,
            shapePtLat: shapeData.shape_pt_lat,
            shapePtLon: shapeData.shape_pt_lon,
            shapePtSequence: shapeData.shape_pt_sequence,
            shapeDistTraveled: shapeData.shape_dist_traveled ?? undefined,
          });
          inserted++;
        }
      }
    }

    console.log(`Shapes sync: ${inserted} inserted, ${updated} updated`);

    return { inserted, updated };
  },
});
