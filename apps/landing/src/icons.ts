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

// android robot head, monochrome so it follows currentColor
export const androidGlyph = `<svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M17.6 9.48l1.84-3.18c.16-.31.04-.69-.26-.85a.63.63 0 0 0-.83.22l-1.88 3.24a11.43 11.43 0 0 0-8.94 0L5.65 5.67a.64.64 0 0 0-.87-.2c-.28.18-.37.54-.22.83L6.4 9.48A10.81 10.81 0 0 0 1 18h22a10.81 10.81 0 0 0-5.4-8.52zM7 15.25a1.25 1.25 0 1 1 0-2.5 1.25 1.25 0 0 1 0 2.5zm10 0a1.25 1.25 0 1 1 0-2.5 1.25 1.25 0 0 1 0 2.5z"/></svg>`;
