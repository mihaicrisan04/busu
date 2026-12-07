import type { Locale } from "../core/copy";
import { indexHtml } from "../core/page";
import { html, type Routes } from "../core/server";
import { sheetHtml, slideHtml } from "./layouts";
import { type Frame, frames } from "./post";
import { posts } from "./posts";

const isFrame = (value = ""): value is Frame => value in frames;
const findPost = (slug = "") => posts.find((p) => p.slug === slug);

export const socialRoutes: Routes = {
  social: ([first, ...rest]) => {
    if (!first) return html(indexHtml("Social posts", "social", posts));
    if (first === "slide") {
      const [slug, locale, frame, n] = rest;
      const post = findPost(slug);
      if (!post?.locales.includes(locale as Locale) || !isFrame(frame))
        return null;
      return html(slideHtml(post, Number(n) - 1, locale as Locale, frame));
    }
    if (first === "sheet") {
      const [slug, locale] = rest;
      const post = findPost(slug);
      return post?.locales.includes(locale as Locale)
        ? html(sheetHtml(post, locale as Locale, "output"))
        : null;
    }
    const post = findPost(first);
    const locale = (rest[0] ?? "ro") as Locale;
    return post?.locales.includes(locale)
      ? html(sheetHtml(post, locale, "live"))
      : null;
  },
};
