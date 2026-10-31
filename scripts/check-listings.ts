// Checks the store listing fields against App Store Connect and Google Play limits.
// Usage: bun scripts/check-listings.ts

const stores = {
  "docs/app-store/listing.md": {
    name: 30,
    subtitle: 30,
    promo: 170,
    keywords: 100,
    description: 4000,
  },
  "docs/play-store/listing.md": { title: 30, short: 80, full: 4000 },
} satisfies Record<string, Record<string, number>>;

let failed = false;
for (const [path, limits] of Object.entries(stores)) {
  console.log(path);
  const listing = await Bun.file(new URL(`../${path}`, import.meta.url)).text();
  const fields = listing.matchAll(
    /<!-- listing:(\w+):(\w+) -->\n```\n([\s\S]*?)\n```/g,
  );
  for (const [, locale, field, value] of fields) {
    const limit = limits[field as keyof typeof limits] as number | undefined;
    const length = [...value].length;
    const problems = [
      limit === undefined && "unknown field",
      limit !== undefined && length > limit && `${length}/${limit} chars`,
      field === "keywords" && /,\s/.test(value) && "space after comma",
    ].filter(Boolean);
    failed ||= problems.length > 0;
    console.log(
      `${problems.length ? "✗" : "✓"} ${locale} ${field}: ${length}/${limit ?? "?"}${problems.length ? ` (${problems.join(", ")})` : ""}`,
    );
  }
}
process.exit(failed ? 1 : 0);
