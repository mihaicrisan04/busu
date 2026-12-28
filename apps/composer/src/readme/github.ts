// The READMEs as GitHub shows them, for measuring and for looking at. Needs a logged-in `gh`, which renders the Markdown.
import { $ } from "bun";
import { type Browser, chromium } from "playwright";
import type { Locale } from "../core/copy";
import { repo } from "../core/page";

export const READMES: Record<Locale, string> = {
  en: "README.md",
  ro: "README.ro.md",
};

const CDN = "https://cdn.jsdelivr.net/npm";
const sheet = await fetch(
  `${CDN}/github-markdown-css@5.8.1/github-markdown.css`,
);
if (!sheet.ok) throw new Error(`GitHub's stylesheet: HTTP ${sheet.status}`);
const css = await sheet.text();
const styles = `${css}
  @font-face { font-family: "Mona Sans VF"; font-weight: 200 900; src: url("${CDN}/@fontsource-variable/mona-sans@5.2.6/files/mona-sans-latin-wght-normal.woff2"); }
  body { margin: 0; }
  .markdown-body { padding-block: 32px; font-family: "Mona Sans VF", -apple-system, sans-serif; }`;

export async function github() {
  const html = Object.fromEntries(
    await Promise.all(
      Object.entries(READMES).map(async ([locale, file]) => [
        locale,
        await $`gh api markdown -f mode=gfm -F text=@${repo(file)}`.text(),
      ]),
    ),
  );
  const server = Bun.serve({
    port: 0,
    async fetch(request) {
      const { pathname, searchParams } = new URL(request.url);
      const body = html[pathname.slice(1)];
      if (body)
        return new Response(
          `<!doctype html><meta charset="utf-8"><style>${styles}</style><article class="markdown-body" style="padding-inline:calc(50% - ${searchParams.get("column")}px / 2)">${body}</article>`,
          { headers: { "content-type": "text/html" } },
        );
      const file = Bun.file(repo(pathname));
      if (!(await file.exists())) return new Response(null, { status: 404 });
      // what raw.githubusercontent.com sends with a picture
      return new Response(file, {
        headers: {
          "content-security-policy":
            "default-src 'none'; style-src 'unsafe-inline'; sandbox",
        },
      });
    },
  });
  const browser: Browser = await chromium.launch({ channel: "chrome" });
  return {
    // a README at a window width, in the column GitHub gives it there
    async open(
      locale: Locale,
      window: number,
      column: number,
      colorScheme: "light" | "dark" = "light",
    ) {
      const page = await browser.newPage({
        viewport: { width: window, height: 900 },
        deviceScaleFactor: 2,
        colorScheme,
      });
      await page.goto(`${server.url}${locale}?column=${column}`, {
        waitUntil: "networkidle",
      });
      await page.evaluate(() => document.fonts.ready);
      return page;
    },
    async close() {
      await browser.close();
      server.stop(true);
    },
  };
}
