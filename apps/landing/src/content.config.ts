import { defineCollection, z } from "astro:content";
import { glob } from "astro/loaders";
import {
  APP_STORE_LIMIT,
  appStoreText,
  PLAY_LIMIT,
  playText,
  WHATS_NEW_HEROES,
  WHATS_NEW_ICONS,
  WHATS_NEW_MAX_ITEMS,
} from "./release-notes";

// One file per version in releases/ at the repo root. The website changelog, App Store and
// TestFlight text, Play notes and the GitHub Release all come from it (bun scripts/release-notes.ts).
const perLanguage = <T extends z.ZodTypeAny>(value: T) =>
  z.object({ ro: value, en: value });

const releases = defineCollection({
  loader: glob({ pattern: "*.yml", base: "../../releases" }),
  schema: z
    .object({
      version: z.string().regex(/^\d+\.\d+\.\d+$/),
      // set when the version reaches users; the changelog hides it until then
      released: z.coerce.date().nullable(),
      platforms: z.array(z.enum(["ios", "android"])).min(1),
      notes: perLanguage(z.array(z.string().min(1)).min(1)),
      play: perLanguage(z.string()).optional(),
      testers: perLanguage(z.string()).partial().optional(),
      highlights: z
        .object({
          hero: z.enum(WHATS_NEW_HEROES).optional(),
          items: z
            .array(
              z.object({
                icon: z.enum(WHATS_NEW_ICONS),
                title: perLanguage(z.string().min(1)),
                body: perLanguage(z.string().min(1)),
              }),
            )
            .min(1)
            .max(WHATS_NEW_MAX_ITEMS),
        })
        .optional(),
    })
    .superRefine((release, ctx) => {
      if (release.highlights && !release.version.endsWith(".0"))
        ctx.addIssue({
          code: "custom",
          message:
            "patches don't get highlights: the What's New sheet is for x.y.0",
        });
      for (const locale of ["ro", "en"] as const) {
        if (appStoreText(release, locale).length > APP_STORE_LIMIT)
          ctx.addIssue({
            code: "custom",
            message: `${locale} notes are over the App Store's ${APP_STORE_LIMIT} characters`,
          });
        if (
          release.platforms.includes("android") &&
          playText(release, locale).length > PLAY_LIMIT
        )
          ctx.addIssue({
            code: "custom",
            message: `${locale} is over Play's ${PLAY_LIMIT} characters: add or shorten play.${locale}`,
          });
      }
    }),
});

export const collections = { releases };
