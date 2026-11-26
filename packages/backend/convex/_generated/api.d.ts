/* eslint-disable */
/**
 * Generated `api` utility.
 *
 * THIS CODE IS AUTOMATICALLY GENERATED.
 *
 * To regenerate, run `npx convex dev`.
 * @module
 */

import type * as actions from "../actions.js";
import type * as activity from "../activity.js";
import type * as agencies from "../agencies.js";
import type * as apns from "../apns.js";
import type * as arrivals from "../arrivals.js";
import type * as calendar from "../calendar.js";
import type * as city from "../city.js";
import type * as crons from "../crons.js";
import type * as ctp_landingRebuild from "../ctp/landingRebuild.js";
import type * as ctp_lib from "../ctp/lib.js";
import type * as ctp_schedules from "../ctp/schedules.js";
import type * as etaAccuracy from "../etaAccuracy.js";
import type * as etaLearning from "../etaLearning.js";
import type * as etaModel from "../etaModel.js";
import type * as history from "../history.js";
import type * as http from "../http.js";
import type * as live from "../live.js";
import type * as liveActivities from "../liveActivities.js";
import type * as mcp_http from "../mcp/http.js";
import type * as mcp_limits from "../mcp/limits.js";
import type * as mcp_protocol from "../mcp/protocol.js";
import type * as mcp_search from "../mcp/search.js";
import type * as mcp_tools from "../mcp/tools.js";
import type * as mcp_usage from "../mcp/usage.js";
import type * as network from "../network.js";
import type * as outbound from "../outbound.js";
import type * as plus_access from "../plus/access.js";
import type * as plus_config from "../plus/config.js";
import type * as plus_customers from "../plus/customers.js";
import type * as plus_playRenewal from "../plus/playRenewal.js";
import type * as plus_rest from "../plus/rest.js";
import type * as plus_state from "../plus/state.js";
import type * as plus_stats from "../plus/stats.js";
import type * as plus_webhook from "../plus/webhook.js";
import type * as queries from "../queries.js";
import type * as realtimeHealth from "../realtimeHealth.js";
import type * as routes from "../routes.js";
import type * as schedules from "../schedules.js";
import type * as sentry from "../sentry.js";
import type * as shapes from "../shapes.js";
import type * as stopTimes from "../stopTimes.js";
import type * as stopTimetable from "../stopTimetable.js";
import type * as stops from "../stops.js";
import type * as sync from "../sync.js";
import type * as syncHealth from "../syncHealth.js";
import type * as syncJob from "../syncJob.js";
import type * as syncSchedules from "../syncSchedules.js";
import type * as timetable from "../timetable.js";
import type * as tranzy_agencies from "../tranzy/agencies.js";
import type * as tranzy_lib from "../tranzy/lib.js";
import type * as tranzy_routes from "../tranzy/routes.js";
import type * as tranzy_shapes from "../tranzy/shapes.js";
import type * as tranzy_stopTimes from "../tranzy/stopTimes.js";
import type * as tranzy_stops from "../tranzy/stops.js";
import type * as tranzy_trips from "../tranzy/trips.js";
import type * as tranzy_usage from "../tranzy/usage.js";
import type * as tranzy_vehicles from "../tranzy/vehicles.js";
import type * as tripRuns from "../tripRuns.js";
import type * as trips from "../trips.js";
import type * as validators_agency from "../validators/agency.js";
import type * as validators_route from "../validators/route.js";
import type * as validators_schedule from "../validators/schedule.js";
import type * as validators_shape from "../validators/shape.js";
import type * as validators_stop from "../validators/stop.js";
import type * as validators_stopTime from "../validators/stopTime.js";
import type * as validators_syncOutcome from "../validators/syncOutcome.js";
import type * as validators_trip from "../validators/trip.js";
import type * as validators_vehicle from "../validators/vehicle.js";
import type * as vehicles from "../vehicles.js";
import type * as waitlist from "../waitlist.js";

import type {
  ApiFromModules,
  FilterApi,
  FunctionReference,
} from "convex/server";

declare const fullApi: ApiFromModules<{
  actions: typeof actions;
  activity: typeof activity;
  agencies: typeof agencies;
  apns: typeof apns;
  arrivals: typeof arrivals;
  calendar: typeof calendar;
  city: typeof city;
  crons: typeof crons;
  "ctp/landingRebuild": typeof ctp_landingRebuild;
  "ctp/lib": typeof ctp_lib;
  "ctp/schedules": typeof ctp_schedules;
  etaAccuracy: typeof etaAccuracy;
  etaLearning: typeof etaLearning;
  etaModel: typeof etaModel;
  history: typeof history;
  http: typeof http;
  live: typeof live;
  liveActivities: typeof liveActivities;
  "mcp/http": typeof mcp_http;
  "mcp/limits": typeof mcp_limits;
  "mcp/protocol": typeof mcp_protocol;
  "mcp/search": typeof mcp_search;
  "mcp/tools": typeof mcp_tools;
  "mcp/usage": typeof mcp_usage;
  network: typeof network;
  outbound: typeof outbound;
  "plus/access": typeof plus_access;
  "plus/config": typeof plus_config;
  "plus/customers": typeof plus_customers;
  "plus/playRenewal": typeof plus_playRenewal;
  "plus/rest": typeof plus_rest;
  "plus/state": typeof plus_state;
  "plus/stats": typeof plus_stats;
  "plus/webhook": typeof plus_webhook;
  queries: typeof queries;
  realtimeHealth: typeof realtimeHealth;
  routes: typeof routes;
  schedules: typeof schedules;
  sentry: typeof sentry;
  shapes: typeof shapes;
  stopTimes: typeof stopTimes;
  stopTimetable: typeof stopTimetable;
  stops: typeof stops;
  sync: typeof sync;
  syncHealth: typeof syncHealth;
  syncJob: typeof syncJob;
  syncSchedules: typeof syncSchedules;
  timetable: typeof timetable;
  "tranzy/agencies": typeof tranzy_agencies;
  "tranzy/lib": typeof tranzy_lib;
  "tranzy/routes": typeof tranzy_routes;
  "tranzy/shapes": typeof tranzy_shapes;
  "tranzy/stopTimes": typeof tranzy_stopTimes;
  "tranzy/stops": typeof tranzy_stops;
  "tranzy/trips": typeof tranzy_trips;
  "tranzy/usage": typeof tranzy_usage;
  "tranzy/vehicles": typeof tranzy_vehicles;
  tripRuns: typeof tripRuns;
  trips: typeof trips;
  "validators/agency": typeof validators_agency;
  "validators/route": typeof validators_route;
  "validators/schedule": typeof validators_schedule;
  "validators/shape": typeof validators_shape;
  "validators/stop": typeof validators_stop;
  "validators/stopTime": typeof validators_stopTime;
  "validators/syncOutcome": typeof validators_syncOutcome;
  "validators/trip": typeof validators_trip;
  "validators/vehicle": typeof validators_vehicle;
  vehicles: typeof vehicles;
  waitlist: typeof waitlist;
}>;

/**
 * A utility for referencing Convex functions in your app's public API.
 *
 * Usage:
 * ```js
 * const myFunctionReference = api.myModule.myFunction;
 * ```
 */
export declare const api: FilterApi<
  typeof fullApi,
  FunctionReference<any, "public">
>;

/**
 * A utility for referencing Convex functions in your app's internal API.
 *
 * Usage:
 * ```js
 * const myFunctionReference = internal.myModule.myFunction;
 * ```
 */
export declare const internal: FilterApi<
  typeof fullApi,
  FunctionReference<any, "internal">
>;

export declare const components: {
  rateLimiter: import("@convex-dev/rate-limiter/_generated/component.js").ComponentApi<"rateLimiter">;
};
