// inline glyphs embedded inside the display headlines — Phosphor fill set
// (phosphoricons.com, MIT) so all three share one visual style
const bus = `<span class="glyph"><svg viewBox="0 0 256 256" fill="currentColor" aria-hidden="true"><path d="M248,80v24a8,8,0,0,1-16,0V80a8,8,0,0,1,16,0ZM16,72a8,8,0,0,0-8,8v24a8,8,0,0,0,16,0V80A8,8,0,0,0,16,72Zm200-8V208a16,16,0,0,1-16,16H184a16,16,0,0,1-16-16v-8H88v8a16,16,0,0,1-16,16H56a16,16,0,0,1-16-16V64A32,32,0,0,1,72,32H184A32,32,0,0,1,216,64ZM104,148a12,12,0,1,0-12,12A12,12,0,0,0,104,148Zm72,0a12,12,0,1,0-12,12A12,12,0,0,0,176,148Zm24-76H56v40H200Z"/></svg></span>`;

const bolt = `<span class="glyph glyph-accent"><svg viewBox="0 0 256 256" fill="currentColor" aria-hidden="true"><path d="M213.85,125.46l-112,120a8,8,0,0,1-13.69-7l14.66-73.33L45.19,143.49a8,8,0,0,1-3-13l112-120a8,8,0,0,1,13.69,7L153.18,90.9l57.63,21.61a8,8,0,0,1,3,12.95Z"/></svg></span>`;

const pin = `<span class="glyph"><svg viewBox="0 0 256 256" fill="currentColor" aria-hidden="true"><path d="M128,16a88.1,88.1,0,0,0-88,88c0,75.3,80,132.17,83.41,134.55a8,8,0,0,0,9.18,0C136,236.17,216,179.3,216,104A88.1,88.1,0,0,0,128,16Zm0,56a32,32,0,1,1-32,32A32,32,0,0,1,128,72Z"/></svg></span>`;

const glyphs: Record<string, string> = { bus, bolt, pin };

export function headlineHtml(headline: string): string {
  return headline
    .split("\n")
    .map((line) =>
      line.replace(/\[(\w+)\]/g, (_, name: string) => glyphs[name] ?? ""),
    )
    .join("<br />");
}

// classic laurel branches (Wikimedia Commons, CC0) served from /public,
// colored via CSS mask so they follow currentColor
export const laurelLeft = `<span class="laurel laurel-l"></span>`;
export const laurelRight = `<span class="laurel laurel-r"></span>`;
