import { postBestEffort } from "../outbound";

const REPO = "mihaicrisan04/busu-cluj";

// landing-deploy.yml rebuilds busu-cluj.app on this event; only prod has the token
export async function requestLandingRebuild(reason: string) {
  const token = process.env.LANDING_DISPATCH_TOKEN;
  if (!token) return;
  await postBestEffort(
    "Landing rebuild request",
    `https://api.github.com/repos/${REPO}/dispatches`,
    {
      headers: {
        Accept: "application/vnd.github+json",
        Authorization: `Bearer ${token}`,
        "User-Agent": "busu-convex",
        "X-GitHub-Api-Version": "2022-11-28",
      },
      body: JSON.stringify({
        event_type: "timetables-changed",
        client_payload: { reason },
      }),
    },
    5_000,
  );
}
