// lowercase without diacritics, so "mara" matches "Mărăști"; runs at build time and in the browser
export function foldText(text: string): string {
  return text
    .normalize("NFD")
    .replace(/\p{Diacritic}/gu, "")
    .toLowerCase();
}
