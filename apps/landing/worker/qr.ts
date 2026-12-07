import { APP_STORE_URL, PLAY_STORE_URL } from "../src/site";

// iPadOS Safari sends a Macintosh UA by default, so it lands on the home page
export function qrTarget(userAgent: string) {
  if (/iPhone|iPad|iPod/i.test(userAgent)) return APP_STORE_URL;
  if (/Android/i.test(userAgent)) return PLAY_STORE_URL;
  return "/";
}

export function qrRedirect(request: Request) {
  const target = new URL(
    qrTarget(request.headers.get("User-Agent") ?? ""),
    request.url,
  );
  return new Response(null, {
    status: 302,
    headers: {
      Location: target.href,
      "Cache-Control": "no-store",
      Vary: "User-Agent",
    },
  });
}
