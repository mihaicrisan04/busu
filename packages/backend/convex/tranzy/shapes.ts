import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { type SyncResult, syncArgs, syncJob } from "../sentry";
import { pick, tranzyFetch } from "./lib";

// Points per mutation; whole shapes only, so a batch can overshoot by one shape.
const BATCH_SIZE = 2000;

type ShapePoint = {
  shape_id: string;
  shape_pt_lat: number;
  shape_pt_lon: number;
  shape_pt_sequence: number;
  shape_dist_traveled?: number | null;
};

export const fetchShapes = internalAction({
  args: syncArgs,
  handler: syncJob("sync-shapes", async (ctx): Promise<SyncResult> => {
    const points = pick(
      await tranzyFetch<ShapePoint[]>({ endpoint: "shapes" }),
      [
        "shape_id",
        "shape_pt_lat",
        "shape_pt_lon",
        "shape_pt_sequence",
        "shape_dist_traveled",
      ],
    );
    if (points.length === 0) {
      return { outcome: "degraded", reason: "empty feed" };
    }

    const byShape = new Map<string, ShapePoint[]>();
    for (const point of points) {
      const shapePoints = byShape.get(point.shape_id);
      if (shapePoints) shapePoints.push(point);
      else byShape.set(point.shape_id, [point]);
    }

    const totals = { inserted: 0, updated: 0, deleted: 0 };
    let batch: ShapePoint[] = [];
    const flush = async () => {
      const result = await ctx.runMutation(internal.shapes.updateShapes, {
        shapes: batch,
      });
      totals.inserted += result.inserted;
      totals.updated += result.updated;
      totals.deleted += result.deleted;
      batch = [];
    };
    for (const shapePoints of byShape.values()) {
      batch.push(...shapePoints);
      if (batch.length >= BATCH_SIZE) await flush();
    }
    if (batch.length > 0) await flush();

    for (let done = false; !done; ) {
      const result = await ctx.runMutation(internal.shapes.pruneShapes, {
        shapeIds: [...byShape.keys()],
      });
      totals.deleted += result.deleted;
      done = result.done;
    }

    console.log("Shapes sync:", totals);
    return { outcome: "accepted", count: points.length };
  }),
});
