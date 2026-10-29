// The RO ↔ EN switch reopens the same page at the same spot; every other
// navigation still starts at the top.

const KEY = "busu-language-switch";

type Store = Pick<Storage, "getItem" | "setItem" | "removeItem">;

export function rememberSwitch(
  store: Store,
  path: string,
  fraction: number,
): void {
  store.setItem(KEY, JSON.stringify({ path, fraction }));
}

// One-shot: the entry is cleared on the first page load after the click,
// whether it matches that page or not.
export function takeSwitchFraction(
  store: Store,
  url: Pick<URL, "pathname" | "hash">,
): number | undefined {
  const raw = store.getItem(KEY);
  if (raw === null) return undefined;
  store.removeItem(KEY);
  if (url.hash) return undefined;
  try {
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
