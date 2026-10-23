// Checks assets/app-store/listing.md fields against App Store Connect limits.
// Usage: bun assets/app-store/check-listing.ts

const limits = {
  name: 30,
  subtitle: 30,
  promo: 170,
  keywords: 100,
  description: 4000,
} as const;

const listing = await Bun.file(new URL("listing.md", import.meta.url)).text();
const fields = listing.matchAll(
  /<!-- listing:(\w+):(\w+) -->\n```\n([\s\S]*?)\n```/g,
);

let failed = false;
for (const [, locale, field, value] of fields) {
  const limit = limits[field as keyof typeof limits];
  const length = [...value].length;
  const problems = [
    length > limit && `${length}/${limit} chars`,
    field === "keywords" && /,\s/.test(value) && "space after comma",
  ].filter(Boolean);
  failed ||= problems.length > 0;
  console.log(
    `${problems.length ? "✗" : "✓"} ${locale} ${field}: ${length}/${limit}${problems.length ? ` (${problems.join(", ")})` : ""}`,
  );
}
process.exit(failed ? 1 : 0);
