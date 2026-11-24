import { serve } from "./core/server";
import { emailRoutes } from "./email/routes";
import { socialRoutes } from "./social/routes";
import { storeRoutes } from "./store/routes";

const server = serve({ ...storeRoutes, ...socialRoutes, ...emailRoutes }, 4329);
console.log(
  `composer preview: ${server.url}  (store slide: ${server.url}slide/ro/live-map, Play shots: ${server.url}play, promo art: ${server.url}promos, social posts: ${server.url}social, emails: ${server.url}email)`,
);
