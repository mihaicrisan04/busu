// RevenueCat's REST API v1, with the server's secret key.
export const subscriberUrl = (appUserId: string, ...path: string[]) =>
  `https://api.revenuecat.com/v1/subscribers/${[appUserId, ...path].map(encodeURIComponent).join("/")}`;

export const callRevenueCat = (
  url: string,
  key: string,
  method: "GET" | "POST" = "GET",
) =>
  fetch(url, {
    method,
    headers: { authorization: `Bearer ${key}` },
    signal: AbortSignal.timeout(10_000),
  });
