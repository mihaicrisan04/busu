// Fire-and-forget POSTs to third parties (PostHog, GitHub): never throw, give
// up after the timeout, and log what went wrong under `label`.
export async function postBestEffort(
  label: string,
  url: string,
  init: { headers: Record<string, string>; body: string },
  timeoutMs: number,
) {
  try {
    const response = await fetch(url, {
      method: "POST",
      ...init,
      signal: AbortSignal.timeout(timeoutMs),
    });
    if (!response.ok) console.error(`${label} rejected:`, response.status);
  } catch (error) {
    console.error(`${label} failed:`, String(error));
  }
}
