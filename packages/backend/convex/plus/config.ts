// What the backend knows about Busu+ (BUSU-16), in one place.
export const PLUS = {
  // everyone has Busu+ through 8 March 2027, until 9 March 00:00
  // Europe/Bucharest; the apps compile the same moment
  giftEndsAt: Date.parse("2027-03-09T00:00:00+02:00"),
  entitlement: "plus",
  // store product ids → what they sell; Play subscriptions are
  // "<subscription>:<base plan>"
  products: {
    "com.mihaicrisan.busucluj.yearly": "yearly",
    "com.mihaicrisan.busucluj.monthly": "monthly",
    "com.mihaicrisan.busucluj.lifetime": "lifetime",
    "plus:yearly": "yearly",
    "plus:monthly": "monthly",
    lifetime: "lifetime",
  },
  // a customer looked up through the RevenueCat REST API is trusted this long;
  // webhook state is trusted until the next event
  lookupTrustMs: 6 * 60 * 60_000,
  // REST lookups one action may make, so junk ids can't fan out
  lookupsPerRun: 10,
} as const;
