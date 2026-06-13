import { v } from "convex/values";
import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { pick, tranzyFetch } from "./lib";

const BATCH_SIZE = 500;

export const fetchShapes = internalAction({
  args: {
    insertOnly: v.optional(v.boolean()),
  },
  handler: async (ctx, { insertOnly = false }) => {
    try {
      const shapes = await tranzyFetch<
        Array<{
          shape_id: string;
          shape_pt_lat: number;
          shape_pt_lon: number;
          shape_pt_sequence: number;
          shape_dist_traveled?: number | null;
        }>
      >({ endpoint: "shapes" });

      console.log(
        `Fetched ${shapes.length} shapes, processing in batches of ${BATCH_SIZE}`,
      );

      let totalInserted = 0;
      let totalUpdated = 0;

      // Process in batches
      for (let i = 0; i < shapes.length; i += BATCH_SIZE) {
        const batch = shapes.slice(i, i + BATCH_SIZE);
        console.log(
          `Processing batch ${Math.floor(i / BATCH_SIZE) + 1}/${Math.ceil(shapes.length / BATCH_SIZE)}: ${batch.length} shapes`,
        );

        const result = await ctx.runMutation(internal.shapes.updateShapes, {
          shapes: pick(batch, [
            "shape_id",
            "shape_pt_lat",
            "shape_pt_lon",
            "shape_pt_sequence",
            "shape_dist_traveled",
          ]),
          insertOnly,
        });
        totalInserted += result.inserted;
        totalUpdated += result.updated;
      }

      console.log(
        `Completed: ${totalInserted} inserted, ${totalUpdated} updated`,
      );
      return {
        success: true,
        count: shapes.length,
        inserted: totalInserted,
        updated: totalUpdated,
      };
    } catch (error) {
      console.error("Failed to fetch shapes:", error);
      throw error;
    }
  },
});
