// How riders' words find lines and stops: diacritics optional, Tranzy's
// abbreviations ("P-ța", "M.") read the way people type them.

export const fold = (text: string) =>
  text
    .normalize("NFD")
    .replace(/\p{Diacritic}/gu, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, " ")
    .trim();

// "24 B", "24b" and "24B" are the same line
export const lineKey = (line: string) => fold(line).replaceAll(" ", "");

// Tranzy marks metropolitan stops "M-Floresti Cetate Pl."; riders never say the prefix
export const cleanStopName = (name: string) =>
  name.replace(/^M-/, "").replaceAll("_", " ").trim();

// Tranzy spells the same square "Piața Mihai Viteazul" and "P-ța M. Viteazul"
const ABBREVIATIONS: [RegExp, string][] = [
  [/\bp ta\b/g, "piata"],
  [/\bb dul\b/g, "bulevardul"],
];

const searchWords = (text: string) =>
  ABBREVIATIONS.reduce(
    (s, [abbr, full]) => s.replace(abbr, full),
    fold(text),
  ).split(" ");

// each query word starts a name word, or stands for an initial when the next
// words line up too: "mihai viteazu" ~ "M. Viteazul", but "marasti" !~ "M. Viteazul"
const nameMatches = (query: string[], name: string[]) =>
  query.every((w, i) =>
    name.some(
      (n, j) =>
        n.startsWith(w) ||
        (n.length === 1 &&
          w.startsWith(n) &&
          i + 1 < query.length &&
          name[j + 1]?.startsWith(query[i + 1])),
    ),
  );

// every stop whose name matches the query, closest names first
export function matchStops<S extends { stopName: string }>(
  stops: S[],
  query: string,
): S[] {
  const words = searchWords(query);
  const q = words.join(" ");
  const score = (name: string) =>
    name === q ? 0 : name.startsWith(q) ? 1 : name.includes(q) ? 2 : 3;
  return stops
    .map((stop) => {
      const nameWords = searchWords(cleanStopName(stop.stopName));
      return { stop, nameWords, name: nameWords.join(" ") };
    })
    .filter(({ nameWords }) => nameMatches(words, nameWords))
    .sort(
      (a, b) => score(a.name) - score(b.name) || a.name.length - b.name.length,
    )
    .map(({ stop }) => stop);
}
