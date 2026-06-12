export default {
  providers: [
    {
      // Clerk JWT issuer domain, e.g. https://your-app.clerk.accounts.dev
      // Set on the Convex deployment: npx convex env set CLERK_JWT_ISSUER_DOMAIN <url>
      domain: process.env.CLERK_JWT_ISSUER_DOMAIN,
      applicationID: "convex",
    },
  ],
};
