// inline glyphs embedded inside the display headlines — iOS-style filled
// vehicles: bus from Ionicons (MIT), tram from Material Symbols rounded
// (Apache 2.0), both close matches for SF Symbols' bus.fill / tram.fill
const bus = `<span class="glyph"><svg viewBox="0 0 512 512" fill="currentColor" aria-hidden="true"><path d="M400 32H112a48 48 0 00-48 48v320a47.91 47.91 0 0016 35.74V454a26 26 0 0026 26h28a26 26 0 0026-26v-6h192v6a26 26 0 0026 26h28a26 26 0 0026-26v-18.26A47.91 47.91 0 00448 400V80a48 48 0 00-48-48zM147.47 399.82a32 32 0 1128.35-28.35 32 32 0 01-28.35 28.35zM236 288H112a16 16 0 01-16-16V144a16 16 0 0116-16h124a4 4 0 014 4v152a4 4 0 01-4 4zm20-192H112.46c-8.6 0-16-6.6-16.44-15.19A16 16 0 01112 64h287.54c8.6 0 16 6.6 16.44 15.19A16 16 0 01400 96H256zm20 32h124a16 16 0 0116 16v128a16 16 0 01-16 16H276a4 4 0 01-4-4V132a4 4 0 014-4zm60.18 243.47a32 32 0 1128.35 28.35 32 32 0 01-28.35-28.35z"/></svg></span>`;

const tram = `<span class="glyph glyph-accent"><svg viewBox="0 -960 960 960" fill="currentColor" aria-hidden="true"><path d="M160-260v-394q0-90 70.5-119T449-804l32-66H305q-11 0-18-7t-7-18q0-11 7-18t18-7h350q11 0 18 7t7 18q0 11-7 18t-18 7H541l-30 66q126 2 207.5 30.5T800-654v394q0 59-40.5 99.5T660-120l26 26q15 15 7 34.5T663-40q-6 0-11.5-2T641-49l-71-71H390l-71 71q-5 5-10.5 7T297-40q-21 0-29.5-19.5T274-94l26-26q-59 0-99.5-40.5T160-260Zm362 0q16-16 16-39t-16-39q-16-16-39-16t-39 16q-16 16-16 39t16 39q16 16 39 16t39-16ZM220-474h519v-155H220v155Z"/></svg></span>`;

const glyphs: Record<string, string> = { bus, tram };

export function headlineHtml(headline: string): string {
  return headline
    .split("\n")
    .map((line) =>
      line.replace(/\[(\w+)\]/g, (_, name: string) => glyphs[name] ?? ""),
    )
    .join("<br />");
}

// laurel branches (public/laurel-*.png via CSS mask so they follow currentColor)
export const laurelLeft = `<span class="laurel laurel-l"></span>`;
export const laurelRight = `<span class="laurel laurel-r"></span>`;
