import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { syncArgs } from "../syncJob";
import { int, optStr, STATIC_FETCH, str } from "./lib";
import { type Mirror, mirrorJob, mirrorMutation, type Written } from "./mirror";

const mirror: Mirror<"agencies"> = {
  job: "sync-agencies",
  table: "agencies",
  key: (row) => row.agencyId,
};

export const updateAgencies = mirrorMutation(mirror);

export const fetchAgencies = internalAction({
  args: syncArgs,
  handler: mirrorJob(mirror, {
    endpoint: "agency",
    fetch: { ...STATIC_FETCH, requiresAgency: false },
    read: (a) => ({
      agencyId: int(a.agency_id, "agency_id"),
      agencyName: str(a.agency_name, "agency_name"),
      agencyUrl: optStr(a.agency_url, "agency_url"),
      agencyTimezone: optStr(a.agency_timezone, "agency_timezone"),
      agencyLang: optStr(a.agency_lang, "agency_lang"),
    }),
    write: (ctx, args): Promise<Written> =>
      ctx.runMutation(internal.tranzy.agencies.updateAgencies, args),
  }),
});
