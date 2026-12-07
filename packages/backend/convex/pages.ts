export type Page = { continueCursor: string; isDone: boolean };

// Fetches every page from the first to the last, handing each to `visit`.
export async function forEachPage<P extends Page>(
  fetch: (cursor: string | null) => Promise<P>,
  visit: (page: P) => void,
) {
  let cursor: string | null = null;
  for (;;) {
    const page = await fetch(cursor);
    visit(page);
    if (page.isDone) return;
    cursor = page.continueCursor;
  }
}
