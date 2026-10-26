import { Crons } from "@convex-dev/crons";
import { components } from "./_generated/api";
import { internalMutation, internalQuery } from "./_generated/server";

// Cutover only: the sync jobs move to native crons (crons.ts). Clear the
// component's registrations, confirm its scheduler drained, then deploy the
// commit that unmounts it.
const crons = new Crons(components.crons);

export const listAllCrons = internalQuery({
  args: {},
  handler: async (ctx) => crons.list(ctx),
});

export const deleteAllComponentCrons = internalMutation({
  args: {},
  handler: async (ctx): Promise<{ deleted: string[] }> => {
    const deleted: string[] = [];
    for (const cron of await crons.list(ctx)) {
      await crons.delete(ctx, { id: cron.id });
      deleted.push(cron.name ?? cron.id);
    }
    return { deleted };
  },
});
