import { serve } from "./server";

const server = serve(4329);
console.log(
  `store shots preview: ${server.url}  (single slide: ${server.url}slide/ro/live-map, promo art: ${server.url}promos)`,
);
