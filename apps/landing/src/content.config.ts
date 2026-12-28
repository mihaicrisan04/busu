import { defineCollection } from "astro:content";
import { glob } from "astro/loaders";
import { z } from "astro/zod";
import {
  APP_STORE_LIMIT,
  appStoreText,
  NOTE_MAX_LENGTH,
  NOTES_MAX_BULLETS,
  PLAY_LIMIT,
  playText,
  WHATS_NEW_ACTIONS,
  WHATS_NEW_CHIPS,
  WHATS_NEW_GRAPHICS,
  WHATS_NEW_ICONS,
  WHATS_NEW_MAX_ITEMS,
  WHATS_NEW_TAB_MAX,
} from "./release-notes";

// One file per version in releases/ at the repo root. The website changelog, App Store and
// TestFlight text, Play notes and the GitHub Release all come from it (bun scripts/release-notes.ts).
// Strict, so an unquoted comma in `{ ro: a, b, en: c }` fails as a stray key instead of cutting the text.
const perLanguage = <T extends z.ZodType>(value: T) =>
  z.object({ ro: value, en: value }).strict();

const note = z
  .string()
  .min(1)
  .max(NOTE_MAX_LENGTH)
  .regex(/^[^—]*$/, "no em dashes (docs/copy.md)");
const text = perLanguage(z.string().min(1));
const tab = perLanguage(z.string().min(1).max(WHATS_NEW_TAB_MAX));

const releases = defineCollection({
  loader: glob({ pattern: "*.yml", base: "../../releases" }),
  schema: z
    .object({
      version: z.string().regex(/^\d+\.\d+\.\d+$/),
      // set when the version reaches users; the changelog hides it until then
      released: z.coerce.date().nullable(),
      platforms: z.array(z.enum(["ios", "android"])).min(1),
      notes: perLanguage(z.array(note).min(1).max(NOTES_MAX_BULLETS)),
      play: perLanguage(z.string()).optional(),
      testers: perLanguage(z.string()).partial().optional(),
      highlights: z
        .object({
          items: z
            .array(
              z.object({
                icon: z.enum(WHATS_NEW_ICONS),
                title: text,
                body: text,
                graphic: z.enum(WHATS_NEW_GRAPHICS).optional(),
                tab: tab.optional(),
                chip: z.enum(WHATS_NEW_CHIPS).optional(),
                action: z.enum(WHATS_NEW_ACTIONS).optional(),
                android: z
                  .object({
                    title: text.optional(),
                    body: text.optional(),
                    tab: tab.optional(),
                    afterGift: z.object({ title: text, body: text }).optional(),
                  })
                  .optional(),
                afterGift: z
                  .object({
                    title: text,
                    body: text,
                    action: z.enum(WHATS_NEW_ACTIONS).optional(),
                  })
                  .optional(),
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
