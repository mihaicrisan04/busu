// Checks both READMEs at the column widths GitHub uses: every picture touches the last one and every stop is level
// with its heading. Usage: bun src/readme/check.ts
import type { Locale } from "../core/copy";
import { github, READMES } from "./github";

// window width → README column, as measured on github.com
const COLUMNS = [
  [360, 294],
  [390, 324],
  [430, 364],
  [543, 477],
  [544, 446],
  [768, 406],
  [767, 669],
  [900, 538],
  [1012, 570],
  [1100, 658],
  [1279, 837],
  [1280, 838],
];

const site = await github();
const problems = (
  await Promise.all(
    (Object.keys(READMES) as Locale[]).flatMap((locale) =>
      COLUMNS.map(async ([window, column]) => {
        const page = await site.open(locale, window, column);
        const found = await page.evaluate(async () => {
          const problems: string[] = [];
          let last = 0;
          for (const img of document.querySelectorAll("img")) {
            const { top, bottom } = img.getBoundingClientRect();
            const name = img.currentSrc.split("/readme/")[1];
            if (last && Math.abs(top - last) > 0.5)
              problems.push(`${name} starts ${top - last}px off`);
            last = bottom;
            if (!name.includes("line-")) continue;
            const heading = [...document.querySelectorAll("h1,h2")].find(
              (el) =>
                img.compareDocumentPosition(el) &
                Node.DOCUMENT_POSITION_FOLLOWING,
            );
            const svg = new DOMParser().parseFromString(
              await (await fetch(img.currentSrc)).text(),
              "image/svg+xml",
            );
            const range = document.createRange();
            range.selectNodeContents(heading as Element);
            const text = range.getClientRects()[0];
            const off =
              text.top +
              text.height / 2 -
              top -
              Number(svg.querySelector("circle")?.getAttribute("cy"));
            if (Math.abs(off) > 2)
              problems.push(
                `${name}: the stop is ${off}px off "${heading?.textContent}"`,
              );
          }
          return problems;
        });
        await page.close();
        return found.map((problem) => `${locale} at ${window}: ${problem}`);
      }),
    ),
  )
).flat();
await site.close();
for (const problem of problems) console.error(problem);
console.log(
  `${problems.length} problems in ${COLUMNS.length} widths, ${Object.keys(READMES).length} languages`,
);
process.exit(problems.length ? 1 : 0);
