import { httpRouter } from "convex/server";
import { revenueCat } from "./plus/webhook";

const http = httpRouter();

http.route({
  path: "/revenuecat/webhook",
  method: "POST",
  handler: revenueCat,
});

export default http;
