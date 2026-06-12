import { v } from "convex/values";

// Vehicle validator for API responses - matches Tranzy API contract
// API returns explicit nulls, so we use v.union(type, v.null())
export const vehicleApiValidator = v.object({
  id: v.union(v.number(), v.null()),
  label: v.union(v.string(), v.null()),
  latitude: v.union(v.number(), v.null()),
  longitude: v.union(v.number(), v.null()),
  timestamp: v.union(v.string(), v.null()),
  speed: v.union(v.number(), v.null()),
  route_id: v.union(v.number(), v.null()),
  trip_id: v.union(v.string(), v.null()),
  vehicle_type: v.union(v.number(), v.null()),
  bike_accessible: v.union(v.string(), v.null()),
  wheelchair_accessible: v.union(v.string(), v.null()),
});
