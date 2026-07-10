// inline glyphs embedded inside the display headlines — Icons8 ios-filled
// bus/tram PNGs (public/glyph-*.png), colored via CSS mask so they follow
// currentColor like the laurels
const bus = `<span class="glyph glyph-bus"></span>`;
const tram = `<span class="glyph glyph-tram glyph-accent"></span>`;

const glyphs: Record<string, string> = { bus, tram };

export function headlineHtml(headline: string): string {
  // the space before a glyph becomes non-breaking so it never wraps alone
  return headline
    .split("\n")
    .map((line) =>
      line.replace(
        / ?\[(\w+)\]/g,
        (m, name: string) =>
          (m.startsWith(" ") ? "\u00A0" : "") + (glyphs[name] ?? ""),
      ),
    )
    .join("<br />");
}

// laurel branches (public/laurel-*.png via CSS mask so they follow currentColor)
export const laurelLeft = `<span class="laurel laurel-l"></span>`;
export const laurelRight = `<span class="laurel laurel-r"></span>`;
