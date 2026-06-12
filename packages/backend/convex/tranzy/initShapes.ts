import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { tranzyFetch } from "./lib";

const BATCH_SIZE = 5000;

// One-time bulk import of shapes, batched to stay under Convex argument
// size limits. Run manually from the dashboard to populate or refresh
// shapes data (typically once per month or less).
export const initShapes = internalAction({
  args: {},
  handler: async (ctx) => {
    const shapes = await tranzyFetch<
      Array<{
        shape_id: string;
        shape_pt_lat: number;
        shape_pt_lon: number;
        shape_pt_sequence: number;
        shape_dist_traveled?: number | null;
      }>
    >({ endpoint: "shapes" });

    const batchCount = Math.ceil(shapes.length / BATCH_SIZE);
    let inserted = 0;
    let updated = 0;

    for (let i = 0; i < shapes.length; i += BATCH_SIZE) {
      const batch = shapes.slice(i, i + BATCH_SIZE);
      const batchNumber = Math.floor(i / BATCH_SIZE) + 1;
      const result = await ctx.runMutation(internal.shapes.updateShapes, {
        shapes: batch,
      });
      inserted += result.inserted;
      updated += result.updated;
      console.log(
        `Shapes init [${batchNumber}/${batchCount}]: +${result.inserted} inserted, ~${result.updated} updated`,
      );
    }

    return { success: true, total: shapes.length, inserted, updated };
  },
});
