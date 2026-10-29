// The RO ↔ EN switch reopens the same page at the same spot; every other
// navigation still starts at the top.

const KEY = "busu-language-switch";

export function rememberSwitch(path: string, fraction: number): void {
  try {
    sessionStorage.setItem(KEY, JSON.stringify({ path, fraction }));
  } catch {
    // storage blocked or full: the switch just opens at the top
  }
}

// One-shot: the entry is cleared on the first page load after the click,
// whether it matches that page or not.
export function takeSwitchFraction(
  url: Pick<URL, "pathname" | "hash">,
): number | undefined {
  try {
    const raw = sessionStorage.getItem(KEY);
    if (raw === null) return undefined;
    sessionStorage.removeItem(KEY);
    if (url.hash) return undefined;
    const { path, fraction } = JSON.parse(raw);
    if (
      path !== url.pathname ||
      typeof fraction !== "number" ||
      !Number.isFinite(fraction)
    )
      return undefined;
    return Math.min(Math.max(fraction, 0), 1);
  } catch {
    return undefined;
  }
}
