# Platforms

Source of truth in code: `frames` and `platforms` in `apps/composer/src/social/post.ts`. Verified 2026-10-28.

| Platform | Frame | Size | Max images | Link | Caption limit |
|---|---|---|---|---|---|
| Instagram feed | feed | 1080×1440 (3:4) | 20 | bio | 2,200 |
| TikTok photo mode | tiktok | 1080×1920 (9:16) | 35 | bio | 4,000 |
| Threads | feed | 1080×1440 | 20 | inline | 500 |
| Facebook | feed | 1080×1440 | 20 | inline | — |
| X | feed | 1080×1440 | 4 (`xPick`) | inline | 280 |

Not targeted: LinkedIn (decided 2026-10-28: it won't reach Cluj commuters).

## Notes
- **Instagram 3:4.** Meta's API docs list 4:5 to 1.91:1, but the app accepts 1080×1440 (Papanca posts at that size), and the profile grid crops thumbnails to 3:4. The first image sets the ratio for the whole carousel. Posting through the API later would need a 4:5 frame (1080×1350): add it to `frames`.
- **TikTok.** Photo mode is 9:16. Other ratios letterbox inconsistently, so TikTok always gets the `tiktok` frame. The UI covers about the top 120 px (tabs), the bottom 330 px (caption, sound) and the right 120 px from y 800 to 1600 (like/comment/share rail). The frame places the feed slide at y 120 and lets it run to the bottom edge.
- **Stories (IG/TikTok, 1080×1920)** aren't in the composer yet. Keep the top 250 px and the bottom 340 px clear, and leave space for the link sticker in the lower third. Older experiments live in `assets/instagram/`.
- **File type.** JPG at quality 90. All platforms re-encode anyway; JPG keeps uploads small.
